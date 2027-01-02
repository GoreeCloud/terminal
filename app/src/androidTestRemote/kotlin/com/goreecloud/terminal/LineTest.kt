// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.KeyAgent
import com.goreecloud.terminal.ssh.KnownHosts
import com.goreecloud.terminal.ssh.Line
import com.goreecloud.terminal.ssh.Line.State
import com.goreecloud.terminal.ssh.Ssh
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.Collections
import kotlin.concurrent.thread

/** A wire between ssh and the server that can be cut, like a signal that is gone. */
private class Wire(private val to: Computer) : Closeable {
    private var door: ServerSocket? = null; private val ends = Collections.synchronizedList(ArrayList<Socket>()); var port = 0; private set
    init { whole() }
    fun whole() { val d = ServerSocket().apply { reuseAddress = true; bind(java.net.InetSocketAddress(InetAddress.getByName("127.0.0.1"), port)) }; port = d.localPort; door = d
        thread(isDaemon = true) { while (true) { val a = try { d.accept() } catch (e: IOException) { break }; val b = Socket(to.host, to.port); ends += a; ends += b; pass(a, b); pass(b, a) } } }
    private fun pass(a: Socket, b: Socket) = thread(isDaemon = true) { try { a.getInputStream().copyTo(b.getOutputStream()) } catch (_: IOException) {} finally { try { a.close(); b.close() } catch (_: IOException) {} } }
    fun cut() { door?.close(); synchronized(ends) { ends.forEach { try { it.close() } catch (_: IOException) {} }; ends.clear() } }
    override fun close() = cut()
}

/** The line to a computer: questions, a signal that is gone, and coming back. */
@RunWith(AndroidJUnit4::class)
class LineTest {
    private val args = InstrumentationRegistry.getArguments(); private val ssh = Ssh(InstrumentationRegistry.getInstrumentation().targetContext); private val known = KnownHosts(ssh)
    private val server get() = Computer(args.getString("host")!!, args.getString("port")!!.toInt(), args.getString("user")!!)
    private val key get() = HostKey("ssh-ed25519", Base64.getDecoder().decode(args.getString("hostkey")!!)); private val other = HostKey("ssh-ed25519", Base64.getDecoder().decode("AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl"))
    private fun mine() = DeviceKey.find("proof") ?: DeviceKey.make("proof", ask = false)
    @Before @After fun clean() = ssh.knownHosts.writeText("")

    private fun line(to: Computer = server, keep: Boolean = true, k: DeviceKey = mine(), online: () -> Boolean = { true }, work: (Line, KeyAgent, List<State>) -> Unit) {
        assumeTrue(args.getString("host") != null); val seen = Collections.synchronizedList(ArrayList<State>())
        KeyAgent(k, ssh.socket("l")).use { a -> val l = Line(ssh, known, ssh.socket("l"), Saved(1, "Test", to, keepAlive = keep), "gct-test-${System.nanoTime()}", online) { seen += it.state }
            try { work(l, a, seen) } finally { l.close() }; until("the end of the line", 30) { l.state is State.Ended } }
    }
    private inline fun <reified T : State> Line.comes(seconds: Int = 40): T { val name = T::class.java.simpleName; until("$name, it is ${state.javaClass.simpleName} ${(state as? State.Failed)?.why ?: ""}", seconds) { state is T }; return state as T }
    private fun Line.run(text: String, answer: String) { val f = Frame(); session!!.type(text); session!!.key(Keys.ENTER); until("$answer in ${session!!.lines(f)}") { session!!.lines(f).any { it.trim() == answer } } }

