// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.core.Blocks
import com.goreecloud.terminal.core.Paste
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.engine.Program
import com.goreecloud.terminal.engine.Session
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

fun report(line: String) { android.util.Log.i("GCPROOF", line) }
fun until(what: String, seconds: Int = 20, check: () -> Boolean) {
    val end = System.nanoTime() + seconds * 1_000_000_000L
    while (!check()) { if (System.nanoTime() > end) fail("waited $seconds s for: $what"); Thread.sleep(20) }
}
fun Session.lines(f: Frame = Frame()): List<String> { draw(f); return (0 until f.rows).map(f::text) }
val ENV = mapOf("TERM" to "xterm-256color", "PATH" to "/system/bin", "HOME" to "/", "PS1" to "$ ")
fun shell(vararg script: String, cols: Int = 60, rows: Int = 20) = Session(Program.start(if (script.isEmpty()) listOf("/system/bin/sh") else listOf("/system/bin/sh", "-c", script[0]), ENV, cols, rows), cols, rows)

@RunWith(AndroidJUnit4::class)
class EngineTest {
    // The frame only brings what changed, so one frame is kept for each session here.
    private fun Session.shows(f: Frame, text: String) = lines(f).any { text in it }

    @Test fun showsWhatAProgramPrints() = shell("printf 'one\\ntwo \\033[1;31mred\\033[0m gr\\303\\274n \\346\\274\\242 end\\n'; sleep 30").use { s ->
        val f = Frame()
        until("the text") { s.shows(f, "end") }
        assertEquals("one", f.text(0)); assertEquals("two red grün 漢 end", f.text(1))
        assertEquals(Frame.BOLD, f.flags(4, 1) and Frame.BOLD); assertTrue("red is red", f.color(4, 1) != f.color(0, 1))
        assertEquals("a wide letter takes two cells", Frame.WIDE, f.flags(13, 1) and Frame.WIDE); assertEquals(Frame.SKIP, f.flags(14, 1) and Frame.SKIP)
        assertFalse("nothing new, so nothing to draw", s.draw(f))
    }
    /** A view that is new, or that showed another session before, gets every line and not only those that changed. */
    @Test fun aNewViewSeesEverything() = shell("printf 'one\\ntwo\\n'; sleep 30").use { a -> shell("printf 'red\\n'; sleep 30").use { b ->
        val f = Frame(); until("the text") { "two" in a.lines(f) }
        assertEquals(listOf("one", "two"), a.lines(Frame()).take(2)); until("the other session") { "red" in b.lines(f) }; assertEquals(listOf("red", ""), b.lines(f).take(2)); assertEquals(listOf("one", "two"), a.lines(f).take(2))
    } }
    /** A new program takes over, such as a new connection. What the old one printed stays above, even if it was in the middle of an editor. */
    @Test fun anotherProgramTakesOver() {
        for ((end, last) in listOf("" to "two", "\\033[?1049h\\033[2J\\033[Hvim\\033[?25l\\033[2;5r\\033[1m" to "two")) shell("printf 'one\\n$last\\n$end'; exit 1").use { s ->
            until("the end") { s.exit != null }; s.again(Program.start(listOf("/system/bin/sh", "-c", "printf 'new\\n'; stty size; sleep 30"), ENV, 60, 20))
            until("the new program, there is ${s.lines(Frame())}") { "20 60" in s.lines(Frame()) }; assertEquals(listOf("one", "two", "new", "20 60"), s.lines(Frame()).filter(String::isNotEmpty)); assertTrue("the cursor is back", Frame().let { s.draw(it); it.cursorX >= 0 }); assertEquals(null, s.exit)
        }
    }
    @Test fun lettersMadeOfSeveral() = shell("printf 'e\\314\\201 x\\n'; sleep 30").use { s -> val f = Frame(); until("the text") { s.shows(f, "x") }; assertEquals("e\u0301 x", f.text(0)) }
    @Test fun typesIntoAShell() = shell().use { s ->
        val f = Frame(); until("a prompt") { s.shows(f, "$") }
        s.type("echo \$((6*7))"); s.key(Keys.ENTER); until("42") { f.run { s.lines(this) }.contains("42") }
        s.type("sleep 100"); s.key(Keys.ENTER); Thread.sleep(300); s.key(Keys.letter('c'), Keys.CTRL, 'c'.code)
        s.type("echo back"); s.key(Keys.ENTER); until("ctrl+c stops a program") { s.lines(f).contains("back") }
        s.resize(33, 11, 330, 220); s.type("stty size"); s.key(Keys.ENTER); until("the new size") { s.shows(f, "11 33") }
        assertEquals(33, f.cols); assertEquals(11, f.rows)
    }
    @Test fun saysHowAProgramEnded() {
        for ((script, code) in listOf("exit 0" to 0, "exit 7" to 7, "kill -9 $$" to -9)) {
            val done = CountDownLatch(1); var got = 99
            val s = Session(Program.start(listOf("/system/bin/sh", "-c", "sleep 0.3; $script"), ENV, 20, 5), 20, 5); s.onEnd = { got = it; done.countDown() }
            assertTrue(done.await(20, TimeUnit.SECONDS)); assertEquals(script, code, got); s.close(); s.close()
        }
        Session(Program.start(listOf("/no/such/program"), ENV, 20, 5), 20, 5).use { s -> until("the end") { s.exit != null }; assertEquals(127, s.exit) }
    }
    @Test fun knowsCommandsAsBlocks() = shell("m() { printf \"\\033]133;\$1\\007\"; }; m A; printf '> '; m B; printf 'ls\\n'; m C; printf 'a\\nb\\n'; m 'D;0'; m A; m B; printf 'false\\n'; m C; m 'D;1'; sleep 30").use { s ->
        val f = Frame(); val marks = ArrayList<Session.Mark>(); until("two commands") { s.results().size == 2 && s.results()[1].second.isNotEmpty() }
        assertTrue(s.results()[0].second, s.results()[0].second.startsWith("Done, ")); assertEquals("Failed, code 1", s.results()[1].second)
        s.draw(f, marks); assertEquals(listOf(3, 0), marks.map { it.row }); assertEquals(listOf(true, false), marks.map { it.failed }); assertEquals("> ls", f.text(0))
    }
    /** What a server must not be able to do with its output. */
    @Test fun hostileOutputDoesNothing() {
        // Asks for the clipboard, for the title, sets the clipboard, sends a picture, and prints broken bytes.
        val bad = "printf '\\033]52;c;?\\007\\033]2;rm -rf x\\007\\033[21t\\033]52;c;cm0gLXJmIHg=\\007\\033_Ga=T,f=100,t=f;L2V0Yy9wYXNzd2Q=\\033\\\\\\377\\376\\360\\237'; cat -v & sleep 1; echo; echo end; wait"
        shell(bad).use { s -> val f = Frame(); until("the end") { s.lines(f).contains("end") }; Thread.sleep(300); val all = s.lines(f).joinToString("\n"); assertFalse(all, "rm" in all || "cm0" in all || "^[]52" in all) }
        // Very long lines, deep nesting of nothing, and random bytes: it has to stay alive and in its limits.
        shell("head -c 3000000 /dev/zero | tr '\\0' x; head -c 2000000 /dev/urandom; printf '\\033c'; echo; echo alive; sleep 30").use { s -> val f = Frame(); until("it lives", 60) { s.lines(f).contains("alive") } }
    }
    @Test fun aProgramSeesNothingOfTheApp() = shell("ls /proc/self/fd | wc -l; env | sort; sleep 30").use { s ->
        val f = Frame(); until("the list") { s.shows(f, "TERM") }; val all = s.lines(f)
        assertTrue(all[0], all[0].trim().toInt() <= 5); assertTrue(all.none { "ANDROID" in it })
    }
    @Test fun refusesBadCalls() {
        for (bad in listOf<() -> Unit>({ Program.start(listOf("sh"), ENV, 9, 9) }, { Program.start(listOf("/system/bin/sh", "a\u0000b"), ENV, 9, 9) }, { Program.start(emptyList(), ENV, 9, 9) })) try { bad(); fail("it was let through") } catch (_: IllegalArgumentException) {}
    }
    @Test fun theCoreRunsInCodi() {
        Blocks.new(10).use { b -> b.begin("ls", 0, 100); b.finish(0, 1, 350); assertEquals("Done, 0.3 s", b.result(0)) }
        Paste.read("cd /srv\nsudo rm -rf old").use { p -> assertTrue(p.ask()); assertEquals(1, p.riskLine(0)); assertEquals("Deletes a folder for good", p.risk(0)) }
        try { Blocks.new(0); fail("a limit of 0") } catch (_: com.goreecloud.terminal.core.CodiException) {}
    }
    @Test fun snapshotIncludesScrollbackWithoutChangingViewport() =
        shell("printf 'first\\n  second\\nthird\\nfourth\\nfifth\\n\\033[31mabcdefghi\\033[0m\\nend\\n'; sleep 30", cols = 8, rows = 3).use { s ->
            until("last line") { s.lines().any { it == "end" } }
            s.scroll(-2)
            val before = s.lines()
            val copy = s.snapshot() ?: error("unexpected size limit")
            assertTrue(copy.contains("first\n  second\nthird\nfourth\nfifth\nabcdefghi\nend"))
            assertFalse(copy.contains('\u001b'))
            assertEquals(before, s.lines())
            assertNull(s.snapshot(4))
            assertEquals(copy, s.snapshot())
        }

