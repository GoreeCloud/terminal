// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Intent
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.ssh.Code
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.KnownHosts
import com.goreecloud.terminal.ssh.Line
import com.goreecloud.terminal.ssh.Order
import com.goreecloud.terminal.ssh.Ssh
import com.goreecloud.terminal.ssh.Talk
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Base64

/** A phone with nothing but Terminal gets into servers that do not know it: with a password once, through another server, and with a code. */
@RunWith(AndroidJUnit4::class)
class SetupTest {
    private val args = InstrumentationRegistry.getArguments(); private val tool = InstrumentationRegistry.getInstrumentation(); private val context = tool.targetContext
    private val desk get() = (context.applicationContext as App).desk; private val nav get() = (context.applicationContext as App).nav
    private fun <T> main(w: () -> T): T { var r: T? = null; tool.runOnMainSync { r = w() }; @Suppress("UNCHECKED_CAST") return r as T }
    private fun states() = main { desk.open.map { it.computer.name + " " + it.state.javaClass.simpleName + " " + ((it.state as? Line.State.Failed)?.why ?: "") } }
    private fun open(who: String) = until("$who is open, there is ${states()}", 60) { main { desk.open.lastOrNull()?.let { it.computer.to.user == who && it.state is Line.State.Open } == true } }
    private fun screen() = main { desk.open.last().line!!.session!! }.lines(Frame())
    private fun type(text: String) { val s = main { desk.open.last().line!!.session!! }; s.type(text); s.key(Keys.ENTER) }
    private fun run(text: String, answer: String) { type(text); until("$answer, there is ${screen()}") { screen().any { it.trim() == answer } } }

