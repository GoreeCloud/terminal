// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ui.ChangedComputer
import com.goreecloud.terminal.ui.ComputerScreen
import com.goreecloud.terminal.ui.Entry
import com.goreecloud.terminal.ui.FirstConnection
import com.goreecloud.terminal.ui.KeysScreen
import com.goreecloud.terminal.ui.LostConnection
import com.goreecloud.terminal.ui.Sidebar
import com.goreecloud.terminal.files.Check
import com.goreecloud.terminal.files.Entry as Entry2
import com.goreecloud.terminal.ssh.Line
import com.goreecloud.terminal.ui.AddScreen
import com.goreecloud.terminal.ui.AskSheet
import com.goreecloud.terminal.ui.OtherWays
import com.goreecloud.terminal.ui.PasswordOnce
import com.goreecloud.terminal.ui.ReadyScreen
import com.goreecloud.terminal.ui.ScanLooks
import com.goreecloud.terminal.ui.ClashSheet
import com.goreecloud.terminal.ui.CodeView
import com.goreecloud.terminal.ui.Colors
import com.goreecloud.terminal.ui.Connecting
import com.goreecloud.terminal.ui.EditorScreen
import com.goreecloud.terminal.ui.FilesScreen
import com.goreecloud.terminal.ui.Folder
import com.goreecloud.terminal.ui.MistakeSheet
import com.goreecloud.terminal.ui.NotConnected
import com.goreecloud.terminal.ui.StartScreen
import com.goreecloud.terminal.ui.Verdict
import com.goreecloud.terminal.ui.ago
import com.goreecloud.terminal.ui.differs
import com.goreecloud.terminal.ui.size
import com.goreecloud.terminal.ui.words
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.compose.runtime.LaunchedEffect
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Session
import org.junit.Assert.assertNull
import com.goreecloud.terminal.ui.Amount
import com.goreecloud.terminal.ui.Copied
import com.goreecloud.terminal.ui.Deal
import com.goreecloud.terminal.ui.FindBar
import com.goreecloud.terminal.ui.FindField
import com.goreecloud.terminal.ui.HIDDEN
import com.goreecloud.terminal.ui.PickBar
import com.goreecloud.terminal.ui.SessionMenu
import com.goreecloud.terminal.ui.SessionScreen
import com.goreecloud.terminal.ui.TerminalView
import com.goreecloud.terminal.ui.TooMuch
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/** The approved screens: a picture of each for comparing, every button does its own thing, and nothing is too small to touch. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    private val tool = InstrumentationRegistry.getInstrumentation(); private val context = tool.targetContext
    private val did = Collections.synchronizedList(ArrayList<String>()); private fun act(what: String): () -> Unit = { did += what }
    private val home = Saved(1, "Home Server", Computer("home.example", 22, "sam")); private val cloud = Saved(2, "Cloud Server", Computer("cloud.example", 22, "sam"), Saved.Color.RED); private val laptop = Saved(3, "Laptop", Computer("laptop.example", 22, "sam"), Saved.Color.BLUE)
    private val one = HostKey("ssh-ed25519", "terminal example one".toByteArray()); private val two = HostKey("ssh-ed25519", "terminal example two".toByteArray())
    @After fun clean() { ProofActivity.page = null; ProofActivity.secure = true }

    /** Shows a page, takes its picture, and gives back what a screen reader would find. */
    private fun page(name: String, waitFor: String, large: Boolean = false, work: () -> Unit = {}, content: @Composable () -> Unit) {
        ProofActivity.secure = false // made-up names and codes only
        ProofActivity.page = { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, if (large) 2f else 1f)) { content() } }
        val a = tool.startActivitySync(Intent(context, ProofActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            Finger.waits(waitFor); Thread.sleep(400)
            Finger.sizes(name); Finger.picture(name)
            work()
        } finally { a.finish(); tool.waitForIdleSync(); ProofActivity.page = null }
    }
    private fun press(text: String, expected: String) {
        val b = Finger.reach(text); did.clear(); b.performAction(AccessibilityNodeInfo.ACTION_CLICK); until(text, 5) { did.isNotEmpty() }; assertEquals(text, listOf(expected), did.toList()); tool.waitForIdleSync(); Thread.sleep(100)
    }

    @Test fun computer() = page("computer", "Home Server", work = {
        for ((t, e) in listOf("Connect" to "connect", "Address" to "address", "Key" to "keys", "Files" to "files", "Forget" to "forget")) press(t, e)
        press("Keep my work alive", "alive=false production=false"); press("This is production", "alive=false production=true")
    }) {
        var c by remember { mutableStateOf(home) }
        ComputerScreen(c, "Ready, answers in 4 ms", true, "This phone, asks for your fingerprint", "Code confirmed on December 26", act("back"), act("connect"), act("address"), act("keys"), act("files"), { c = it; did += "alive=${it.keepAlive} production=${it.production}" }, forget = act("forget"))
    }
    @Test fun keys() = page("keys", "Keys", work = { press("Add to a computer", "add"); press("Copy the public half", "copy"); press("Old laptop", "open Old laptop"); press("New key", "make"); press("Ask for my fingerprint", "ask=false") }) {
        var ask by remember { mutableStateOf(true) }
        KeysScreen(DeviceKey.Protection.HARDWARE, listOf(home, cloud, laptop), ask, listOf("Old laptop"), act("back"), act("add"), act("copy"), { ask = it; did += "ask=$it" }, { did += "open $it" }, act("make"))
    }
    @Test fun keysThatOpenNothing() = page("keys-empty", "Keys", work = { assertTrue(Finger.nodes().any { "no protected place" in (it.text ?: "") }); assertTrue(Finger.nodes().any { "opens nothing yet" in (it.contentDescription ?: "") }) }) { KeysScreen(DeviceKey.Protection.SOFTWARE, emptyList(), true, emptyList(), {}, {}, {}, {}) }
    @Test fun firstConnection() = page("first-connection", "Is this really", work = { assertTrue("the whole code", Finger.nodes().any { it.text?.toString()?.replace(" ", "") == one.code }); press("Copy the command", "copy ssh-keygen -lvf /etc/ssh/ssh_host_ed25519_key.pub"); press("It matches", "yes"); press("Don’t connect", "no") }) { FirstConnection("Home Server", one, { did += "copy $it" }, act("yes"), act("no")) }
    @Test fun changedComputer() = page("changed-computer", "Stopped", work = { press("Don’t connect", "no"); press("I set it up again", "again") }) { ChangedComputer("Cloud Server", "December 26", one, two, act("no"), act("again")) }
    @Test fun lostConnection() = page("lost-connection", "Your work goes on", work = { press("Try now", "retry"); press("Close", "close") }) {
        Column(Modifier.fillMaxSize().background(Color(0xFF121316)).safeDrawingPadding()) { Box(Modifier.weight(1f)); LostConnection(true, 8, act("retry"), act("close")) }
    }
    @Test fun sidebar() = page("sidebar", "Terminal Remote", work = { press("Working for", "home"); press("Nothing running", "cloud"); press("laptop.example", "laptop"); press("New session", "new"); press("Settings", "settings") }) {
        Sidebar(listOf(Entry(home, "Working for 2 h 14 min", true, press = act("home")), Entry(cloud, "Nothing running", false, press = act("cloud"))), listOf(Entry(home, "home.example", false, press = act("home2")), Entry(cloud, "cloud.example", false, press = act("cloud2")), Entry(laptop, "laptop.example", false, press = act("laptop"))), act("close"), act("new"), act("settings"))
    }
    private val SAMPLE = "NAMES         STATUS\\ndrive         Up 6 days (healthy)\\nsearch        Up 6 days (healthy)\\noverview      Up 2 days (healthy)\\n\\nFilesystem   Size  Used  Use%%\\n/dev/vda1    160G   71G   47%%\\n/srv/data    900G  412G   46%%\\n"
    private fun sample() = shell("printf '$SAMPLE'; sleep 60").also { s -> until("the sample") { s.lines().any { "/srv/data" in it } } }
    private fun deal() = Deal(act("all"), act("seen"), act("last"), act("pick"), act("find"), act("about"), act("end"), act("leave"))
    @Test fun copy() = sample().use { s -> page("copy", "What do you need?", work = {
        for ((t, e) in listOf("Copy all text" to "all", "Copy what you see" to "seen", "Copy the last command" to "last", "Pick text by hand" to "pick", "Find in this session" to "find", "About Home Server" to "about", "End this session" to "end")) press(t, e)
        assertTrue(Finger.says("1,284 lines of this session, 96 KB"))
    }) { SessionScreen("Home Server", "Connected, 2 h 14 min", s, over = { SessionMenu("Home Server", "Address, key and files", Amount(1284, 98_400), false, Amount(18, 600), "df -h", deal()) }) } }
    @Test fun copyWhileAProgramFillsTheScreen() = page("copy-filled", "What do you need?", work = { assertFalse(Finger.says("Copy all text")); press("Copy what you see", "seen") }) { SessionScreen("Home Server", "Connected, 2 h 14 min", null, over = { SessionMenu("Home Server", "Address, key and files", null, true, Amount(18, 600), null, deal()) }) }
    @Test fun copied() = sample().use { s -> page("copied", "1,284 lines are copied", work = { press("Clear it", "clear") }) { SessionScreen("Home Server", "Connected, 2 h 14 min", s, note = { Copied("1,284 lines are copied", HIDDEN, clear = act("clear")) }) } }
    @Test fun tooMuch() = page("too-much", "This is too much", work = { press("Save all of it", "save"); press("Copy the end of it", "end"); press("Copy what you see", "seen"); press("Not now", "leave") }) { SessionScreen("Home Server", "Connected, 2 h 14 min", null, over = { TooMuch(Amount(48_210, 3_250_000), Amount(3_120, 262_144), Amount(18, 600), true, act("save"), act("end"), act("seen"), act("leave")) }) }
    @Test fun tooMuchInLargeLetters() = page("too-much-large", "This is too much", large = true) { SessionScreen("Home Server", "Connected, 2 h 14 min", null, over = { TooMuch(Amount(48_210, 3_250_000), Amount(3_120, 262_144), Amount(18, 600), true, {}, {}, {}, {}) }) }
    @Test fun pick() = sample().use { s -> var v: TerminalView? = null; var n = 0; page("pick", "3 lines are picked", work = {
        // A finger on the later handle, one line down and back to where it was.
        fun touch(what: Int, x: Float, y: Float, began: Long) = tool.runOnMainSync { val e = android.view.MotionEvent.obtain(began, android.os.SystemClock.uptimeMillis(), what, x, y, 0); v!!.onTouchEvent(e); e.recycle() }
        val looks = Session.Looks(); s.draw(Frame(), null, looks); val w = v!!; val cell = w.place(looks.picked[2], looks.picked[3]); val t = android.os.SystemClock.uptimeMillis()
        touch(android.view.MotionEvent.ACTION_DOWN, cell.x, cell.y, t); touch(android.view.MotionEvent.ACTION_MOVE, cell.x, cell.y + cell.high, t); touch(android.view.MotionEvent.ACTION_UP, cell.x, cell.y + cell.high, t)
        until("4 lines, there are $n") { n == 4 }; assertTrue(s.text(Session.Part.PICKED)!!.startsWith("drive") && "overview" in s.text(Session.Part.PICKED)!!)
        press("Copy", "copy"); press("All", "all"); press("Find", "find"); press("Stop picking", "leave")
        tool.runOnMainSync { w.stopPicking() }; assertNull(s.text(Session.Part.PICKED))
    }) {
        var lines by remember { mutableStateOf(3) }
        SessionScreen("Home Server", "Connected, 2 h 14 min", s, below = { PickBar(lines, act("copy"), act("all"), act("find"), act("leave")) }) { v = it; it.onPick = { k -> n = k; lines = k }; it.postDelayed({ it.pickCell(0, 1); s.pickMove(true, 7, 3) }, 200) }
    } }
    @Test fun find() = shell("printf 'drive   ready on port 8080\\ndrive   timeout after 30 s, trying again\\nsearch  index ready\\nsearch  timeout after 10 s, trying again\\nsearch  connected\\n'; sleep 60").use { s -> until("the sample") { s.lines().any { it == "search  connected" } }; page("find", "2 of 14", work = {
        until("the text stays when the keyboard comes: ${s.lines()}", 5) { s.lines().first() == "drive   ready on port 8080" }; val l = Session.Looks(); until("both places are marked again", 5) { s.draw(Frame(), null, l); l.hits == 2 }; assertEquals("the older one is the place", listOf(1), (0..1).filter { l.found[it * 5 + 4] == 1 }.map { l.found[it * 5 + 1] })
        press("The one before", "older"); press("The next one", "newer"); press("Stop finding", "leave"); Finger.write("Find in this session", "drive"); until("what was typed") { "typed drive" in did }
    }) {
        LaunchedEffect(Unit) { s.find("timeout"); s.step(newer = false); s.step(newer = false) }
        SessionScreen("Home Server", "Connected, 2 h 14 min", s, below = { FindBar("In docker compose logs", "Line 212 of 1,284", true, act("older"), act("newer")) }, head = { FindField("timeout", "2 of 14", act("leave"), act("go")) { did += "typed $it" } }) { v -> v.onFit = { v.postDelayed({ s.refind() }, 100) } }
    } }
    @Test fun start() = page("start", "Which computer first?", work = { press("Add a computer", "add"); press("Bring them", "bring") }) { StartScreen(null, act("add"), act("bring")) }
    @Test fun add() = page("add", "New computer", work = {
        press("Scan its code", "scan"); press("Bring them", "bring"); did.clear()
        Finger.press("Connect"); until("it says what is missing") { Finger.says("This is not an address") }; assertTrue("nothing was saved", did.isEmpty())
        Finger.write("Address", "ssh -p 2222 sam@home-server.example"); until("the line was taken apart") { Finger.says("sam") && Finger.says("Home Server, green, 2222") }
        Finger.press("Name, color and port"); until("the rest is there") { Finger.nodes().any { it.contentDescription == "Grey" } }; Finger.picture("add-more")
        val r = android.graphics.Rect(); assertEquals("the colors are in one row", 1, listOf("Green", "Red", "Blue", "Yellow", "Violet", "Grey").map { c -> Finger.nodes().first { it.contentDescription == c }.getBoundsInScreen(r); r.top }.toSet().size)
        Finger.press("Blue"); press("Connect", "Home Server sam@home-server.example:2222 BLUE")
        Finger.writeVisible("What you call it", "A named computer"); press("Connect", "A named computer sam@home-server.example:2222 BLUE")
    }) { AddScreen(null, Saved.Color.GREEN, "", act("back"), act("keys"), act("scan"), act("bring")) { did += "${it.name} ${it.to.user}@${it.to.host}:${it.to.port} ${it.color}" } }
    @Test fun change() = page("change", "Cloud Server", work = { press("Key", "keys"); press("Save", "Cloud Server sam@cloud.example") }) { AddScreen(cloud, Saved.Color.GREEN, "This phone, asks for your fingerprint", act("back"), act("keys"), act("scan"), act("bring")) { did += "${it.name} ${it.to.user}@${it.to.host}" } }
    @Test fun passwordOnce() = page("password", "Your password, just this once", work = {
        Finger.write("Password of sam", "correct horse"); assertFalse("nobody can read it over a shoulder", Finger.says("correct horse")); Finger.press("Show it"); until("it can be shown") { Finger.says("correct horse") }
        press("Let this phone in", "correct horse"); until("it is gone again") { !Finger.says("correct horse") }; press("Another way", "other")
    }) { PasswordOnce("Home Server", "sam", null, false, { did += String(it) }, act("other")) }
    @Test fun aComputerAsks() = page("ask", "Home Server asks", work = { Finger.write("Enter PIN", "1234"); press("Go on", "1234"); press("Stop", "null") }) { AskSheet("Home Server", "Enter PIN for 'chip': ", false) { did += it?.let(::String) ?: "null" } }
    @Test fun noPasswords() = page("no-passwords", "Cloud Server takes no passwords", work = { press("Ask Home Server", "ask"); press("Scan its code", "scan"); press("Copy a command", "copy"); press("Not now", "leave") }) { OtherWays("Cloud Server", true, "Home Server", null, false, act("ask"), act("scan"), act("copy"), "Not now", act("leave")) }
    @Test fun ready() { val o = listOf(Desk.Other(cloud, ""), Desk.Other(laptop, "")); page("ready", "It knows two more computers", work = { press("Add", "add Cloud Server"); press("Open Home Server", "open") }) { ReadyScreen("Home Server", o, { did += "add ${it.to.name}" }, {}, act("open")) } }
    @Test fun scan() = page("scan", "Hold the phone up to the code", work = { press("Type it instead", "type"); press("Light on", "lamp"); press("Back", "back") }) { Box(Modifier.fillMaxSize().background(Color(0xFF3A3B40))) { ScanLooks(null, null, false, act("lamp"), act("back"), act("type")) } }
    @Test fun files() {
        val now = System.currentTimeMillis() / 1000; fun f(n: String, size: Long, mode: Int = 420, ago: Long = 300) = Entry2(n, false, false, size, mode, now - ago)
        fun d(n: String, mode: Int = 493) = Entry2(n, true, false, 0, mode, now)
        page("files", "drive", work = {
            press("compose.yaml", "open compose.yaml"); press("Terminal here", "terminal"); Finger.press("Search"); Finger.write("Search in this folder", "READ"); until("only one is left") { Finger.says("README.md") && !Finger.says("backup.sh") }; Finger.press("Close the search")
            Finger.press("New file"); Finger.write("Name of the new file", "backup.sh"); Finger.press("Make it"); until("it refuses") { Finger.says("There is one already") }; Finger.write("Name of the new file", "new.yaml"); press("Make it", "make new.yaml"); press("srv", "go /srv")
        }) { FilesScreen(home, "/srv/drive", Folder("/srv/drive", listOf(d("data"), d("secrets", 448), f("compose.yaml", 2048), f("settings.yaml", 840, ago = 864_000), f(".env", 310), f("backup.sh", 1100, 493), f("README.md", 4096)), mapOf("data" to 14)), null, act("back"), { did += "go $it" }, { did += "open ${it.name}" }, { n -> if (n == "backup.sh") "There is one already" else { did += "make $n"; null } }, act("terminal"), act("retry")) }
    }
    /** While a folder is being fetched, nothing can be made in it yet. */
    @Test fun filesNotThereYet() = page("files-looking", "Looking", work = { assertTrue(Finger.nodes().none { it.isClickable && ("New file" in Finger.words(it) || "Terminal here" in Finger.words(it) || "Search" in Finger.words(it)) }) }) { FilesScreen(home, "/", null, null, {}, {}, {}, { null }, {}, {}) }
    private val yaml = "# Family drive\nservices:\n  drive:\n    image: drive:0.4.2\n    restart: unless-stopped\n    ports:\n      - \"127.0.0.1:8080:80\"\n    environment:\n      LANGUAGE: en\n      MAX_UPLOAD: 4096\n    volumes:\n      - ./data:/data\n"
    private fun code(t: String, work: (CodeView) -> Unit = {}): CodeView { var v: CodeView? = null; tool.runOnMainSync { v = CodeView(context).apply { yaml = true; show(t); work(this) } }; return v!! }
    @Test fun editor() {
        val v = code(yaml) { it.changed = setOf(9) }
        page("editor", "compose.yaml", work = {
            fun main(w: () -> Unit) = tool.runOnMainSync(w)
            fun text(): String { var r = ""; main { r = v.text.toString() }; return r }
            main { v.setSelection(yaml.indexOf("LANGUAGE")) }; Finger.press("More indent"); until("further in") { "        LANGUAGE" in text() }; Finger.press("Less indent"); until("back again") { text() == yaml }
            Finger.press("Comment"); until("a remark") { "      # LANGUAGE: en" in text() }; Finger.press("Undo"); until("undone") { text() == yaml }; Finger.press("Do again"); until("done again") { "# LANGUAGE" in text() }; Finger.press("Undo")
            Finger.press("Find"); Finger.write("Find", "volumes"); main { assertTrue(v.find("volumes")); assertEquals(yaml.indexOf("volumes"), v.selectionStart); assertTrue(!v.find("nowhere")) }
            press("Save", "save")
        }) { EditorScreen("compose.yaml", "Home Server, 1 change", Color(0xFFB9BDC6), v, Verdict("This YAML is fine", true), true, true, false, act("back"), act("save")) }
    }
    @Test fun mistake() {
        val bad = yaml.replace("      LANGUAGE", "       LANGUAGE"); val m = Check.look("compose.yaml", bad)!!; val (title, words) = words(m, bad); assertEquals("Line 9 is one space too far in", title); assertTrue(words, "LANGUAGE and MAX_UPLOAD belong together" in words)
        val v = code(bad) { it.changed = setOf(8, 9); it.wrong = 8 }
        page("mistake", title, work = { press("Fix it and save", "fix"); press("Keep editing", "edit"); press("Save anyway", "anyway") }) {
            EditorScreen("compose.yaml", "Home Server, 2 changes, not saved", Color(0xFFFFB4AB), v, Verdict(null, null), true, false, false, act("back"), act("save"), { MistakeSheet(title, words, "       LANGUAGE: en", "      LANGUAGE: en", act("fix"), act("edit"), act("anyway")) })
        }
    }
    @Test fun clash() {
        val v = code(yaml)
        page("clash", "This file has changed", work = { press("Keep both changes", "both"); press("Only mine", "mine"); press("Only theirs", "theirs") }) {
            EditorScreen("compose.yaml", "Home Server, 1 change, not saved", Color(0xFFFFC67D), v, Verdict(null, null), true, false, false, act("back"), act("save"), { ClashSheet("Home Server", "14:32", 4 to "    image: drive:0.4.3", 10 to "      MAX_UPLOAD: 4096", act("both"), act("mine"), act("theirs")) }, true)
        }
    }
    @Test fun connecting() = page("connecting", "Going to Home Server") { Connecting("Home Server") }
    @Test fun notConnected() = page("not-connected", "does not know this phone yet", work = { press("Try now", "retry"); press("Keys", "keys") }) { Column(Modifier.fillMaxSize().background(Color(0xFF121316)).safeDrawingPadding()) { Box(Modifier.weight(1f)); NotConnected("Home Server", "home.example", 22, Line.Why.KEY_NOT_ALLOWED, act("retry"), act("keys"), act("allow"), act("close")) } }
    @Test fun blockedByAndroid() = page("blocked", "Android blocks the way", work = { press("Allow it", "allow"); press("Close", "close") }) { Column(Modifier.fillMaxSize().background(Color(0xFF121316)).safeDrawingPadding()) { Box(Modifier.weight(1f)); NotConnected("Home Server", "home.example", 22, Line.Why.NEAR, act("retry"), act("keys"), act("allow"), act("close")) } }
    @Test fun writesLikeAPerson() {
        fun main(w: () -> Unit) = tool.runOnMainSync(w)
        val v = code("a:\n  - b: 1\n"); val o = android.view.inputmethod.EditorInfo()
        main {
            val c = v.onCreateInputConnection(o)!!; v.setSelection(2); c.commitText("\n", 1); assertEquals("a:\n  \n  - b: 1\n", v.text.toString()); v.undo(); assertEquals("a:\n  - b: 1\n", v.text.toString())
            v.setSelection(v.text.length - 1); c.commitText("\n", 1); c.commitText("c", 1); c.commitText(":", 1); assertEquals("a:\n  - b: 1\n    c:\n", v.text.toString()); v.undo(); assertEquals("letters are undone together", "a:\n  - b: 1\n    \n", v.text.toString()); v.redo(); assertEquals("a:\n  - b: 1\n    c:\n", v.text.toString())
            v.change("a:\n  - b: 2\n    c:\n"); v.undo(); assertEquals("a:\n  - b: 1\n    c:\n", v.text.toString())
            v.setSelection(0, v.text.length); v.indent(true); assertEquals("  a:\n    - b: 1\n      c:\n", v.text.toString()); v.indent(false); v.indent(false); assertEquals("a:\n  - b: 1\n    c:\n".replace("  - b", "- b").replace("    c", "  c"), v.text.toString())
        }
    }
    @Test fun colorsAndWords() {
        fun parts(l: String, y: Boolean = true) = Colors.of(l, y).map { l.substring(it.first, it.second) }
        assertEquals(listOf("image", "drive:0.4.2"), parts("    image: drive:0.4.2")); assertEquals(listOf("a", "1", "# x"), parts("- a: 1 # x")); assertEquals(listOf("\"8080:80\""), parts("  - \"8080:80\"")); assertEquals(listOf("# a: 1"), parts("# a: 1")); assertEquals(listOf("url", "http://x#y"), parts("url: http://x#y")); assertEquals(listOf("KEY", "a b"), parts("export KEY=a b", false)); assertEquals(listOf("\"a\"", "1"), parts("{\"a\": 1}", false))
        assertEquals(setOf(1), differs("a\nb\nc", "a\nx\nc")); assertEquals(setOf(1, 2), differs("a\nc", "a\nx\ny\nc")); assertEquals(emptySet<Int>(), differs("a", "a")); assertEquals(1, differs("a\nb\nc", "a\nc").size)
        val z = java.time.ZoneId.of("UTC"); val n = 1_798_329_600L; assertEquals("just now", ago(n, n, z)); assertEquals("5 minutes ago", ago(n - 300, n, z)); assertEquals("yesterday", ago(n - 86_400, n, z)); assertEquals("on November 30", ago(1_796_000_000, n, z)); assertEquals("840 bytes", size(840)); assertEquals("2 KB", size(2048))
        assertEquals("Home Server", Desk.spoken("home-server")); assertEquals("192.0.2.7", Desk.nameOf("192.0.2.7")); assertEquals("VPS", Desk.nameOf("vps.example.com")); assertEquals("VPS Ecosystem", Desk.spoken("vps-ecosystem"))
    }
    /** Twice the text size. Everything still has to be there and can be reached. */
    @Test fun largeText() {
        page("computer-large", "Home Server", true, { press("Files", "files"); press("Forget", "forget") }) { ComputerScreen(home, "Ready", true, "This phone", "Code confirmed", {}, {}, {}, {}, act("files"), {}, forget = act("forget")) }
        page("first-connection-large", "Is this really", true, { press("Don’t connect", "no") }) { FirstConnection("Home Server", one, {}, act("yes"), act("no")) }
        page("changed-computer-large", "Stopped", true, { press("I set it up again", "again") }) { ChangedComputer("Cloud Server", null, one, null, act("no"), act("again")) }
        page("keys-large", "Keys", true, { press("New key", "make") }) { KeysScreen(DeviceKey.Protection.HARDWARE, listOf(home, cloud), true, listOf("Old laptop"), {}, {}, {}, {}, {}, act("make")) }
    }
}
