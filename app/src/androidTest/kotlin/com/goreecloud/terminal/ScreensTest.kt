// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Collections

/** The approved screens: a picture of each for comparing, every button does its own thing, and nothing is too small to touch. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    private val tool = InstrumentationRegistry.getInstrumentation(); private val context = tool.targetContext
    private val did = Collections.synchronizedList(ArrayList<String>()); private fun act(what: String): () -> Unit = { did += what }
    private val home = Saved(1, "Home Server", Computer("home.example", 22, "sam")); private val cloud = Saved(2, "Cloud Server", Computer("cloud.example", 22, "sam"), Saved.Color.RED); private val laptop = Saved(3, "Laptop", Computer("laptop.example", 22, "sam"), Saved.Color.BLUE)
    private val one = HostKey("ssh-ed25519", "terminal example one".toByteArray()); private val two = HostKey("ssh-ed25519", "terminal example two".toByteArray())
    @After fun clean() { ProofActivity.page = null; ProofActivity.secure = true }

    private fun nodes(n: AccessibilityNodeInfo? = tool.uiAutomation.rootInActiveWindow): List<AccessibilityNodeInfo> = if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { nodes(n.getChild(it)) }
    private fun words(n: AccessibilityNodeInfo): String = nodes(n).flatMap { listOfNotNull(it.text, it.contentDescription) }.joinToString(" ")
    private fun button(text: String) = nodes().firstOrNull { it.isClickable && text in words(it) && it.isVisibleToUser } ?: nodes().firstOrNull { it.isClickable && text in words(it) }
    /** Shows a page, takes its picture, and gives back what a screen reader would find. */
    private fun page(name: String, waitFor: String, large: Boolean = false, work: () -> Unit = {}, content: @Composable () -> Unit) {
        ProofActivity.secure = false // made-up names and codes only
        ProofActivity.page = { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, if (large) 2f else 1f)) { content() } }
        val a = tool.startActivitySync(Intent(context, ProofActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            until(waitFor, 30) { nodes().any { waitFor in (it.text ?: it.contentDescription ?: "") } }; Thread.sleep(400)
            val d = context.resources.displayMetrics.density; val r = Rect()
            for (n in nodes().filter { it.isClickable && it.isVisibleToUser }) { n.getBoundsInScreen(r); val label = words(n); assertTrue("a button without words on $name", label.isNotBlank()); assertTrue("$label on $name is too small: ${r.width() / d} x ${r.height() / d}", r.width() >= 47.5f * d && (r.height() >= 47.5f * d || r.bottom >= context.resources.displayMetrics.heightPixels - 60 * d || r.top < 60 * d)) }
            File(context.filesDir, "pictures").run { mkdirs(); File(this, "$name.png").outputStream().use { tool.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }
            work()
        } finally { a.finish(); tool.waitForIdleSync(); ProofActivity.page = null }
    }
    private fun press(text: String, expected: String) {
        for (i in 0..6) { if (button(text)?.isVisibleToUser == true) break; nodes().firstOrNull { it.isScrollable }?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); Thread.sleep(250) }
        val b = button(text); assertNotNull(text, b); did.clear(); b!!.performAction(AccessibilityNodeInfo.ACTION_CLICK); until(text, 5) { did.isNotEmpty() }; assertEquals(text, listOf(expected), did.toList())
    }

    @Test fun computer() = page("computer", "Home Server", work = {
        for ((t, e) in listOf("Connect" to "connect", "Address" to "address", "Key" to "keys", "Goes through" to "through", "How I recognize it" to "recognize", "Forget" to "forget")) press(t, e)
        press("Keep my work alive", "alive=false production=false"); press("This is production", "alive=false production=true")
    }) {
        var c by remember { mutableStateOf(home) }
        ComputerScreen(c, "Ready, answers in 4 ms", true, "This phone, asks for your fingerprint", "Code confirmed on December 26", act("back"), act("more"), act("connect"), act("address"), act("keys"), act("through"), act("recognize"), { c = it; did += "alive=${it.keepAlive} production=${it.production}" }, act("forget"))
    }
    @Test fun keys() = page("keys", "Keys", work = { press("Add to a computer", "add"); press("Copy the public half", "copy"); press("Old laptop", "open Old laptop"); press("New key", "make"); press("Ask for my fingerprint", "ask=false") }) {
        var ask by remember { mutableStateOf(true) }
        KeysScreen(DeviceKey.Protection.HARDWARE, listOf(home, cloud, laptop), ask, listOf("Old laptop"), act("back"), act("add"), act("copy"), { ask = it; did += "ask=$it" }, { did += "open $it" }, act("make"))
    }
    @Test fun keysThatOpenNothing() = page("keys-empty", "Keys", work = { assertTrue(nodes().any { "no protected place" in (it.text ?: "") }); assertTrue(nodes().any { "opens nothing yet" in (it.contentDescription ?: "") }) }) { KeysScreen(DeviceKey.Protection.SOFTWARE, emptyList(), true, emptyList(), {}, {}, {}, {}, {}, {}) }
    @Test fun firstConnection() = page("first-connection", "Is this really", work = { assertTrue("the whole code", nodes().any { it.text?.toString()?.replace(" ", "") == one.code }); press("Copy the command", "copy ssh-keygen -lvf /etc/ssh/ssh_host_ed25519_key.pub"); press("It matches", "yes"); press("Don’t connect", "no") }) { FirstConnection("Home Server", one, { did += "copy $it" }, act("yes"), act("no")) }
    @Test fun changedComputer() = page("changed-computer", "Stopped", work = { press("Don’t connect", "no"); press("I set it up again", "again") }) { ChangedComputer("Cloud Server", "December 26", one, two, act("no"), act("again")) }
    @Test fun lostConnection() = page("lost-connection", "Your work goes on", work = { press("Try now", "retry"); press("Close", "close") }) {
        Column(Modifier.fillMaxSize().background(Color(0xFF121316)).safeDrawingPadding()) { Box(Modifier.weight(1f)); LostConnection(true, 8, act("retry"), act("close")) }
    }
    @Test fun sidebar() = page("sidebar", "Terminal", work = { press("Working for", "home"); press("Nothing running", "cloud"); press("laptop.example", "laptop"); press("New session", "new"); press("Settings", "settings") }) {
        Sidebar(listOf(Entry(home, "Working for 2 h 14 min", true, act("home")), Entry(cloud, "Nothing running", false, act("cloud"))), listOf(Entry(home, "home.example", false, act("home2")), Entry(cloud, "cloud.example", false, act("cloud2")), Entry(laptop, "laptop.example", false, act("laptop"))), act("close"), act("new"), act("settings"))
    }
    /** Twice the text size. Everything still has to be there and can be reached. */
    @Test fun largeText() {
        page("computer-large", "Home Server", true, { press("How I recognize it", "recognize"); press("Forget", "forget") }) { ComputerScreen(home, "Ready", true, "This phone", "Code confirmed", {}, {}, {}, {}, {}, {}, act("recognize"), {}, act("forget")) }
        page("first-connection-large", "Is this really", true, { press("Don’t connect", "no") }) { FirstConnection("Home Server", one, {}, act("yes"), act("no")) }
        page("changed-computer-large", "Stopped", true, { press("I set it up again", "again") }) { ChangedComputer("Cloud Server", null, one, null, act("no"), act("again")) }
        page("keys-large", "Keys", true, { press("New key", "make") }) { KeysScreen(DeviceKey.Protection.HARDWARE, listOf(home, cloud), true, listOf("Old laptop"), {}, {}, {}, {}, {}, act("make")) }
    }
}