    @Test fun fromNothingToThreeServers() {
        assumeTrue(args.getString("password") != null); val host = args.getString("host")!!; val port = args.getString("port")!!.toInt(); val print = HostKey("ssh-ed25519", Base64.getDecoder().decode(args.getString("hostkey")!!)).code
        Desk.KEY = "proof"; DeviceKey.find("proof") ?: DeviceKey.make("proof", ask = false)
        if (Build.VERSION.SDK_INT >= 33) tool.uiAutomation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        val a = tool.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); tool.runOnMainSync { a.setShowWhenLocked(true) }
        try {
            // With the password, once. A wrong one is told apart, and the keys that were there stay.
            val endpoint = Computer(host, port, "newcomer")
            assertNull("the disposable server must be unknown at the start", desk.known.find(endpoint))
            assertFalse("no earlier test may vouch for this endpoint", desk.known.vouched(endpoint, HostKey("ssh-ed25519", Base64.getDecoder().decode(args.getString("hostkey")!!))))
            Finger.waits("Which computer first?"); Finger.press("Add a computer"); Finger.write("Address", "ssh -p $port newcomer@$host"); Finger.press("Name, color and port"); Finger.writeVisible("What you call it", "New Server"); Finger.press("Connect")
            Finger.waits("Is this really New Server?"); assertTrue("the code of the server", Finger.nodes().any { it.text?.toString()?.replace(" ", "") == print }); Finger.press("It matches"); Finger.waits("Your password, just this once"); Finger.sizes("the password"); Finger.write("Password of newcomer", "not this one"); Finger.press("Let this phone in"); Finger.waits("This password was not right", 60)
            Finger.write("Password of newcomer", args.getString("password")!!); Finger.press("Let this phone in"); open("newcomer")
            run("grep -c . ~/.ssh/authorized_keys", "2"); main { desk.close(desk.open.last()) }
            // A server that knows another one. It asks for the password of its own key, and the phone passes the question on.
            main { desk.save(Saved(0, "Home Server", Computer(host, port, "tester"))) { desk.connect(it).also(nav::to) } }; open("tester")
            Finger.waits("It knows one more computer"); Finger.sizes("ready")
            // On a short window the heading can be visible while the computer row is below the scroll.
            assertTrue("the discovered computer can be reached", Finger.reach("Add").isVisibleToUser)
            until("the discovered address is visible on the screen") { Finger.nodes().any { it.isVisibleToUser && (it.text?.contains("cloud@$host") == true || it.contentDescription?.contains("cloud@$host") == true) } }
            Finger.sizes("ready after scrolling")
            val other = main { desk.open.last().others.single() }; assertTrue("it says how it recognizes the other one", "ssh-ed25519" in other.keys)
            Finger.press("Add"); Finger.waits("Home Server asks", 60); Finger.waits("id_cloud"); Finger.picture("app-asks"); Finger.write("passphrase", "wrong"); Finger.press("Go on"); Finger.waits("Home Server asks again", 60); Finger.write("passphrase", "open sesame"); Finger.press("Go on")
            until("Cloud Server is in: ${main { other.state to other.says }}", 60) { main { other.state == Desk.Other.State.IN } }
            // The screen follows a moment later. Until then, the only button with this word is "Open Home Server".
            until("the button Open") { Finger.nodes().any { it.isClickable && Finger.words(it).split(" ").toSet() == setOf("Open") } }; Finger.picture("app-ready"); desk.known.forget(other.to.to); Finger.press("Open")
            // Nobody has to compare its code, because Home Server already knew it.
            open("cloud"); run("whoami", "cloud"); assertEquals(print, desk.known.find(other.to.to)?.code)
            // It forgets the phone, and takes no passwords. Home Server helps again.
            run("grep -v ecdsa ~/.ssh/authorized_keys > k; cat k > ~/.ssh/authorized_keys; rm k; echo gone", "gone"); main { val o = desk.open.last(); desk.close(o); nav.to(desk.connect(o.computer)) }
            Finger.waits("Cloud Server takes no passwords", 60); Finger.picture("app-no-passwords"); Finger.press("Ask Home Server"); Finger.waits("Home Server asks", 60); Finger.press("Stop"); Finger.waits("Nothing was changed"); Finger.press("Ask Home Server"); Finger.waits("Home Server asks", 60); Finger.write("passphrase", "open sesame"); Finger.press("Go on"); open("cloud")
            // Two are added at once. Each question gets its own answer, and none takes the place of the other.
            val both = java.util.concurrent.ConcurrentHashMap<Int, String>(); main { val home = desk.computers.first { it.to.user == "tester" }; val cloud = desk.computers.first { it.to.user == "cloud" }; for (i in 1..2) desk.setup.through(home, cloud) { both[i] = it ?: "in" } }
            for (i in 1..2) { Finger.waits("Home Server asks", 60); Thread.sleep(3000); Finger.write("passphrase", "open sesame"); Finger.press("Go on"); until("$i of two is in: $both", 60) { both.size == i } }; assertEquals(listOf("in", "in"), both.values.toList())
            // With a code. It works once, needs a yes on the computer, and leaves nothing behind.
            main { desk.close(desk.open.last()); nav.to(desk.open.first { it.computer.to.user == "tester" }) }
            type("clear; gc-terminal add --text --address $host --port $port --name Code-Server"); var text = ""
            until("a code, there is ${screen()}", 60) { Regex("CODE (gct1;.*?)Open GoreeCloud").find(screen().joinToString("") { it.trim() })?.let { text = it.groupValues[1] } != null }
            val code = Code.read(text)!!; assertEquals("Code-Server", code.name); assertEquals(print, code.print); var asked = false; var came: Saved? = null; var no: String? = null
            main { desk.setup.pair(code, { asked = true }) { c, n -> came = c; no = n } }; until("the computer asks, there is ${screen()}, and $no", 60) { screen().any { "Let it in" in it } }; until("the phone knows that it asks", 10) { asked }; assertNull("nobody is in before the yes", came)
            type("y"); until("it is in, or $no", 60) { came != null || no != null }; assertEquals("Home Server", came?.name)
            run("clear; grep -c nistp256 ~/.ssh/authorized_keys; grep -c once ~/.ssh/authorized_keys | sed s/0/none/", "none"); assertTrue("one key of a phone, there is ${screen()}", screen().any { it.trim() == "1" })
            var again: String? = null; main { desk.setup.pair(Code.read(text)!!, {}) { _, n -> again = n } }; until("the same code does not work again", 60) { again != null }; assertTrue(again, "used up" in again!!)
            // A code does not take the place of a key that this phone knows already. The known one stays.
            val place = code.places.first(); val before = HostKey("ssh-ed25519", ByteArray(51)); desk.known.accept(place, before); var stopped: String? = null
            try { main { desk.setup.pair(Code.read(text)!!, {}) { c, n -> stopped = n ?: "in as ${c?.name}" } }; until("a changed computer stops", 60) { stopped != null }; assertTrue(stopped, "another key" in stopped!!); assertEquals(before.code, desk.known.find(place)?.code) } finally { desk.known.forget(place) }
        } catch (e: AssertionError) { Finger.picture("setup-broken"); throw e }
        finally { main { desk.closeAll(); nav.home(); desk.computers.toList().forEach(desk::forget) }; Thread.sleep(500); a.finish(); tool.waitForIdleSync() }
    }

    @Test fun codesAreCheckedBeforeTheyAreUsed() {
        val k = "A".repeat(43); val good = "gct1;sam;22;Home;home.example,192.0.2.7;ssh-ed25519;$k;$k;$k"; assertEquals(2, Code.read(good)!!.places.size)
        for (bad in listOf("", "https://home.example", good.replace("gct1", "gct2"), good.replace("sam", "-oProxyCommand=x"), good.replace("home.example", "-x"), good.replace("home.example", "a b"), good.replace(";22;", ";0;"), good.replace(";22;", ";x;"), good.dropLast(2), "$good;more", good.replace("Home", "\u001b[2J"), good.replace("ssh-ed25519", "none"))) assertNull(bad, Code.read(bad))
        // The way from a picture of the camera to the words.
        val m = QRCodeWriter().encode(good, BarcodeFormat.QR_CODE, 420, 420); val light = ByteArray(500 * 420) { i -> if (i % 500 < 420 && m[i % 500, i / 500]) 20 else (200 + i % 7).toByte() }
        assertEquals(good, Code.see(light, 500, 420, 420)); assertNull(Code.see(ByteArray(500 * 420) { (it * 31).toByte() }, 500, 420, 420))
    }
    @Test fun aComputerCanOnlyVouchForWhatItKnows() {
        assumeTrue(args.getString("hostkey") != null); val b = args.getString("hostkey")!!
        val known = KnownHosts(Ssh(context)); val c = Computer("home.example", 2222, "sam"); val key = HostKey("ssh-ed25519", Base64.getDecoder().decode(b)); val other = HostKey("ssh-ed25519", ByteArray(51))
        assertFalse(known.vouched(c, key)); known.vouch(c, "|1|abc|def ssh-ed25519 $b,broken,x ssh-rsa !!!,"); assertTrue(known.vouched(c, key)); assertFalse(known.vouched(c, other)); assertFalse(known.vouched(c.copy(port = 22), key))
    }
    @Test fun whatAServerSaysIsOnlyText() {
        assertEquals("Password:", Talk.plain("\u001b]0;title\u0007\u001b[31mPass\u001b[0mword\u0000:")); assertNotNull(Order.copy("ssh-ed25519 AAAA terminal@phone"))
        for (bad in listOf("ssh-ed25519 AAAA'; rm -rf ~", "ssh-ed25519 AAAA \$(x)", "command=\"x\" ssh-ed25519 AAAA x", "ssh-ed25519 AAAA a\nb")) try { Order.copy(bad); org.junit.Assert.fail(bad) } catch (_: IllegalArgumentException) {}
    }
}
