// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import java.io.File

/** Uses the screen the way a screen reader does: it finds things by their words and presses them. */
object Finger {
    private val tool = InstrumentationRegistry.getInstrumentation(); private val context get() = tool.targetContext
    // The password manager of a phone shows a small window of its own at a field for a password. It is not part of the app, so the app's window is taken instead.
    private val filler by lazy {
        tool.uiAutomation.run { serviceInfo = serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }
        ParcelFileDescriptor.AutoCloseInputStream(tool.uiAutomation.executeShellCommand("settings get secure autofill_service")).bufferedReader().readText().trim().substringBefore('/')
    }
    private fun root(): AccessibilityNodeInfo? {
        val a = tool.uiAutomation.rootInActiveWindow
        if (a == null || a.packageName == context.packageName || nodes(a).none { it.packageName == filler }) return a
        return tool.uiAutomation.windows.firstNotNullOfOrNull { w -> w.root?.takeIf { it.packageName == context.packageName } } ?: a
    }
    fun nodes(n: AccessibilityNodeInfo? = root()): List<AccessibilityNodeInfo> = if (n == null) emptyList() else listOf(n) + (0 until n.childCount).flatMap { nodes(n.getChild(it)) }
    fun words(n: AccessibilityNodeInfo): String = nodes(n).flatMap { listOfNotNull(it.text, it.contentDescription) }.joinToString(" ")
    fun says(text: String) = nodes().any { text in (it.text ?: "") || text in (it.contentDescription ?: "") }
    fun waits(text: String, seconds: Int = 30) = until("$text on the screen, there is: ${nodes().mapNotNull { it.text ?: it.contentDescription }.take(30)}", seconds) { says(text) }
    // The smallest thing with these words: a list also has the words of what is in it.
    private fun find(text: String): AccessibilityNodeInfo? { val all = nodes().filter { it.isClickable && it.isEnabled && text in words(it) }; return all.filter { it.isVisibleToUser }.minByOrNull { words(it).length } ?: all.minByOrNull { words(it).length } }
    /** Scrolls until [text] can be pressed. */
    fun reach(text: String): AccessibilityNodeInfo {
        until("$text can be pressed", 10) { find(text) != null || nodes().any { it.isScrollable } }
        for (i in 0..8) { if (find(text)?.isVisibleToUser == true) break; nodes().filter { it.isScrollable }.forEach { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }; Thread.sleep(250) }
        return find(text) ?: throw AssertionError("$text can't be pressed, there is: ${nodes().filter { it.isClickable }.map(::words)}")
    }
    fun press(text: String) { reach(text).performAction(AccessibilityNodeInfo.ACTION_CLICK); tool.waitForIdleSync(); Thread.sleep(300) }
    /** Everything that Android tells a screen reader, for a test that does not find its way. */
    fun tree(n: AccessibilityNodeInfo? = root(), deep: Int = 0): String = if (n == null) "nothing" else "\n" + " ".repeat(deep) + "${n.className?.toString()?.substringAfterLast('.')} text=${n.text?.toString()?.take(40)} says=${n.contentDescription} hint=${n.hintText} state=${if (android.os.Build.VERSION.SDK_INT >= 30) n.stateDescription else ""} label=${n.labeledBy?.text} edit=${n.isEditable} focus=${n.isFocusable} reader=${n.isScreenReaderFocusable}" + (0 until n.childCount).joinToString("") { n.getChild(it)?.let { c -> tree(c, deep + 1) } ?: "" }
    /** Fills the field with this name. A person with a screen reader has to hear the name at the field itself. Compose puts it into a node right inside the field, and that is where a reader takes it from. */
    fun write(field: String, text: String) {
        fun f() = nodes().firstOrNull { it.isEditable && nodes(it).any { c -> field in (c.contentDescription ?: "") } }
        val end = System.nanoTime() + 10_000_000_000L; while (f() == null && System.nanoTime() < end) Thread.sleep(100)
        val n = f() ?: throw AssertionError("no field says that it is $field: ${tree()}")
        n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }); tool.waitForIdleSync(); Thread.sleep(300)
    }
    /** An ordinary, non-secret field whose exact value must be visible before proceeding. */
    fun writeVisible(field: String, text: String) {
        fun find() = nodes().firstOrNull { it.isEditable && nodes(it).any { c -> field in (c.contentDescription ?: "") } }
        for (i in 0..8) {
            val n = find()
            if (n?.isVisibleToUser == true) break
            // A field in the expanded form may exist in the tree before it is on screen.
            if (n != null) n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
            if (find()?.isVisibleToUser != true)
                nodes().filter { it.isScrollable }.forEach { it.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) }
            tool.waitForIdleSync(); Thread.sleep(250)
        }
        val n = find()?.takeIf { it.isVisibleToUser } ?: throw AssertionError("the field $field is not visible")
        assertTrue("the field $field accepts text", n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }))
        tool.waitForIdleSync()
        // The action may be accepted before Compose has updated the screen.
        until("the field $field contains the new value", 10) { find()?.text?.toString() == text }
    }
    /** Everything that can be pressed has words and is large enough for a finger. What is cut off by the edge of the screen is left out. */
    fun sizes(where: String) {
        val m = context.resources.displayMetrics; val d = m.density; val r = Rect()
        for (n in nodes().filter { it.isClickable && it.isVisibleToUser }) {
            n.getBoundsInScreen(r); val label = words(n); assertTrue("a button without words on $where", label.isNotBlank() || n.isEditable)
            assertTrue("$label on $where is too small: ${r.width() / d} x ${r.height() / d}", (r.width() >= 47.5f * d || r.left <= 24 * d || r.right >= m.widthPixels - 24 * d) && (r.height() >= 47.5f * d || r.bottom >= m.heightPixels - 90 * d || r.top < 60 * d))
        }
    }
    fun picture(name: String) = File(context.filesDir, "pictures").run { mkdirs(); File(this, "$name.png").outputStream().use { tool.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) } }
}
