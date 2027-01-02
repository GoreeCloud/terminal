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
        lock.withLock {
            if (h == 0L) return@withLock
            // While libghostty-vt looks for words, it holds on to the empty lines below the text. A lower screen would then push the text out of sight, so it lets go first. See refind.
            if (looking != null && !lost && (cols != size[0] || rows != size[1])) { Native.find(h, null); lost = true }
            Native.resize(h, cols, rows, width / cols, height / rows)
        }
        size = intArrayOf(cols, rows, width, height); program.size(cols, rows, width, height)
    }
    fun scroll(lines: Int) { lock.withLock { if (h != 0L) Native.scroll(h, lines) }; onChange() }

    /**
     * Plain-text snapshot of the retained primary screen and scrollback.
     * Null means the entire snapshot exceeds the byte budget; no partial text is returned.
     * The alternate screen and closed sessions are refused. This does not touch the clipboard.
     */
    internal fun snapshot(limit: Int = 262_144): String? = lock.withLock {
        require(limit in 1..CLIP)
        text(Part.ALL, limit)
    }

    /** What can be taken out of a session: everything that it still has, what is on the screen, or what a person has picked. */
    enum class Part { ALL, SEEN, PICKED }
    /** True while a program fills the whole screen, such as an editor or tmux. What was there before is out of reach then. */
    val filled: Boolean get() = lock.withLock { h != 0L && Native.other(h) }
    /** [part] as plain text, with lines as the program wrote them. Null if it is more than [limit] bytes, or if nothing is picked. Never only a piece. */
    fun text(part: Part, limit: Int = MOST): String? = lock.withLock {
        check(h != 0L) { "the session is closed" }
        Native.text(h, part.ordinal, 0, 0, limit, LongArray(1))?.toString(Charsets.UTF_8)
    }
    /** The newest command that has ended, with what it printed. Null if the shell does not say where its commands begin. */
    fun last(): Pair<String, String>? = lock.withLock {
        if (h == 0L || Native.other(h)) return null
        val i = (blocks.size() - 1 downTo 0).firstOrNull { blocks.result(it).isNotEmpty() } ?: return null
        val from = blocks.firstRow(i); val to = maxOf(from, blocks.endRow(i) - 1)
        Native.text(h, 3, from.toInt(), to.toInt(), MOST, LongArray(1))?.toString(Charsets.UTF_8)?.let { blocks.command(i) to it }
    }

    /** Picks the word at a column and a line of the screen. False if there is none. */
    fun pick(x: Int, y: Int): Boolean = lock.withLock { h != 0L && Native.pick(h, x, y) }.also { onChange() }
    fun pickAll(): Boolean = lock.withLock { h != 0L && Native.pickAll(h) }.also { onChange() }
    /** Moves the [later] or the earlier end of what is picked to a place on the screen. They may pass each other. */
    fun pickMove(later: Boolean, x: Int, y: Int) { lock.withLock { if (h != 0L) Native.pickMove(h, later, x, y) }; onChange() }
    fun unpick() { lock.withLock { if (h != 0L) Native.unpick(h) }; onChange() }

    /** A place where the words were found: the [at]th of [of], counted from the first. [row] counts from 1, out of [rows]. [command] printed it, if that is known. */
    class Hit(val at: Int, val of: Int, val row: Int, val rows: Int, val command: String?)
    /** Looks for [words] in everything that the session still has. Small and large letters are the same. Null ends it. */
    fun find(words: String?) { lock.withLock { looking = words?.takeIf { it.isNotEmpty() }?.toByteArray(); found = 0; lost = false; if (h != 0L) Native.find(h, looking) }; onChange() }
    // What is looked for, which place was gone to last, and whether the engine had to let go of it.
    private var looking: ByteArray? = null; private var found = 0L; private var lost = false
    /** Goes to an older place, or to a [newer] one, and shows it. The first step leads to the newest. Null if there is none. It reads everything, so it is not for the main thread. */
    fun step(newer: Boolean): Hit? = lock.withLock {
        resume(); go(newer)
    }.also { onChange() }
    /** Goes back to the place that was shown before the screen changed its size. Null if nothing has to be done. Not for the main thread either. */
    fun refind(): Hit? = lock.withLock { resume() }?.also { onChange() }
    private fun resume(): Hit? {
        if (!lost || h == 0L) return null
        lost = false; Native.find(h, looking)
        val before = found; if (before == 0L) return null
        var hit = go(newer = false); while (hit != null && hit.at > before) hit = go(newer = false)
        return hit
    }
    private fun go(newer: Boolean): Hit? {
        val n = LongArray(4)
        if (h == 0L || !Native.step(h, newer, n)) return null
        found = n[0]
        return Hit(n[0].toInt(), n[1].toInt(), n[2].toInt() + 1, n[3].toInt(), if (Native.other(h)) null else (blocks.size() - 1 downTo 0).firstOrNull { blocks.firstRow(it) <= n[2] }?.let { blocks.command(it) }?.takeIf { it.isNotBlank() })
    }

    /** Brings [frame] up to date. False if nothing changed. */
    fun draw(frame: Frame, marks: MutableList<Mark>? = null, looks: Looks? = null): Boolean = lock.withLock {
        if (h == 0L) return false
        if (looks != null) { looks.any = Native.picked(h, looks.picked); looks.hits = Native.found(h, looks.found) }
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

    companion object {
        /** As much as the clipboard of Android takes without trouble. */
        const val CLIP = 262_144
        // More than a session can keep, see scrollbackBytes.
        private const val MOST = 64 * 1024 * 1024
        /** The last whole lines of [text] that fit into [limit] bytes. */
        fun end(text: String, limit: Int = CLIP): String {
            val b = text.toByteArray(); if (b.size <= limit) return text
            var from = b.size - limit
            // Right after the end of a line, or if there is only one long line, at the next whole letter.
            val line = (from - 1 until b.size - 1).firstOrNull { b[it] == '\n'.code.toByte() }
            if (line != null) from = line + 1 else while (from < b.size && b[from].toInt() and 0xC0 == 0x80) from++
            return String(b, from, b.size - from)
        }
        // Leaving the other screen also puts the cursor where it was last remembered, so it is remembered first.
        private const val RESET = "\u0018\u001b7\u001b[?1049l\u001b7\u001b[r\u001b8\u001b[?1l\u001b>\u001b[?1000l\u001b[?1002l\u001b[?1003l\u001b[?1006l\u001b[?1004l\u001b[?2004l\u001b[<9u\u001b[?7h\u001b[?25h\u001b[0m\r\n"
    }

    /** What is picked and what was found, in columns and rows that count from the first line that is kept. engine.c describes the numbers. */
    class Looks { internal val picked = IntArray(5); internal val found = IntArray(5 * 400); var any = false; internal set; var hits = 0; internal set }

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
