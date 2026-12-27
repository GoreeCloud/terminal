// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.data.Computers
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.KnownHosts
import com.goreecloud.terminal.ssh.Look
import com.goreecloud.terminal.ssh.Ssh
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Base64

/** Saved computers, and telling a known computer from a new or a changed one. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    private val args = InstrumentationRegistry.getArguments()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val ssh = Ssh(context); private val known = KnownHosts(ssh)
    private val server get() = Computer(args.getString("host")!!, args.getString("port")!!.toInt(), args.getString("user")!!)
    private val file = File(context.noBackupFilesDir, "test.db")
    @Before @After fun clean() { for (e in listOf("", "-journal", "-wal", "-shm")) File(file.path + e).delete(); ssh.knownHosts.writeText("") }

    @Test fun computers() {
        val c = Saved(0, " Home Server ", Computer("home.example", 22, "sam"), Saved.Color.BLUE, production = true)
        val id = Computers(context, "test.db").use { s ->
            assertTrue(s.all().isEmpty()); val a = s.save(c); assertEquals("Home Server", a.name); s.save(c.copy(name = "Robert'); DROP TABLE computer;--", used = 5))
            assertEquals(listOf("Robert'); DROP TABLE computer;--", "Home Server"), s.all().map { it.name }); a.id
        }
        Computers(context, "test.db").use { s -> // still there after a restart
            val a = s.find(id)!!; assertEquals(c.copy(id = id, name = "Home Server"), a)
            s.save(a.copy(to = Computer("fd00::7", 2222, "root"), keepAlive = false)); assertEquals("fd00::7", s.find(id)!!.to.host); assertEquals(false, s.find(id)!!.keepAlive)
            s.forget(id); assertNull(s.find(id)); try { s.save(a); fail("a forgotten computer came back") } catch (_: IllegalStateException) {}
            assertTrue("numbers are not used again", s.save(c).id > id + 1)
        }
        for (n in listOf("", "  ", "a\nb", "x".repeat(61))) try { c.copy(name = n); fail(n) } catch (_: IllegalArgumentException) {}
    }
    @Test fun knownComputers() {
        assumeTrue(args.getString("host") != null)
        val first = known.look(server); assertTrue("$first", first is Look.New); val key = (first as Look.New).key
        assertEquals("ssh-ed25519", key.type); assertEquals(43, key.code.length); assertEquals(153, key.picture.size); assertEquals("the server's own key", key, HostKey("ssh-ed25519", Base64.getDecoder().decode(args.getString("hostkey")!!)))
        assertTrue("looking alone does not accept it", known.find(server) == null && known.look(server) is Look.New)
        known.accept(server, key); assertEquals(Look.Known, known.look(server)); assertTrue(ssh.knownHosts.readText().endsWith("\n"))
        // Another key was accepted for this address: that has to stop, whatever kind it is.
        val other = HostKey("ssh-ed25519", Base64.getDecoder().decode("AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl"))
        known.accept(server, other); (known.look(server) as Look.Changed).let { assertEquals(other, it.before); assertEquals(key, it.now) }
        known.accept(server, HostKey("ecdsa-sha2-nistp256", ByteArray(104) { 1 })); (known.look(server) as Look.Changed).let { assertEquals(key, it.now) }
        // The rest of the list stays.
        val far = Computer("other.example", 22, "x"); known.accept(far, other); known.accept(server, key); assertEquals(other, known.find(far)); assertEquals(1, ssh.knownHosts.readLines().count { "[" in it })
        known.forget(server); assertNull(known.find(server)); assertEquals(other, known.find(far))
        assertNull("another port is another computer", known.find(Computer("other.example", 23, "x"))); assertEquals("capitals make no difference", other, known.find(Computer("Other.Example", 22, "x")))
    }
    /** Programs that end while they are listened to must never take the app with them. This once happened now and then. */
    @Test fun manyLooks() { assumeTrue(args.getString("host") != null); repeat(60) { i -> assertTrue("$i", known.look(server) is Look.New) }; repeat(20) { i -> assertEquals("$i", Look.Why.REFUSED, (known.look(Computer(server.host, 1, "x")) as Look.Unreachable).why) } }
    @Test fun computersThatDoNotAnswer() {
        assumeTrue(args.getString("host") != null)
        assertEquals(Look.Why.REFUSED, (known.look(Computer(server.host, 1, "x")) as Look.Unreachable).why)
        assertEquals(Look.Why.NAME, (known.look(Computer("nobody.invalid", 22, "x")) as Look.Unreachable).why)
        assertEquals("nothing is left behind", listOf("known_hosts"), ssh.knownHosts.parentFile!!.list()!!.filter { it.startsWith("look") || it.startsWith("said") || it.startsWith("known") })
    }
}
