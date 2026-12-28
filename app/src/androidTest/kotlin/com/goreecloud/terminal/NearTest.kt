// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Android 17 keeps apps out of the network around the phone. A server on the USB cable does not show that, so this one uses real networks. */
@RunWith(AndroidJUnit4::class)
class NearTest {
    private val args = InstrumentationRegistry.getArguments(); private val tool = InstrumentationRegistry.getInstrumentation(); private val context = tool.targetContext
    private fun at(vararg b: Int) = InetAddress.getByAddress(ByteArray(b.size) { b[it].toByte() })
    private fun six(vararg start: Int) = InetAddress.getByAddress(ByteArray(16) { (start.getOrNull(it) ?: if (it == 15) 1 else 0).toByte() })
    private fun opens(host: String) = try { Socket().use { it.connect(InetSocketAddress(host, 22), 5000); it.soTimeout = 5000; it.getInputStream().read() == 'S'.code } } catch (e: IOException) { false }

    @Test fun knowsWhatIsCloseBy() {
        for (a in listOf(at(10, 1, 2, 3), at(172, 16, 0, 1), at(172, 31, 9, 9), at(192, 168, 4, 5), at(169, 254, 1, 1), at(100, 64, 0, 1), at(100, 127, 9, 9), six(0xfe, 0x80), six(0xfd, 0x12), six(0xfc))) assertTrue("$a is close by", Near.around(a))
        for (a in listOf(at(8, 8, 8, 8), at(127, 0, 0, 1), at(172, 32, 0, 1), at(100, 63, 0, 1), at(100, 128, 0, 1), at(192, 0, 2, 1), six(0x20, 0x01, 0x0d, 0xb8), six())) assertFalse("$a is not close by", Near.around(a))
    }
    @Test fun findsTheWayOnlyAfterAYes() {
        val hosts = args.getString("near")?.split(',') ?: emptyList(); assumeTrue(Build.VERSION.SDK_INT >= 37 && hosts.isNotEmpty())
        val near = (context.applicationContext as App).desk.near; assertFalse("nobody has agreed yet", near.allowed)
        // An app without a screen may not use the network at all, and would prove nothing.
        val a = tool.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); tool.runOnMainSync { a.setShowWhenLocked(true) }
        try {
            Thread.sleep(1500)
            val before = hosts.map { opens(it) to near.blocks(it) }; before.forEachIndexed { i, (o, b) -> Log.i("GCPROOF", "near[$i] without: opens=$o blocks=$b") }
            // Android's own question comes up, and the answer reaches the one who waits.
            val first = hosts.first { near.blocks(it) }; var back = false; val t = kotlin.concurrent.thread { near.ask(first); back = true }
            until("Android asks") { Finger.nodes().any { it.text?.toString() == "Allow" } }; Finger.picture("android-asks")
            var n: android.view.accessibility.AccessibilityNodeInfo? = Finger.nodes().first { it.text?.toString() == "Allow" }; while (n != null && !n.isClickable) n = n.parent; n!!.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
            t.join(10_000); assertTrue("the one who waits goes on", back); assertTrue(near.allowed)
            val after = hosts.map { opens(it) }; after.forEachIndexed { i, o -> Log.i("GCPROOF", "near[$i] with: opens=$o") }
            assertTrue("all servers answer after a yes: $after", after.all { it }); hosts.forEach { assertFalse(near.blocks(it)) }
            before.forEachIndexed { i, (o, b) -> assertEquals("what the app says about server $i is what Android does", !o, b) }
        } finally { a.finish(); tool.waitForIdleSync() }
    }
}
