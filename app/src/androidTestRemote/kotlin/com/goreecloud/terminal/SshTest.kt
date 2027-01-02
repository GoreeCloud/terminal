// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.engine.Session
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.KeyAgent
import com.goreecloud.terminal.ssh.Ssh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Talks to a disposable server. ci/proof.sh starts it, and passes its address and host key. */
@RunWith(AndroidJUnit4::class)
class SshTest {
    private val args = InstrumentationRegistry.getArguments()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val ssh = Ssh(context)
    private val server get() = Computer(args.getString("host")!!, args.getString("port")!!.toInt(), args.getString("user")!!)
    private fun mine() = DeviceKey.find("proof") ?: DeviceKey.make("proof", ask = false)
    private fun trust(type: String = "ssh-ed25519", k: String = args.getString("hostkey")!!) = ssh.knownHosts.writeText("[${server.host}]:${server.port} $type $k\n")
    private fun open(k: DeviceKey = mine(), to: Computer = server, command: String? = null, work: (Session, KeyAgent) -> Unit) = KeyAgent(k, ssh.socket("t")).use { a -> Session(ssh.connect(to, ssh.socket("t"), 80, 24, command), 80, 24).use { s -> work(s, a) } }
    private fun ends(s: Session, f: Frame = Frame()): String { until("ssh gives up", 40) { s.exit != null }; assertTrue("it ended with ${s.exit}", s.exit != 0); return s.lines(f).joinToString(" ").trim() }

    /** First half: makes the key and says its public half, so that the script can allow it on the server. */
    @Test fun key() {
        DeviceKey.find("proof")?.delete()
        val k = mine(); report("protection=${k.protection()}"); report("ssh=${ssh.version()}")
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply { putString("publickey", k.line("proof")) })
        assertTrue(k.line("proof").startsWith("ecdsa-sha2-nistp256 AAAA"))
        try { k.line("a\nb"); fail("two lines") } catch (_: IllegalArgumentException) {}
    }
    @Test fun login() {
        assumeTrue(args.getString("host") != null); trust()
        open { s, a ->
            val f = Frame(); until("a prompt", 30) { s.lines(f).any { it.isNotBlank() } }
            s.type("echo \$((40+2)) \$TERM"); s.key(Keys.ENTER); until("an answer") { s.lines(f).any { it.startsWith("42 xterm-256color") } }
            assertTrue("the key of the phone was used", a.used >= 1)
            s.type("exit 3"); s.key(Keys.ENTER); until("the end") { s.exit != null }; assertEquals(3, s.exit)
            report("login=ok signatures=${a.used} refused=${a.refused}")
        }
    }
    @Test fun runsOneCommand() { assumeTrue(args.getString("host") != null); trust(); open(command = "printf 'a b\\n'; tty") { s, _ -> until("the end", 30) { s.exit != null }; assertEquals(0, s.exit); val l = s.lines(); assertEquals("a b", l[0]); assertTrue(l[1], l[1].startsWith("/dev/")) } }

    // What has to be refused.
    @Test fun anUnknownComputer() { assumeTrue(args.getString("host") != null); ssh.knownHosts.writeText(""); open { s, a -> val said = ends(s); assertTrue(said, "verification failed" in said); assertEquals("nothing was signed", 0, a.used) } }
    @Test fun aChangedComputer() { assumeTrue(args.getString("host") != null); trust(k = "AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl"); open { s, a -> val said = ends(s); assertTrue(said, "CHANGED" in said || "verification failed" in said); assertEquals("nothing was signed", 0, a.used) } }
    @Test fun aKeyThatIsNotAllowed() {
        assumeTrue(args.getString("host") != null); trust(); DeviceKey.find("other")?.delete(); val k = DeviceKey.make("other", ask = false)
        try { open(k) { s, _ -> val said = ends(s); assertTrue(said, "Permission denied" in said) } } finally { k.delete() }
    }
    @Test fun aPersonWhoSaysNo() { assumeTrue(args.getString("host") != null); trust(); KeyAgent(mine(), ssh.socket("n")) { false }.use { a -> Session(ssh.connect(server, ssh.socket("n"), 80, 24), 80, 24).use { s -> ends(s); assertEquals(0, a.used); assertTrue(a.refused > 0) } } }
    @Test fun namesThatAreOrders() {
        for ((h, u) in listOf("-oProxyCommand=x" to "me", "a b" to "me", "host" to "-l", "host" to "a;b", "" to "me", "host\nHost x" to "me", "host" to "")) try { Computer(h, 22, u); fail("'$h' '$u' was let through") } catch (_: IllegalArgumentException) {}
        for (p in listOf(0, -1, 65536)) try { Computer("h", p, "u"); fail("port $p") } catch (_: IllegalArgumentException) {}
        for (h in listOf("server-1.example.com", "192.0.2.7", "2001:db8::1", "fe80::1%wlan0")) Computer(h, 22, "me")
    }
    @Test fun theAgentOnlySigns() = KeyAgent(mine(), ssh.socket("a")).use { a ->
        val no = listOf(5.toByte())
        // Empty kinds, adding and removing keys, locking, cut off requests, and a length that is a lie.
        for (m in listOf(byteArrayOf(17), byteArrayOf(18), byteArrayOf(19), byteArrayOf(22), byteArrayOf(27), byteArrayOf(0), byteArrayOf(13), byteArrayOf(13, 0, 0, 0, 9, 1), byteArrayOf(13, 127, -1, -1, -1), byteArrayOf(13, -1, -1, -1, -1))) assertEquals(no, a.answer(m).toList())
        assertEquals(12, a.answer(byteArrayOf(11))[0].toInt()); assertEquals(0, a.used)
        assertNotNull(ssh.socket("a").takeIf { it.exists() })
    }
}
