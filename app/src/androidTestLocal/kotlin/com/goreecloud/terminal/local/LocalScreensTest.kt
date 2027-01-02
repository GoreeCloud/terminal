// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.ENV
import com.goreecloud.terminal.Finger
import com.goreecloud.terminal.ProofActivity
import com.goreecloud.terminal.engine.Program
import com.goreecloud.terminal.engine.Session
import com.goreecloud.terminal.ui.Ink
import com.goreecloud.terminal.ui.SessionScreen
import com.goreecloud.terminal.until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/** The approved drawings 29 to 35: a picture of each for comparing, every button does its own thing, and nothing is too small to touch. */
@RunWith(AndroidJUnit4::class)
class LocalScreensTest {
    private val tool = InstrumentationRegistry.getInstrumentation(); private val did = Collections.synchronizedList(ArrayList<String>()); private fun act(what: String): () -> Unit = { did += what }
    @After fun clean() { ProofActivity.page = null; ProofActivity.secure = true }
    private fun page(name: String, waitFor: String, large: Boolean = false, work: () -> Unit = {}, content: @Composable () -> Unit) {
        ProofActivity.secure = false
        ProofActivity.page = { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, if (large) 2f else 1f)) { content() } }
        val a = tool.startActivitySync(Intent(tool.targetContext, ProofActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try { Finger.waits(waitFor); Thread.sleep(400); Finger.sizes(name); Finger.picture(name); work() } finally { a.finish(); tool.waitForIdleSync(); ProofActivity.page = null }
    }
    private fun press(text: String, expected: String) { val b = Finger.reach(text); did.clear(); b.performAction(AccessibilityNodeInfo.ACTION_CLICK); until(text, 5) { did.isNotEmpty() }; assertEquals(text, listOf(expected), did.toList()); tool.waitForIdleSync(); Thread.sleep(100) }
    private fun sample(text: String) = Session(Program.start(listOf("/system/bin/sh", "-c", "m() { printf \"\\033]133;\$1\\007\"; }; c() { m A; printf \"\\033[38;2;${"$"}{4:-255;180;84}m${"$"}{3:-❯}\\033[0m \\033[1m\"; m B; printf '%s\\033[0m\\n' \"\$1\"; m C; printf \"\$2\"; m 'D;0'; echo; }; $text; sleep 60"), ENV, 46, 24), 46, 24)

    @Test fun firstStart() = page("local-start", "A computer inside your phone", work = { press("Open it", "go") }) { FirstStart(Debian.State.Missing, act("go")) }
    @Test fun firstStartLarge() = page("local-start-large", "A computer inside your phone", large = true, work = { press("Open it", "go") }) { FirstStart(Debian.State.Missing, act("go")) }
    @Test fun movingIn() = page("local-moving", "Moving in") { FirstStart(Debian.State.Unpacking(42), {}) }
    @Test fun noRoom() = page("local-no-room", "not enough room", work = { press("Try again", "go") }) { FirstStart(Debian.State.Failed("There is not enough room on the phone."), act("go")) }
    @Test fun session() = sample("c ls '\\033[38;2;255;198;125mrecipes\\033[0m   budget.csv   backup.sh\\n\\033[38;2;255;198;125mtrips\\033[0m     todo.md\\n'; c 'python3 sum.py budget.csv' 'Groceries   412.80\\nGarden       96.15\\nTogether    508.95\\n'; c ./backup.sh '14 files are packed into notes.tar.gz\\n'; m A; printf '\\033[38;2;255;180;84m❯\\033[0m '; m B").use { s ->
        page("local-session", "This phone", work = { press("Open tabs and places", "menu"); press("Session options", "options") }) { SessionScreen("This phone", "~/notes", s, act("menu"), act("options"), chip = { Chip(Debian.Who.ME, null) }, menuSays = "Open tabs and places") } }
    @Test fun root() = sample("c whoami 'root\\n' '#' '255;180;171'; c 'apt install nodejs' 'Installing:\\n  nodejs\\n' '#' '255;180;171'").use { s ->
        page("local-as-root", "Installing nodejs") { SessionScreen("Root, inside Terminal", "/etc", s, note = { RootNote(Work(false, "nodejs", 64)) }, chip = { Chip(Debian.Who.ROOT, null) }, ring = Ink.red, menuSays = "Open tabs and places") } }
    @Test fun server() = sample("c 'scp notes.tar.gz home:' 'notes.tar.gz   100%%   2.4 MB\\n'; c 'ssh home' '\\033[38;2;169;221;185mNow you are on home\\033[0m\\n'; c 'df -h /srv/data' 'Size  Used  Free\\n900G  412G  488G\\n' '❯' '169;221;185'").use { s ->
        page("local-ssh", "from this phone") { SessionScreen("home", "from this phone, 4 min", s, chip = { Chip(Debian.Who.ME, "home") }, ring = Ink.green, menuSays = "Open tabs and places") } }
    @Test fun becomeRoot() = page("local-root", "You are the boss", work = { press("Open as root", "yes"); press("Keep a copy first", "keep"); press("Not now", "no") }) { BecomeRoot("", null, null, null, act("yes"), act("keep"), act("back"), act("no")) }
    @Test fun becomeRootWithACommand() = page("local-root-command", "apt install nodejs", large = true, work = { press("Open as root", "yes"); press("Keep a new copy", "keep"); press("Go back to the copy", "back") }) { BecomeRoot("apt install nodejs ", "January 2, 14:05", null, null, act("yes"), act("keep"), act("back"), act("no")) }
    @Test fun tools() {
        val list = listOf(Tool("nodejs", "Node.js", "Run JavaScript", "js"), Tool("neovim", "Neovim", "Edit text like a pro", "vi"), Tool("ffmpeg", "FFmpeg", "Video and sound", "ff"), Tool("rustc", "Rust", "Build fast programs", "rs"), Tool("docker-cli", "Docker client", "For the Docker of your servers", "do"))
        page("local-tools", "Ready from the start", work = { press("Add Node.js", "add nodejs"); press("Try again Docker client", "add docker-cli"); press("Back", "back") }) {
            ToolsScreen("", list, false, false, { when (it.pack) { "ffmpeg" -> Tools.State.Adding(31); "rustc" -> Tools.State.Here; "docker-cli" -> Tools.State.Failed("Debian could not be reached."); else -> Tools.State.Absent } }, { mapOf("nodejs" to "48 MB", "neovim" to "22 MB", "ffmpeg" to "61 MB", "rustc" to "210 MB")[it.pack] }, act("back"), {}, {}) { did += "add ${it.pack}" }
        }
    }
    @Test fun sidebar() = page("local-sidebar", "Open now", work = { press("Root, inside Terminal", "root"); press("Close This phone", "close here"); press("Home folder", "files"); press("Tools", "tools"); press("ssh cloud", "cloud"); press("New tab", "new") }) {
        Box(androidx.compose.ui.Modifier) { LocalSidebar(listOf(Way("This phone", "~/notes", true, { Chip(Debian.Who.ME, null, 40.dp(), 13.dp()) }, act("close here"), act("here")), Way("Root, inside Terminal", "Installing nodejs", chip = { Chip(Debian.Who.ROOT, null, 40.dp(), 13.dp()) }, press = act("root")), Way("home", "from this phone, 4 min", chip = { Chip(Debian.Who.ME, "home", 40.dp(), 13.dp()) }, press = act("home"))),
            listOf(Way("Home folder", "14 files", chip = { Spot(Marks.HOUSE) }, press = act("files")), Way("Tools", "47 packages are ready", chip = { Spot(Marks.BOOK) }, press = act("tools")), Way("cloud", "ssh cloud", chip = { Named("cloud") }, press = act("cloud"))), act("close"), act("new")) }
    }
    private fun Int.dp() = androidx.compose.ui.unit.Dp(toFloat())
}
