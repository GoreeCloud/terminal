// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Intent
import android.os.Debug
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Program
import com.goreecloud.terminal.engine.Session
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How it feels. The numbers are reported, and the limits are those of docs/ROADMAP.md. An emulator only gets a wide one. */
@RunWith(AndroidJUnit4::class)
class SpeedTest {
    private val args = InstrumentationRegistry.getArguments()
    private val test = InstrumentationRegistry.getInstrumentation()
    private val phone = args.getString("phone") == "yes"

    private fun <T> shown(s: Session, name: String, work: (ProofActivity) -> T): T {
        ProofActivity.show = s; ProofActivity.name = name; ProofActivity.secure = args.getString("pictures") != "yes"
        val a = test.startActivitySync(Intent(test.targetContext, ProofActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as ProofActivity
        try { test.waitForIdleSync(); until("a first frame") { a.view.lines().isNotEmpty() || s.received == 0L }; return work(a) } finally { test.runOnMainSync { a.finish() }; test.waitForIdleSync(); ProofActivity.show = null }
    }
    private fun List<Double>.at(p: Double) = sorted()[(size * p).toInt().coerceAtMost(size - 1)]

    /**
     * From a key to the screen. The terminal of the system sends each typed letter straight back, so the letter comes
     * out behind everything that was printed before it, as it would in real use. A rare letter marks each key.
     */
    private fun keys(s: Session, a: ProofActivity, count: Int): List<Double> {
        val times = ArrayList<Double>(); val sent = AtomicLong(); val seen = AtomicLong(); val drawn = AtomicLong()
        s.tap = { b, n -> if (sent.get() != 0L && seen.get() == 0L) for (i in 0 until n) if (b[i] == 0x07.toByte() || b[i] == '~'.code.toByte()) { seen.set(System.nanoTime()); break } }
        test.runOnMainSync { a.view.onDrawn = { began -> if (seen.get() != 0L && began > seen.get() && drawn.get() == 0L) { drawn.set(1); a.view.viewTreeObserver.registerFrameCommitCallback { drawn.set(System.nanoTime()) } } } }
        repeat(count) {
            seen.set(0); drawn.set(0); sent.set(System.nanoTime()); s.type("~")
            // Output that is hidden behind newer output is not drawn on its own, so the next frame after it counts.
            until("a typed letter on the screen", 20) { a.view.postInvalidateOnAnimation(); drawn.get() > 1 }
            times += (drawn.get() - sent.get()) / 1e6; sent.set(0); SystemClock.sleep(30L + it * 7 % 40)
        }
        s.tap = null; test.runOnMainSync { a.view.onDrawn = null }
        return times
    }
    private fun limits(what: String, t: List<Double>, most: Double) {
        report("$what: middle ${"%.1f".format(t.at(.5))} ms, 95 of 100 within ${"%.1f".format(t.at(.95))} ms, worst ${"%.1f".format(t.max())} ms, ${t.size} keys")
        assertTrue("$what: ${t.at(.95)} ms", t.at(.95) < if (phone) most else 1000.0)
    }

    @Test fun typingWhenItIsQuiet() = shell("cat > /dev/null", cols = 48, rows = 40).use { s -> shown(s, "This phone") { a -> limits("typing, quiet", keys(s, a, 100), 50.0) } }

    @Test fun typingWhileALogIsPrinted() {
        // 100 MB of text like a build log, with colors.
        val log = File(test.targetContext.cacheDir, "log"); val line = "2026-12-26 03:12:55 \u001b[32mINFO\u001b[0m  build: compiled module %06d of the example in 0.%03d s\n"
        log.bufferedWriter().use { w -> var n = 0; var size = 0L; while (size < 100_000_000) { val l = line.format(n, n % 997); w.write(l); size += l.length; n++ } }
        val before = memory()
        Session(Program.start(listOf("/system/bin/sh", "-c", "sleep 1; while true; do cat ${log.path}; done"), ENV, 48, 40), 48, 40).use { s ->
            shown(s, "This phone") { a ->
                until("the log") { s.received > 1_000_000 }
                val r0 = s.received; val t0 = SystemClock.elapsedRealtime()
                val t = keys(s, a, 100)
                val speed = (s.received - r0) / 1e6 / ((SystemClock.elapsedRealtime() - t0) / 1e3)
                until("100 MB", 600) { s.received > 100_000_000 }
                report("log: ${"%.0f".format(speed)} MB a second while drawing, memory grew by ${memory() - before} MB")
                limits("typing, during heavy output", t, 50.0)
                assertTrue("memory stays within its limit", memory() - before < 150)
            }
        }
        log.delete()
    }
    /** How fast the engine takes text in when nobody looks. */
    @Test fun engineAlone() {
        val log = File(test.targetContext.cacheDir, "log2"); log.bufferedWriter().use { w -> repeat(600_000) { w.write("line $it \u001b[1mbold\u001b[0m and some more words of a usual length\n") } }
        val size = log.length(); val t0 = SystemClock.elapsedRealtime()
        Session(Program.start(listOf("/system/bin/cat", log.path), ENV, 80, 24), 80, 24).use { s -> until("the end", 300) { s.exit != null }; report("engine alone: ${"%.0f".format(size / 1e3 / (SystemClock.elapsedRealtime() - t0))} MB a second") ; assertTrue(s.lines(Frame()).any { "line 599999" in it }) }
        log.delete()
    }
    private fun memory(): Long { Runtime.getRuntime().gc(); val m = Debug.MemoryInfo(); Debug.getMemoryInfo(m); return m.totalPss / 1024L }

    /** The approved look, with a real shell and real results. */
    @Test fun picture() = shell("""m() { printf "\033]133;${'$'}1\007"; }; p() { m A; printf '\033[33m❯\033[0m \033[1m'; m B; printf '%s\033[0m\n' "${'$'}1"; m C; }; p 'uname -sm'; uname -sm; m 'D;0'; echo; p 'df -h /data'; df -h /data | cut -c1-46; m 'D;0'; echo; p 'ls /root'; ls /root 2>&1; m 'D;1'; echo; m A; printf '\033[33m❯\033[0m '; m B; exec cat""", cols = 48, rows = 40).use { s ->
        shown(s, "This phone") { a -> until("the last prompt") { s.results().size == 3 && s.results().last().second.isNotEmpty() }; SystemClock.sleep(args.getString("hold")?.toLong() ?: 1500); assertTrue(a.view.lines().any { "uname" in it }) }
    }
}
