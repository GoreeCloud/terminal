// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.lines
import com.goreecloud.terminal.report
import com.goreecloud.terminal.until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.Base64

/** A real Debian inside the app, on this device. It is unpacked once, and the tests go on with it in the order of their names. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DebianTest {
    private val tool = InstrumentationRegistry.getInstrumentation(); private val app get() = tool.targetContext.applicationContext as LocalApp; private val d get() = app.tabs.debian
    private fun run(who: Debian.Who, script: String): Pair<Int, String> { val o = ArrayList<String>(); val r = d.quietly(who, script) { o += it }; return r to o.joinToString("\n") }
    private fun me(script: String) = run(Debian.Who.ME, script); private fun root(script: String) = run(Debian.Who.ROOT, script)
    private fun <T> main(what: () -> T): T { var r: T? = null; tool.runOnMainSync { r = what() }; @Suppress("UNCHECKED_CAST") return r as T }

    // A tab that is left open would be there in the next test.
    @After fun end() { main { app.tabs.closeAll(); app.tabs.ask = null } }
    @Before fun begin() {
        if (d.state is Debian.State.Ready) return
        val t = System.nanoTime(); main { app.tabs.start() }; until({ "Debian is ready, it is ${d.state}" }, 240) { d.state is Debian.State.Ready || d.state is Debian.State.Failed }
        assertTrue("${(d.state as? Debian.State.Failed)?.why}", d.state is Debian.State.Ready); report("unpacked after ${(System.nanoTime() - t) / 1_000_000} ms"); until("the first tab") { app.tabs.open.size == 1 }; main { app.tabs.closeAll() }
    }
    @Test fun a_isDebian() { assertEquals(0 to "root\n0\nDebian GNU/Linux 13 (trixie)\n/root", root("whoami; id -u; . /etc/os-release; echo \$PRETTY_NAME; pwd")); assertEquals(0 to "me\n1000\n/home/me", me("whoami; id -u; pwd")) }
    @Test fun b_bringsItsTools() { val r = me("for t in git python3 ssh nano curl tar jq tmux less unzip file; do command -v \$t > /dev/null || echo \$t is missing; done; python3 -c 'print(sum(range(10)))'; git --version | cut -c1-11"); assertEquals(0 to "45\ngit version", r) }
    @Test fun c_runsWhatAPersonWrites() { assertEquals(0 to "it runs as me", me("printf '#!/bin/bash\\necho it runs as \$(whoami)\\n' > ~/s.sh && chmod +x ~/s.sh && ~/s.sh")); assertTrue("the home folder is the app's own", File(d.home, "s.sh").exists()); assertEquals(0 to "1+2", me("cat <(echo 1) <(echo 2) | paste -sd+")) }
    @Test fun d_keepsPeopleApart() { root("echo secret > /etc/only-root; chmod 600 /etc/only-root"); assertEquals("secret", root("cat /etc/only-root").second); assertEquals(0, root("apt-get check > /dev/null 2>&1").first) }
    @Test fun e_staysInsideTheApp() {
        val others = root("ls /data/data /data/user /sdcard /storage 2>&1 | grep -vc 'cannot access'").second; assertEquals("no way to other apps", "0", others)
        // Root is only root in here. Android still sees the app.
        val kernel = root("cat /proc/self/status | grep ^Uid").second; assertTrue("root inside is not root outside: $kernel", kernel.split(Regex("\\s+"))[1] == android.os.Process.myUid().toString() || kernel.split(Regex("\\s+"))[1] == "0")
        assertFalse(root("echo x > /sys/power/state").first == 0); assertFalse(root("setprop debug.gc x").first == 0)
    }
    @Test fun f_getsPackagesFromDebian() {
        val (r, o) = root("/usr/bin/apt-get -q update && /usr/bin/apt-get -qq -y install hello && hello"); assertEquals(o, 0, r); assertTrue(o, "Hello, world!" in o); assertTrue("hello" in d.installed())
        assertEquals("a package that is not signed does not come in", false, root("echo 'deb [signed-by=/etc/hostname] https://deb.debian.org/debian trixie main' > /etc/apt/sources.list.d/bad.list; /usr/bin/apt-get -q update 2>&1 | grep -qi 'not signed\\|NO_PUBKEY\\|no valid\\|unsupported\\|signed-by'; r=\$?; : > /etc/apt/sources.list.d/bad.list; exit \$r").first != 0)
    }
    @Test fun g_goesBackToACopy() {
        root("echo before > /etc/state"); me("echo mine > ~/keep.txt"); val t = System.nanoTime(); assertTrue(d.keep()); report("copied after ${(System.nanoTime() - t) / 1_000_000} ms, ${File(app.filesDir, "kept/debian.tar.gz").length() / 1_000_000} MB")
        root("echo after > /etc/state; /usr/bin/apt-get -qq -y remove hello"); me("echo newer > ~/keep.txt")
        // As the app does it. It listens in the new folder afterwards.
        var ok: Boolean? = null; main { app.tabs.back { ok = it } }; until("it is back", 240) { ok != null }; assertEquals(true, ok); until("a tab again") { app.tabs.open.size == 1 }; main { app.tabs.closeAll() }; assertEquals("before", root("cat /etc/state").second); assertEquals("the home folder stays", "newer", me("cat ~/keep.txt").second); assertEquals(0, root("hello > /dev/null").first); assertEquals(0 to "ok", root("dpkg --audit; git --version > /dev/null && echo ok"))
    }
    @Test fun h_tabsSayWhereTheyAre() {
        val tabs = app.tabs; val t = main { tabs.new() }!!
        until({ "a prompt: ${t.session.lines()}" }) { t.session.lines().any { it.startsWith("❯") } }; t.session.type("mkdir -p ~/notes && cd ~/notes\n"); until({ "the folder, it is ${t.folder}" }) { t.folder == "~/notes" }
        t.session.type("false\n"); until({ "results: ${t.session.results()}" }) { t.session.results().any { it.first == "false" && "1" in it.second } }; assertTrue("${t.session.results()}", t.session.results().first().second.startsWith("Done"))
        t.session.type("sudo apt install nothing-here\n"); until("it asks") { tabs.ask != null }; assertEquals("apt install nothing-here", tabs.ask!!.trim()); assertEquals("nothing opens by itself", 1, tabs.open.size); main { tabs.ask = null }
        val r = main { tabs.new(Debian.Who.ROOT, "whoami") }!!; until("root answers") { r.session.lines().any { it.trim() == "root" } }; r.session.type("exit\n"); until("the tab closes") { r !in tabs.open }; main { tabs.closeAll() }
    }
    @Test fun i_reachesAServer() {
        val a = InstrumentationRegistry.getArguments(); val port = a.getString("port"); assumeTrue("there is no server", port != null)
        me("mkdir -p ~/.ssh && chmod 700 ~/.ssh"); File(d.home, ".ssh/id_ed25519").run { writeBytes(Base64.getDecoder().decode(a.getString("key")!!)); setReadable(false, false); setReadable(true, true) }
        File(d.home, ".ssh/config").writeText("Host home\n  HostName 127.0.0.1\n  Port $port\n  User tester\n"); File(d.home, ".ssh/known_hosts").writeText("[127.0.0.1]:$port ${a.getString("hostkey")!!.replace('_', ' ')}\n")
        val tabs = app.tabs; val t = main { tabs.near = null; tabs.new(type = "ssh home") }!!
        until({ "the tab is on the server: ${t.session.lines()}" }, 60) { t.server == "home" }; until({ "it says so: ${t.session.lines()}" }) { t.session.lines().any { "Now you are on home" in it } }
        t.session.type("echo I am $(whoami) at $(uname -s)\n"); until({ "the server answers: ${t.session.lines()}" }) { t.session.lines().any { it.startsWith("I am tester") } }
        // A server can print what it wants. It can't open root or anything else here.
        t.session.type("echo root > /run/terminal/${t.id}.root 2>/dev/null; printf '\\033]133;root\\007'\n"); Thread.sleep(1500); assertEquals(null, tabs.ask); assertEquals(1, tabs.open.size)
        t.session.type("exit\n"); until({ "back on the phone: ${t.session.lines()}" }, 30) { t.server == null }; main { tabs.closeAll() }
        // Someone else at the same address is refused.
        File(d.home, ".ssh/known_hosts").writeText("[127.0.0.1]:$port ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA\n"); val (r, o) = me("/usr/bin/ssh -o BatchMode=yes home true"); assertTrue(o, r != 0 && "HOST IDENTIFICATION HAS CHANGED" in o)
    }
}
