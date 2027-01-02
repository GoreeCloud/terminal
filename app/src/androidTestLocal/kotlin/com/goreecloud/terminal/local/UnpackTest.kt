// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Archives that are as they should be, and archives that want to write where they may not. */
@RunWith(AndroidJUnit4::class)
class UnpackTest {
    private val work = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "unpack"); private val into = File(work, "into")
    @Before fun begin() { work.deleteRecursively(); into.mkdirs() }
    @After fun clean() { work.deleteRecursively() }
    private val out = ByteArrayOutputStream()
    private fun entry(name: String, type: Char = '0', text: String = "", link: String = "", mode: Int = 0x1A4) {
        val h = ByteArray(512); fun put(at: Int, s: String) { s.toByteArray().copyInto(h, at) }
        put(0, name); put(100, "%07o".format(mode)); put(124, "%011o".format(text.toByteArray().size)); h[156] = type.code.toByte(); put(157, link); put(257, "ustar"); put(263, "00")
        for (i in 148..155) h[i] = 32; put(148, "%06o".format(h.sumOf { it.toInt() and 0xFF })); h[154] = 0
        out.write(h); out.write(text.toByteArray()); out.write(ByteArray((512 - text.toByteArray().size % 512) % 512))
    }
    private fun unpack() = Unpack.tar((out.toByteArray() + ByteArray(1024)).inputStream(), into)
    private fun refused() { try { unpack() } catch (e: IOException) { return }; fail("this was not refused") }

    @Test fun keepsFilesFoldersAndLinks() {
        entry("./"); entry("./a/", '5', mode = 0x16D); entry("./a/run.sh", text = "echo hi\n", mode = 0x1ED); entry("./a/second", '1', link = "./a/run.sh"); entry("./short", '2', link = "a/run.sh"); entry("gone", '3'); entry("././@LongLink", 'L', "a/" + "x".repeat(150) + "\u0000"); entry("cut", text = "long"); unpack()
        assertEquals("echo hi\n", File(into, "short").readText()); assertEquals("echo hi\n", File(into, "a/second").readText()); assertTrue(File(into, "a/second").canExecute()); assertEquals("long", File(into, "a/" + "x".repeat(150)).readText())
        assertFalse("devices stay out", File(into, "gone").exists()); assertEquals("a folder stays open for the app", 0x1ED, Os.stat(File(into, "a").path).st_mode and 0x1FF)
    }
    @Test fun refusesToLeaveItsFolder() { entry("../out", text = "x"); refused(); assertFalse(File(work, "out").exists()) }
    @Test fun refusesToLeaveThroughALink() { entry("door", '2', link = ".."); entry("door/out", text = "x"); refused(); assertFalse(File(work, "out").exists()) }
    @Test fun refusesALinkToNowhere() { entry("a", '1', link = "../../secret"); refused() }
    @Test fun refusesWhatIsDamagedOrCut() { entry("a", text = "hello"); val b = out.toByteArray(); b[0] = 'b'.code.toByte(); try { Unpack.tar(b.inputStream(), into); fail("damaged") } catch (_: IOException) {}; try { Unpack.tar(out.toByteArray().copyOf(514).inputStream(), into); fail("cut") } catch (_: IOException) {} }
    @Test fun readsTheServersOfAPerson() { assertEquals(listOf("home", "cloud"), servers("Host home cloud\n  User sam\nHost *\n  Port 22\nHost -oProxyCommand=x bad;name\n")) }
    @Test fun understandsApt() { assertEquals(41, Work.of("dlstatus:1:41.9:Retrieving file 1 of 3")!!.percent); assertEquals("nodejs", Work.of("pmstatus:nodejs:64.2:Unpacking nodejs")!!.what); assertEquals(null, Work.of("E: something")) }
}
