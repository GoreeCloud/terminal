// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.goreecloud.terminal.files.Check
import com.goreecloud.terminal.files.Mistake
import com.goreecloud.terminal.files.Mistake.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Mistakes in YAML and JSON: found, at the right line, and mended only when the result can be read. */
@RunWith(AndroidJUnit4::class)
class CheckTest {
    private val good = "# Family drive\nservices:\n  drive:\n    image: drive:0.4.2\n    ports:\n      - \"127.0.0.1:8080:80\"\n    environment:\n      LANGUAGE: en\n      MAX_UPLOAD: 4096\n    volumes:\n      - ./data:/data\n"
    private fun yaml(t: String): Mistake? = Check.look("a.yaml", t)
    private fun wrong(t: String, line: Int, kind: Kind): Mistake { val m = yaml(t); assertNotNull(t, m); assertEquals("${m!!.kind} ${m.detail}\n$t", kind, m.kind); assertEquals(t, line, m.line); m.fixed?.let { assertNull("the mended text", yaml(it)) }; return m }

    @Test fun whatIsFine() {
        for (t in listOf(good, "", "\n", "# only a remark\n", "a: 1", "- a\n- b\n", "a: 1\n---\nb: 2\n", "a: !secret x\nb: !vault |\n  12\n", "a: &x\n  b: 1\nc:\n  <<: *x\n  <<: *x\n", "a: |\n  text: with\n   any  : thing\n\tb\n".replace("\tb\n", ""), "url: http://a.example:80/x\n", "\"a b\": 'it''s'\n", "gr\u00fc\u00df: \u2713 \ud83d\ude80\n")) assertNull(t + yaml(t)?.kind, yaml(t))
        assertNull(Check.look("notes.txt", "a: b: c")); assertNull(Check.look("Dockerfile", "\t{")); assertEquals("YAML", Check.kind("Compose.YML"))
    }
    @Test fun oneSpaceTooFar() {
        val m = wrong(good.replace("      LANGUAGE", "       LANGUAGE"), 8, Kind.INDENT)
        assertEquals("1", m.detail); assertEquals(good, m.fixed)
        val n = wrong(good.replace("      MAX_UPLOAD", "       MAX_UPLOAD"), 9, Kind.INDENT); assertEquals(good, n.fixed)
        val o = wrong(good.replace("    volumes", "   volumes"), 10, Kind.INDENT); assertEquals("-1", o.detail); assertEquals(good, o.fixed)
        // b could belong to a or to x. Nobody but a person can know, so nothing is offered.
        val p = wrong("x:\n    a: 1\n  b: 2\n", 3, Kind.INDENT); assertEquals("", p.detail); assertNull(p.fixed)
    }
    @Test fun tabs() { val m = wrong(good.replace("      LANGUAGE", "\t\t\tLANGUAGE"), 8, Kind.TAB); assertEquals(good, m.fixed) }
    @Test fun otherMistakes() {
        assertEquals("a: 1\nport: 80\nb: 2\n", wrong("a: 1\nport:80\nb: 2\n", 2, Kind.COLON).fixed)
        wrong("a: \"open\nb: 2\n", 1, Kind.QUOTE); wrong("a: [1, 2\nb: 3\n", 1, Kind.BRACKET)
        assertEquals("a", wrong("a: 1\nb: 2\na: 3\n", 3, Kind.TWICE).detail)
        assertNotNull(yaml("a: @x\n")); assertNotNull(yaml("%\n")); assertNotNull(yaml("a: *nowhere\n"))
    }
    @Test fun hostileFiles() {
        // Thousands of levels, and ten lines that stand for billions of values.
        assertNotNull(yaml("[".repeat(100_000))); Check.look("a.json", "[".repeat(100_000)); yaml("- ".repeat(50_000)); yaml("a: &a [x,x,x,x,x,x,x,x,x]\n" + ('b'..'j').joinToString("") { "$it: &$it [" + List(9) { _ -> "*" + (it - 1) }.joinToString(",") + "]\n" })
        val big = (1..30_000).joinToString("\n") { "key$it:\n  value: $it" }; val t = System.nanoTime(); assertNull(yaml(big)); report("yaml of 60000 lines: ${(System.nanoTime() - t) / 1_000_000} ms")
        val u = System.nanoTime(); assertNotNull(yaml("$big\n   x: 1\n y: 2")); assertTrue("a mistake in a large file is found quickly", System.nanoTime() - u < 20_000_000_000L)
    }
    /** Checking a large file once took so much memory that Android ended the app. What stays in memory is measured while the file is read. */
    @Test fun aLargeFileNeedsLittleMemory() {
        val r = Runtime.getRuntime(); val big = (1..60_000).joinToString("\n") { "key$it:\n  value: $it" }; fun used(): Long { r.gc(); return (r.totalMemory() - r.freeMemory()) / 1_000_000 }
        val before = used(); var most = 0L; var done = false; var rounds = 0
        // On a busy machine, new garbage appears between cleaning up and looking. What really stays is there every time, so the lowest of three looks counts.
        val watch = Thread { while (!done) { most = maxOf(most, (1..3).minOf { used() } - before); rounds++; Thread.sleep(20) } }.apply { start() }
        assertNull(yaml(big)); done = true; watch.join(); report("memory for yaml of 120000 lines: $most MB, measured $rounds times"); assertTrue("$most MB", rounds > 3 && most < 60)
    }
    /** Names in other groups, lists of groups, groups as names, marks of another document. */
    @Test fun namesInTheirOwnGroup() {
        assertNull(yaml("- a: 1\n  b: 1\n- a: 2\n  b: 2\n")); assertNull(yaml("a: a\nb: a\nc: {a: 1, b: [a, a]}\n")); assertNull(yaml("? [a, b]\n: a\n? {a: 1}\n: b\na: c\n")); assertNull(yaml("a: 1\n---\na: 2\n"))
        assertEquals("b", wrong("x:\n  - a: 1\n    b: {c: 1}\n    b: 2\n", 4, Kind.TWICE).detail); assertEquals("a", wrong("? [a, a]\n: 1\na: 1\n\"a\": 2\n", 4, Kind.TWICE).detail)
        assertNotNull("a mark from another document", yaml("a: &m 1\n---\nb: *m\n")); assertNull("a mark inside itself", yaml("a: &m\n  - *m\n"))
    }
    @Test fun json() {
        fun j(t: String) = Check.look("a.json", t)
        assertNull(j("{\"a\": [1, 2.5e3, true, null, \"x\"], \"b\": {}}")); assertNull(j("")); assertNull(j("[]"))
        assertEquals(3, j("{\n \"a\": 1,\n}")?.line); assertEquals(2, j("{\n a: 1\n}")?.line); assertEquals(Kind.TWICE, j("{\"a\": 1, \"a\": 2}")?.kind)
        for (t in listOf("{", "[1", "{\"a\" 1}", "[1 2]", "'a'", "{\"a\": 1} x")) assertNotNull(t, j(t))
    }
}
