// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.engine

import android.os.SystemClock
import com.goreecloud.terminal.core.Blocks
import java.io.Closeable
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/** One program and its terminal. It goes on without a screen, so turning the phone or closing the view loses nothing. */
class Session(first: Program, cols: Int, rows: Int, scrollbackBytes: Long = 10_000_000, fg: Int = 0xF1F2F5, bg: Int = 0x121316, tap: ((ByteArray, Int) -> Unit)? = null, onEnd: (Int) -> Unit = {}) : Closeable {
    @Volatile private var program = first
    /** How large the terminal is, for a program that takes over. */
    @Volatile var size = intArrayOf(cols, rows, 0, 0); private set
    // First come, first served. Otherwise heavy output could keep the screen waiting.
    private val lock = ReentrantLock(true)
    private var h = Native.open(cols, rows, scrollbackBytes, fg, bg)
    private val blocks = Blocks.new(1000)
    private val step = LongArray(3)
    private var typedAt = 0L
    private var shown: Frame? = null
    /** Called from another thread when there is something new to draw. */
    @Volatile var onChange: () -> Unit = {}
    /** Called once for each program, with its exit code or minus the signal that ended it. */
    @Volatile var onEnd: (Int) -> Unit = onEnd
    @Volatile var exit: Int? = null; private set
    /** How many bytes the program has printed. */
    @Volatile var received = 0L; private set
    /** Sees everything that the program prints, before the terminal does. */
    @Volatile internal var tap: ((ByteArray, Int) -> Unit)? = tap

    private var reader = listen(first)
    private fun listen(program: Program) = thread(name = "session", isDaemon = true) {
        val part = ByteArray(64 * 1024)
        while (true) {
            val n = program.read(part)
            if (n < 0) break
            tap?.invoke(part, n)
            val answer = lock.withLock {
                if (h == 0L) return@withLock null
                Native.feed(h, part, n)
                steps()
                Native.reply(h)
            }
            received += n
            if (answer != null) program.write(answer)
            onChange()
        }
        val code = program.await()
        exit = code
        onChange(); onEnd(code)
    }

    // What the shell says about its commands. Codi decides what a block is.
    private fun steps() {
        while (true) {
            val command = Native.event(h, step) ?: return
            val now = SystemClock.elapsedRealtime()
            when (step[0].toInt()) {
                2 -> typedAt = step[2]
                3 -> blocks.begin(String(command), typedAt, now)
                4 -> if (step[1] != Long.MIN_VALUE) blocks.finish(step[1], step[2], now)
            }
        }
    }

    /**
     * The program has ended and [next] takes over, such as a new connection to the same server. The text so far stays.
     * What the old one had switched on and can no longer switch off is put back: another screen, the mouse, a hidden cursor.
     */
    fun again(next: Program, tap: ((ByteArray, Int) -> Unit)? = null) {
        check(exit != null) { "the program before is still running" }
        reader.join(); program.close()
        lock.withLock { if (h != 0L) { val b = RESET.toByteArray(); Native.feed(h, b, b.size); Native.reply(h) } }
        exit = null; this.tap = tap; program = next; size.let { next.size(it[0], it[1], it[2], it[3]) }
        reader = listen(next); onChange()
    }

    fun type(text: String) = program.write(text.toByteArray())
    /** A key that is not text. See [Keys]. */
    fun key(key: Int, mods: Int = 0, letter: Int = 0): Boolean = lock.withLock { if (h == 0L) null else Native.key(h, key, mods, letter) }?.let(program::write) ?: false

    fun resize(cols: Int, rows: Int, width: Int, height: Int) {
        lock.withLock { if (h != 0L) Native.resize(h, cols, rows, width / cols, height / rows) }
        size = intArrayOf(cols, rows, width, height); program.size(cols, rows, width, height)
    }
    fun scroll(lines: Int) { lock.withLock { if (h != 0L) Native.scroll(h, lines) }; onChange() }

    /**
     * Plain-text snapshot of the retained primary screen and scrollback.
     * Null means the entire snapshot exceeds the byte budget; no partial text is returned.
     * The alternate screen and closed sessions are refused. This does not touch the clipboard.
     */
    internal fun snapshot(limit: Int = 262_144): String? = lock.withLock {
        require(limit in 1..262_144)
        check(h != 0L) { "the session is closed" }
        Native.snapshot(h, limit)?.toString(Charsets.UTF_8)
    }

    /** Brings [frame] up to date. False if nothing changed. */
    fun draw(frame: Frame, marks: MutableList<Mark>? = null): Boolean = lock.withLock {
        if (h == 0L) return false
        // A view that is new here, or that showed another session, has none of the lines yet.
        val r = frame.take(h, all = frame !== shown); shown = frame
        if (marks != null) {
            marks.clear()
            for (i in blocks.size() - 1 downTo 0) {
                val row = blocks.firstRow(i)
                if (row >= frame.top + frame.rows) continue
                val result = blocks.result(i)
                if (result.isNotEmpty()) marks.add(Mark((row - frame.top).toInt(), (blocks.endRow(i) - frame.top).toInt(), result, blocks.failed(i)))
                if (row < frame.top) break
            }
        }
        r
    }
    /** For tests: the commands so far with their results. */
    internal fun results(): List<Pair<String, String>> = lock.withLock { (0 until blocks.size()).map { blocks.command(it) to blocks.result(it) } }

    /** Ends the program, but keeps the text. */
    fun hangup() = program.hangup()
    override fun close() {
        program.close()
        reader.join(2000)
        if (reader.isAlive) program.hangup(force = true)
        lock.withLock { if (h != 0L) { Native.close(h); h = 0 }; blocks.close() }
    }

    private companion object {
        // Leaving the other screen also puts the cursor where it was last remembered, so it is remembered first.
        const val RESET = "\u0018\u001b7\u001b[?1049l\u001b7\u001b[r\u001b8\u001b[?1l\u001b>\u001b[?1000l\u001b[?1002l\u001b[?1003l\u001b[?1006l\u001b[?1004l\u001b[?2004l\u001b[<9u\u001b[?7h\u001b[?25h\u001b[0m\r\n"
    }

    /** A finished command on the screen: the lines it covers and what stands beside it. */
    class Mark(val row: Int, val end: Int, val result: String, val failed: Boolean)
}

/** Keys that are not text, by the numbers of libghostty-vt. */
object Keys {
    const val BACKSPACE = 53; const val ENTER = 58; const val TAB = 64; const val DELETE = 68; const val END = 69; const val HOME = 71; const val INSERT = 72
    const val PAGE_DOWN = 73; const val PAGE_UP = 74; const val DOWN = 75; const val LEFT = 76; const val RIGHT = 77; const val UP = 78; const val ESCAPE = 120; const val F1 = 121
    const val SHIFT = 1; const val CTRL = 2; const val ALT = 4
    /** The key of a letter from a to z. */
    fun letter(c: Char) = 20 + (c.lowercaseChar() - 'a')
}