    @Test fun snapshotDoesNotCrossSessions() =
        shell("printf 'one\\n'; sleep 30").use { a ->
            shell("printf 'two\\n'; sleep 30").use { b ->
                until("one") { a.lines().contains("one") }
                until("two") { b.lines().contains("two") }
                assertTrue(a.snapshot()!!.contains("one"))
                assertFalse(a.snapshot()!!.contains("two"))
                assertTrue(b.snapshot()!!.contains("two"))
                assertFalse(b.snapshot()!!.contains("one"))
            }
        }

    @Test fun snapshotRefusesAlternateScreenAndClosedSession() {
        val s = shell("printf 'normal\\n\\033[?1049h\\033[Hother\\n'; sleep 30")
        s.use {
            until("alternate screen") { s.lines().contains("other") }
            try { s.snapshot(); fail("alternate screen was accepted") } catch (_: IllegalStateException) {}
        }
        try { s.snapshot(); fail("closed session was accepted") } catch (_: IllegalStateException) {}
    }

    @Test fun snapshotPreservesUtf8AndRemovesControlSequences() =
        shell("printf 'e\\314\\201 \\346\\274\\242 \\360\\237\\230\\200\\n\\033]52;c;YQ==\\007end\\n'; sleep 30").use { s ->
            until("end") { s.lines().contains("end") }
            val copy = s.snapshot()!!
            assertTrue(copy.contains("e\u0301 漢 😀"))
            assertTrue(copy.contains("end"))
            assertFalse(copy.contains("YQ=="))
            assertFalse(copy.contains('\u001b'))
        }

