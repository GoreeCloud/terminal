// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Program
import com.goreecloud.terminal.engine.Session
import org.junit.Assert.fail

fun report(line: String) { android.util.Log.i("GCPROOF", line) }
fun until(what: String, seconds: Int = 20, check: () -> Boolean) {
    val end = System.nanoTime() + seconds * 1_000_000_000L
    while (!check()) { if (System.nanoTime() > end) fail("waited $seconds s for: $what"); Thread.sleep(20) }
}
/** The same, for a [what] that says how things are in the end. */
fun until(what: () -> String, seconds: Int = 20, check: () -> Boolean) = try { until("", seconds, check) } catch (e: AssertionError) { throw AssertionError("${e.message}${what()}") }
fun Session.lines(f: Frame = Frame()): List<String> { draw(f); return (0 until f.rows).map(f::text) }
val ENV = mapOf("TERM" to "xterm-256color", "PATH" to "/system/bin", "HOME" to "/", "PS1" to "$ ")
fun shell(vararg script: String, cols: Int = 60, rows: Int = 20) = Session(Program.start(if (script.isEmpty()) listOf("/system/bin/sh") else listOf("/system/bin/sh", "-c", script[0]), ENV, cols, rows), cols, rows)