    @Test fun asksOnceAndRemembers() {
        line { l, a, _ -> assertEquals(key, l.comes<State.First>().key); assertEquals("nothing was signed", 0, a.used); assertNull(known.find(server)); l.yes(); l.comes<State.Open>(); assertEquals(key, known.find(server)); l.run("echo a\$((1+1))", "a2") }
        line { l, _, seen -> l.comes<State.Open>(); assertTrue("not asked again", seen.none { it is State.First }); l.session!!.type("exit"); l.session!!.key(Keys.ENTER); assertEquals(0, l.comes<State.Ended>().code) }
    }
    @Test fun aNoStoresNothing() { line { l, a, _ -> l.comes<State.First>(); l.close(); until("the end") { l.state is State.Ended }; assertEquals(0, a.used) }; assertNull(known.find(server)) }
    @Test fun aChangedComputerStops() {
        assumeTrue(args.getString("host") != null); known.accept(server, other)
        line { l, a, _ -> val c = l.comes<State.Changed>(); assertEquals(other, c.before); assertEquals(key, c.now); assertEquals("nothing was signed", 0, a.used); l.yes(); assertEquals(key, l.comes<State.First>().key); assertEquals("still the old one", other, known.find(server)); l.yes(); l.comes<State.Open>(); assertEquals(key, known.find(server)) }
    }
    /** The server keeps the shell: a value set before the signal was gone is still there afterwards. */
    @Test fun workGoesOn() {
        assumeTrue(args.getString("host") != null)
        Wire(server).use { w -> val to = server.copy(host = "127.0.0.1", port = w.port); known.accept(to, key)
            line(to) { l, _, seen ->
                assertTrue("the server has tmux", l.comes<State.Open>().kept); l.run("X=42; echo is \$X", "is 42")
                w.cut(); val g = l.comes<State.Lost>(); assertTrue(g.kept); assertTrue("the text stays", l.session!!.lines().any { it.trim() == "is 42" })
                Thread.sleep(2500); assertTrue("it goes on trying", l.state is State.Lost); val t = System.nanoTime(); w.whole(); l.comes<State.Open>(20); report("back after ${(System.nanoTime() - t) / 1_000_000} ms")
                l.run("echo still \$X", "still 42"); assertTrue(seen.none { it is State.First || it is State.Failed })
                // And once more, because the second time runs over what the first one left behind.
                w.cut(); l.comes<State.Lost>(); w.whole(); l.again(); l.comes<State.Open>(20); l.run("echo again \$X", "again 42")
            }
        }
    }
    @Test fun withoutKeeping() {
        assumeTrue(args.getString("host") != null)
        Wire(server).use { w -> val to = server.copy(host = "127.0.0.1", port = w.port); known.accept(to, key); var net = true
            line(to, keep = false, online = { net }) { l, _, _ ->
                assertEquals(false, l.comes<State.Open>().kept); l.run("X=42; echo is \$X", "is 42"); net = false; w.cut()
                val g = l.comes<State.Lost>(); assertEquals(false, g.kept); assertNull("it waits for a network and wastes no power", g.next)
                Thread.sleep(3000); assertTrue(l.state is State.Lost); net = true; w.whole(); l.network(); l.comes<State.Open>(20); l.run("echo new-\$X-", "new--"); assertTrue("the text before is still there", l.session!!.lines().any { it.trim() == "is 42" })
            }
        }
    }
    @Test fun saysWhyItDidNotWork() {
        line(server.copy(port = 1)) { l, _, _ -> assertEquals(Line.Why.REFUSED, l.comes<State.Failed>().why); l.again(); until("it tries again") { l.state is State.Connecting || l.state is State.Failed } }
        line(Computer("nobody.invalid", 22, "x")) { l, _, _ -> assertEquals(Line.Why.NAME, l.comes<State.Failed>().why) }
        known.accept(server, key); DeviceKey.find("other")?.delete(); val k = DeviceKey.make("other", ask = false)
        try { line(k = k) { l, _, _ -> assertEquals(Line.Why.KEY_NOT_ALLOWED, l.comes<State.Failed>().why) } } finally { k.delete() }
    }
    @Test fun namesThatWouldBeOrders() { for (n in listOf("a b", "a;b", "a'b", "", "\$(x)")) try { ssh.shell(n, "t", true); org.junit.Assert.fail(n) } catch (_: IllegalArgumentException) {} }
}