    @Test fun picksTextAndKeepsItWhileMoreIsPrinted() = shell("printf 'NAMES STATUS\\ndrive up six days\\nsearch up\\n'; read x; for i in 1 2 3 4 5 6 7 8 9; do echo line\$i; done; sleep 30", cols = 30, rows = 5).use { s ->
        until("the text") { s.lines().any { it == "search up" } }
        assertFalse("nothing is there", s.pick(25, 3)); assertNull(s.text(Session.Part.PICKED))
        assertTrue(s.pick(1, 1)); assertEquals("drive", s.text(Session.Part.PICKED))
        s.pickMove(later = true, x = 5, y = 2); assertEquals("drive up six days\nsearch", s.text(Session.Part.PICKED))
        // Past the other end: the person goes back to the line above.
        s.pickMove(later = true, x = 6, y = 0); assertEquals("STATUS\nd", s.text(Session.Part.PICKED)); s.pickMove(later = true, x = 5, y = 2)
        val looks = Session.Looks(); val f = Frame(); s.draw(f, null, looks); assertTrue(looks.any); assertEquals(listOf(0, 1, 5, 2, 0), looks.picked.toList())
        s.type("\n"); until("more lines") { s.lines().any { it == "line9" } }
        assertEquals("it moved with its text", "drive up six days\nsearch", s.text(Session.Part.PICKED))
        assertTrue(s.pickAll()); assertTrue(s.text(Session.Part.PICKED)!!.let { it.startsWith("NAMES") && it.endsWith("line9") })
        s.unpick(); assertNull(s.text(Session.Part.PICKED)); s.draw(f, null, looks); assertFalse(looks.any)
    }
    @Test fun keepsTheTextInSightWhenTheScreenGetsLowerWhileFinding() = shell("printf 'one\\ntwo needle\\nthree\\nfour needle\\nfive\\n'; sleep 30", cols = 40, rows = 20).use { s ->
        until("the text") { s.lines().any { it == "five" } }
        s.find("needle"); assertEquals(2, s.step(newer = false)?.at); assertEquals(1, s.step(newer = false)?.at)
        s.resize(40, 12, 400, 240); assertEquals(listOf("one", "two needle", "three", "four needle", "five"), s.lines().take(5))
        val h = s.refind()!!; assertEquals("the same place as before", listOf(1, 2, 2), listOf(h.at, h.of, h.row)); assertNull("only once", s.refind())
        s.resize(40, 8, 400, 160); assertEquals("the next step goes on from there", 2, s.step(newer = true)?.at); assertEquals("one", s.lines().first())
        s.find(null); s.resize(40, 12, 400, 240); assertNull(s.refind())
    }
    @Test fun findsWordsInEverythingThatIsKept() = shell("i=0; while [ \$i -lt 300 ]; do i=\$((i+1)); case \$i in 7|150|290) echo \"\$i Time-Out here\";; *) echo \"\$i nothing\";; esac; done; sleep 30", cols = 40, rows = 10).use { s ->
        until("the end") { s.lines().any { it == "300 nothing" } }
        s.find("time-out"); val a = s.step(newer = false)!!; assertEquals("the newest first", listOf(3, 3, 290), listOf(a.at, a.of, a.row)); assertTrue("it is shown", s.lines().any { it == "290 Time-Out here" })
        val b = s.step(newer = false)!!; assertEquals(listOf(2, 150), listOf(b.at, b.row)); assertTrue(s.lines().any { it == "150 Time-Out here" })
        val looks = Session.Looks(); val f = Frame(); s.draw(f, null, looks); assertEquals(1, looks.hits); assertEquals(listOf(4, 149, 11, 149, 1), looks.found.take(5))
        assertEquals(3, s.step(newer = true)!!.at); assertEquals("around the end", 1, s.step(newer = true)!!.at); assertTrue(s.lines().any { it == "7 Time-Out here" })
        s.find("not there"); assertNull(s.step(newer = false)); s.find(null); assertNull(s.step(newer = false)); s.draw(f, null, looks); assertEquals(0, looks.hits)
    }
    @Test fun aLineThatWasBrokenIsFoundAndCopiedWhole() = shell("printf 'aaaaaaaaaaaaaaaaNEEDLEbbbb\\nend\\n'; sleep 30", cols = 20, rows = 6).use { s ->
        until("the end") { s.lines().any { it == "end" } }
        s.find("needle"); assertEquals(1, s.step(newer = false)?.at); s.pick(3, 0); assertEquals("aaaaaaaaaaaaaaaaNEEDLEbbbb", s.text(Session.Part.PICKED)); assertEquals("aaaaaaaaaaaaaaaaNEEDLEbbbb\nend", s.text(Session.Part.SEEN))
    }
    @Test fun copiesTheLastCommandAndKnowsAProgramThatFillsTheScreen() = shell("m() { printf \"\\033]133;\$1\\007\"; }; m A; printf '> '; m B; printf 'ls -a\\n'; m C; printf 'one\\ntwo\\n'; m 'D;0'; m A; printf '> '; read x; printf '\\033[?1049h\\033[Hfull\\n'; sleep 30", cols = 30, rows = 8).use { s ->
        until("the command") { s.results().any { it.second.isNotEmpty() } && s.lines().count { it.startsWith(">") } == 2 }
        assertEquals("> ls -a\none\ntwo", s.last()!!.second); assertFalse(s.filled)
        s.type("\n"); until("the other screen") { s.filled }; assertNull(s.last()); until("its text") { s.text(Session.Part.SEEN) == "full" }
        try { s.text(Session.Part.ALL); fail("the text before was not out of reach") } catch (_: IllegalStateException) {}
    }
    @Test fun theEndOfALongTextIsMadeOfWholeLines() {
        assertEquals("abc", Session.end("abc", 3)); assertEquals("cc\ndd", Session.end("aa\nbb\ncc\ndd", 5)); assertEquals("cc\ndd", Session.end("aa\nbb\ncc\ndd", 6)); assertEquals("dd", Session.end("aa\nbb\ncc\ndd", 4))
        assertEquals("only whole letters", "\u6f22", Session.end("\u6f22\u6f22", 5))
    }
    @Test fun targetsTheCurrentAndroid() {
        val c = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(37, c.applicationInfo.targetSdkVersion)
        report("android=${android.os.Build.VERSION.RELEASE} api=${android.os.Build.VERSION.SDK_INT} model=${android.os.Build.MODEL} target=${c.applicationInfo.targetSdkVersion}")
    }
}
