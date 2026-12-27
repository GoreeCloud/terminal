// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A copy of what is on the screen. engine.c describes the numbers. The screen draws from it without holding the session up. */
class Frame {
    var cols = 0; private set
    var rows = 0; private set
    var cursorX = -1; private set
    var cursorY = 0; private set
    var cursorShape = 1; private set
    var fg = 0; private set
    var bg = 0; private set
    /** The number of the first line on the screen, counted from the start of the session. */
    var top = 0; private set
    private var cells = IntArray(0)          // three numbers for each cell
    private var clusters = HashMap<Int, String>()
    var changed = BooleanArray(0); private set
    private var raw: ByteBuffer = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
    private var line = IntArray(0)

    fun code(x: Int, y: Int) = cells[(y * cols + x) * 3]
    fun color(x: Int, y: Int) = cells[(y * cols + x) * 3 + 1]
    fun back(x: Int, y: Int) = cells[(y * cols + x) * 3 + 2] and 0xFFFFFF
    fun flags(x: Int, y: Int) = cells[(y * cols + x) * 3 + 2] ushr 24
    /** A character that is made of several, such as a flag or a letter with accents. */
    fun cluster(x: Int, y: Int): String = clusters[y * cols + x] ?: ""

    /** Line [y] as text, for screen readers, copying and tests. */
    fun text(y: Int): String = buildString {
        for (x in 0 until cols) {
            val c = code(x, y)
            when {
                flags(x, y) and SKIP != 0 -> {}
                c == 0 -> append(' ')
                c < 0 -> append(cluster(x, y))
                else -> appendCodePoint(c)
            }
        }
    }.trimEnd()

    /** Takes over the changes of a terminal, or with [all] every line. False if nothing changed. The caller holds the lock of the session. */
    internal fun take(h: Long, all: Boolean): Boolean {
        while (true) {
            val r = Native.frame(h, raw, all)
            if (r == -1) error("the terminal could not be read")
            if (r != -2) { if (r == 0) { header(); return false }; break }
            raw = ByteBuffer.allocateDirect(maxOf(raw.capacity() * 2, 1 shl 16)).order(ByteOrder.nativeOrder())
        }
        val n = raw.asIntBuffer()
        val c = n[1]; val l = n[2]
        val fresh = c != cols || l != rows
        header()
        if (fresh) { cols = c; rows = l; cells = IntArray(c * l * 3); changed = BooleanArray(l); clusters.clear() }
        if (line.size != c * 3) line = IntArray(c * 3)
        val after = 10 + (1 + 3 * c) * l
        for (y in 0 until l) {
            val at = 10 + (1 + 3 * c) * y
            changed[y] = n[at] != 0
            if (!changed[y]) continue
            n.position(at + 1); n.get(cells, y * c * 3, c * 3)
            if (clusters.isNotEmpty()) for (x in 0 until c) clusters.remove(y * c + x)
            for (x in 0 until c) {
                val v = cells[(y * c + x) * 3]
                if (v < 0) { val p = after + (v and 0x7FFFFFFF); clusters[y * c + x] = buildString { for (i in 1..n[p]) appendCodePoint(n[p + i].takeIf(Character::isValidCodePoint) ?: 0xFFFD) } }
            }
        }
        return true
    }
    private fun header() { val n = raw.asIntBuffer(); cursorX = n[3]; cursorY = n[4]; cursorShape = n[5]; fg = n[6]; bg = n[7]; top = n[8] }

    companion object { const val BOLD = 1; const val ITALIC = 2; const val UNDERLINE = 4; const val STRIKE = 8; const val WIDE = 16; const val SKIP = 32; const val BACK = 64 }
}
