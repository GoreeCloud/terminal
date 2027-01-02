// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.InputType
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import com.goreecloud.terminal.R
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.engine.Session
import kotlin.math.max

/** Draws a session and types into it. All drawing comes from [Frame], so the program never waits for the screen. */
class TerminalView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val regular = resources.getFont(R.font.jetbrains_mono_regular)
    private val bold = resources.getFont(R.font.jetbrains_mono_semibold)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = regular; textSize = resources.displayMetrics.scaledDensity() * 13; fontFeatureSettings = "'liga' 0, 'calt' 0" }
    private val note = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = Typeface.DEFAULT; textSize = resources.displayMetrics.scaledDensity() * 12; textAlign = Paint.Align.RIGHT }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cellW = text.measureText("M")
    private val cellH = (text.fontSpacing * 1.2f).toInt().toFloat()
    private val base = (cellH - text.fontMetrics.descent - text.fontMetrics.ascent) / 2
    private val side = 16 * density
    private val frame = Frame()
    private val marks = ArrayList<Session.Mark>()
    private val run = StringBuilder()
    private val looks = Session.Looks()
    /** How each letter of the line that is drawn stands out: not at all, picked, found, or the place that was gone to. */
    private var tints = ByteArray(0); private var tinted = false
    /** True while the ctrl key of the key row is held for the next letter. */
    var ctrl = false; set(v) { if (field != v) { field = v; onCtrl(v) } }
    var onCtrl: (Boolean) -> Unit = {}
    /** True while a person picks text. Two handles move its ends, and a tap ends it. */
    var picking = false; private set
    /** Called with how many lines are picked, and with 0 when it is over. */
    var onPick: (Int) -> Unit = {}
    /** The keys of a real keyboard for copying and finding. */
    var onCopy: () -> Unit = {}; var onFind: () -> Unit = {}
    /** Called after the session has got another size. */
    var onFit: () -> Unit = {}
    private var held = 0; private var late = false; private var lift = 0f; private var lines = 0
    /** For tests: called after each frame that was drawn, with the time when drawing began. */
    internal var onDrawn: ((Long) -> Unit)? = null

    var session: Session? = null
        set(s) {
            field?.onChange = {}; if (picking) stopPicking()
            field = s
            s?.onChange = ::postInvalidateOnAnimation
            if (width > 0) fit()
            invalidate()
        }

    init { isFocusable = true; isFocusableInTouchMode = true; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = fit()
    private fun fit() {
        val cols = max(2, ((width - 2 * side) / cellW).toInt()); val rows = max(1, (height / cellH).toInt())
        session?.resize(cols, rows, (cols * cellW).toInt(), (rows * cellH).toInt()); onFit()
    }

    override fun onDraw(c: Canvas) {
        val began = System.nanoTime()
        val s = session ?: return
        s.draw(frame, marks, looks)
        if (picking) told()
        // Inside its own edges. drawColor would also paint over the bar above it.
        fill.color = OPAQUE or frame.bg; c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        fill.color = FAILED_BACK
        for (m in marks) if (m.failed) c.drawRoundRect(side / 2, m.row * cellH - 4 * density, width - side / 2, max(m.end, m.row + 1) * cellH + 4 * density, 18 * density, 18 * density, fill)
        for (y in 0 until frame.rows) line(c, y)
        for (m in marks) if (m.row in 0 until frame.rows) {
            note.color = if (m.failed) FAILED else DONE
            val from = ((width - 2 * side - note.measureText(m.result)) / cellW).toInt() - 1
            // Never over what the program printed.
            if ((max(0, from) until frame.cols).all { frame.code(it, m.row) == 0 || frame.code(it, m.row) == 32 }) c.drawText(m.result, width - side, m.row * cellH + base, note)
        }
        if (frame.cursorX >= 0 && !picking) cursor(c)
        if (picking && looks.any) { handle(c, 0); handle(c, 2) }
        onDrawn?.invoke(began)
    }
    private fun line(c: Canvas, y: Int) {
        val top = y * cellH
        var x = 0
        while (x < frame.cols) { // backgrounds first, so that wide letters aren't cut
            val b = frame.back(x, y); val has = frame.flags(x, y) and Frame.BACK != 0; val from = x
            while (x < frame.cols && frame.back(x, y) == b && (frame.flags(x, y) and Frame.BACK != 0) == has) x++
            if (has) { fill.color = OPAQUE or b; c.drawRect(side + from * cellW, top, side + x * cellW, top + cellH, fill) }
        }
        tint(c, y, top)
        x = 0
        while (x < frame.cols) {
            val code = frame.code(x, y)
            if (code == 0 || code == 32 && frame.flags(x, y) and (Frame.UNDERLINE or Frame.STRIKE) == 0) { x++; continue }
            val color = ink(x, y); val look = frame.flags(x, y) and LOOK; val from = x
            text.color = OPAQUE or color; text.typeface = if (look and Frame.BOLD != 0) bold else regular
            text.textSkewX = if (look and Frame.ITALIC != 0) -0.2f else 0f
            text.isUnderlineText = look and Frame.UNDERLINE != 0; text.isStrikeThruText = look and Frame.STRIKE != 0
            run.setLength(0)
            if (code in 32..0x24F) {
                while (x < frame.cols && frame.code(x, y) in 32..0x24F && ink(x, y) == color && frame.flags(x, y) and LOOK == look) run.append(frame.code(x++, y).toChar())
            } else { // one by one, so that a letter from another font can't push the rest aside
                if (code < 0) run.append(frame.cluster(x, y)) else run.appendCodePoint(code)
                x++
            }
            c.drawText(run, 0, run.length, side + from * cellW, top + base, text)
        }
    }
    private fun ink(x: Int, y: Int) = if (!tinted) frame.color(x, y) else when (tints[x].toInt()) { PICKED -> ON_PICKED; FOUND -> ON_FOUND; HERE -> ON_CURSOR; else -> frame.color(x, y) }
    // What is picked and what was found lie behind the letters, over the grounds that the program gave them.
    private fun tint(c: Canvas, y: Int, top: Float) {
        tinted = false
        if (!looks.any && looks.hits == 0) return
        if (tints.size != frame.cols) tints = ByteArray(frame.cols)
        tints.fill(0)
        val row = frame.top + y
        fun part(n: IntArray, at: Int, how: Int) {
            if (row < n[at + 1] || row > n[at + 3]) return
            val from = if (row == n[at + 1]) n[at] else 0; var to = (if (row == n[at + 3]) n[at + 2] else frame.cols - 1).coerceAtMost(frame.cols - 1)
            // Where a line goes on, it ends with its last letter. An empty one still shows that it belongs to it.
            if (row != n[at + 3]) while (to > from && frame.code(to, y).let { it == 0 || it == 32 }) to--
            for (x in from..to) tints[x] = how.toByte()
            if (from <= to) { tinted = true; fill.color = when (how) { PICKED -> PICKED_BACK; HERE -> CURSOR; else -> FOUND_BACK }; c.drawRect(side + from * cellW, top, side + (to + 1) * cellW, top + cellH, fill) }
        }
        for (i in 0 until looks.hits) part(looks.found, i * 5, if (looks.found[i * 5 + 4] == 1) HERE else FOUND)
        if (looks.any) part(looks.picked, 0, PICKED)
    }

    // Picking. The handle of the earlier end hangs to the left, the one of the later end to the right, both below their line, or above it where the screen ends.
    private fun gripX(at: Int) = side + (looks.picked[at] + if (at == 2) 1 else 0) * cellW + (if (at == 2) 1 else -1) * GRIP * density
    private fun above(at: Int) = (looks.picked[at + 1] - frame.top + 1) * cellH + 2 * GRIP * density > height
    private fun gripY(at: Int) = if (above(at)) (looks.picked[at + 1] - frame.top) * cellH - GRIP * density else (looks.picked[at + 1] - frame.top + 1) * cellH + GRIP * density
    private fun handle(c: Canvas, at: Int) {
        val x = gripX(at); val y = gripY(at); val r = GRIP * density
        if (y < 0 || y - 2 * r > height) return
        fill.color = CURSOR; c.drawCircle(x, y, r, fill)
        val top = if (above(at)) y else y - r
        if (at == 2) c.drawRect(x - r, top, x, top + r, fill) else c.drawRect(x, top, x + r, top + r, fill)
    }
    /** For tests: the middle of a handle, and how high a line is. */
    internal class Place(val x: Float, val y: Float, val high: Float)
    internal fun place(x: Int, y: Int) = Place(side + (x + 1) * cellW + GRIP * density, (y - frame.top + 1) * cellH + GRIP * density, cellH)
    /** Begins at the word under a place. False if nothing is there. */
    private fun pickAt(x: Float, y: Float) = pickCell(column(x), row(y))
    internal fun pickCell(x: Int, y: Int): Boolean {
        if (session?.pick(x, y) != true) return false
        picking = true; lines = 0; invalidate(); return true
    }
    /** Begins with the last word on the screen, for someone who came from the menu. */
    fun pickLast(): Boolean {
        val y = (frame.rows - 1 downTo 0).firstOrNull { frame.text(it).isNotBlank() } ?: return false
        val x = (frame.cols - 1 downTo 0).first { frame.code(it, y) != 0 && frame.code(it, y) != 32 || frame.code(it, y) < 0 }
        return pickCell(x, y)
    }
    fun pickAll() { if (session?.pickAll() == true) { picking = true; lines = 0; invalidate() } }
    fun stopPicking() { picking = false; held = 0; lines = 0; session?.unpick(); onPick(0) }
    private fun told() {
        // What was picked is gone, because its lines are too old or another program took the screen.
        if (!looks.any) { post { if (picking) stopPicking() }; return }
        val n = looks.picked[3] - looks.picked[1] + 1
        if (n != lines) { lines = n; post { if (picking) onPick(n) } }
    }
    private fun column(x: Float) = ((x - side) / cellW).toInt().coerceIn(0, max(0, frame.cols - 1))
    private fun row(y: Float) = (y / cellH).toInt().coerceIn(0, max(0, frame.rows - 1))
    private fun drag(x: Float, y: Float) {
        val s = session ?: return
        if (y < cellH / 2) s.scroll(-1) else if (y > height - cellH / 2) s.scroll(1)
        s.pickMove(held == LATER, column(x), row(y))
    }
    /** Which end a finger has taken hold of. The engine keeps the ends as they were made, and the person may have moved them past each other. */
    private fun grip(x: Float, y: Float): Int {
        if (!picking || !looks.any) return 0
        fun far(at: Int) = kotlin.math.hypot(x - gripX(at), y - gripY(at))
        val at = if (far(0) < far(2)) 0 else 2
        lift = if (above(at)) cellH else -cellH
        return if (far(at) > 26 * density) 0 else if ((at == 2) != (looks.picked[4] == 1)) LATER else EARLIER
    }

    private fun cursor(c: Canvas) {
        val x = side + frame.cursorX * cellW; val y = frame.cursorY * cellH; val pad = cellH * .08f
        fill.color = CURSOR
        when (frame.cursorShape) {
            0 -> c.drawRect(x, y + pad, x + 2 * density, y + cellH - pad, fill)
            2 -> c.drawRect(x, y + cellH - pad - 2 * density, x + cellW, y + cellH - pad, fill)
            else -> {
                c.drawRoundRect(x, y + pad, x + cellW, y + cellH - pad, 2 * density, 2 * density, fill)
                val code = frame.code(frame.cursorX, frame.cursorY)
                if (code > 32) { text.color = ON_CURSOR; text.typeface = regular; text.textSkewX = 0f; text.isUnderlineText = false; text.isStrikeThruText = false; c.drawText(String(Character.toChars(code)), x, y + base, text) }
            }
        }
    }

    /** Presses a key of the key row or of a real keyboard. */
    fun press(key: Int, mods: Int = 0) { session?.scroll(0); session?.key(key, mods or if (ctrl) Keys.CTRL else 0); ctrl = false }
    fun type(t: CharSequence) {
        val s = session ?: return
        s.scroll(0)
        for (part in t.split('\n').withIndex()) {
            if (part.index > 0) s.key(Keys.ENTER)
            val v = part.value
            if (ctrl && v.length == 1 && v[0].lowercaseChar() in 'a'..'z') { s.key(Keys.letter(v[0]), Keys.CTRL, v[0].lowercaseChar().code); ctrl = false }
            else if (v.isNotEmpty()) s.type(v)
        }
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if (e.isCtrlPressed && e.isShiftPressed && (code == KeyEvent.KEYCODE_C || code == KeyEvent.KEYCODE_F)) { if (code == KeyEvent.KEYCODE_C) onCopy() else onFind(); return true }
        val key = KEYS[code]
        val mods = (if (e.isShiftPressed) Keys.SHIFT else 0) or (if (e.isCtrlPressed) Keys.CTRL else 0) or (if (e.isAltPressed) Keys.ALT else 0)
        if (key != null) { press(key, mods); return true }
        val c = e.getUnicodeChar(e.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_ALT_MASK).inv())
        if (c == 0 || c and android.view.KeyCharacterMap.COMBINING_ACCENT != 0) return super.onKeyDown(code, e)
        if (mods and (Keys.CTRL or Keys.ALT) != 0 && c < 128) { val l = c.toChar(); session?.key(if (l.isLetter()) Keys.letter(l) else 0, mods, l.lowercaseChar().code) }
        else type(String(Character.toChars(c)))
        return true
    }
    override fun onCheckIsTextEditor() = true
    override fun onCreateInputConnection(o: EditorInfo): InputConnection {
        // No learning, no corrections: commands and passwords are nobody's business.
        o.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        o.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(t: CharSequence, at: Int): Boolean { type(t); return true }
            override fun setComposingText(t: CharSequence, at: Int): Boolean = true
            override fun deleteSurroundingText(before: Int, after: Int): Boolean { repeat(before) { press(Keys.BACKSPACE) }; repeat(after) { press(Keys.DELETE) }; return true }
        }
    }
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        private var rest = 0f
        override fun onDown(e: MotionEvent): Boolean { rest = 0f; return true }
        override fun onSingleTapUp(e: MotionEvent): Boolean { if (picking) stopPicking() else performClick(); return true }
        override fun onLongPress(e: MotionEvent) { if (pickAt(e.x, e.y)) { held = LATER; late = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) } }
        override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean {
            rest += dy; val n = (rest / cellH).toInt()
            if (n != 0) { rest -= n * cellH; session?.scroll(n) }
            return true
        }
    })
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { held = grip(e.x, e.y); late = false }
        if (held == 0) return gestures.onTouchEvent(e)
        when (e.actionMasked) {
            // A handle hangs below or above its line, so the finger that holds it is not where it means.
            MotionEvent.ACTION_MOVE -> drag(e.x, if (late) e.y else e.y + lift)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { held = 0; if (late) gestures.onTouchEvent(e) }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); requestFocus(); keyboard(); return true }
    fun keyboard() { context.getSystemService(InputMethodManager::class.java).showSoftInput(this, 0) }
    fun noKeyboard() { context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0) }
    // Android would leave the keyboard over whatever comes next.
    override fun onDetachedFromWindow() { noKeyboard(); super.onDetachedFromWindow() }

    override fun onInitializeAccessibilityNodeInfo(i: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(i)
        i.className = "android.widget.EditText"; i.isEditable = true; i.isMultiLine = true
        i.text = lines().joinToString("\n")
    }
    /** What is on the screen as text. */
    fun lines(): List<String> = (0 until frame.rows).map(frame::text).dropLastWhile(String::isEmpty)

    companion object {
        private const val OPAQUE = 0xFF000000.toInt()
        private const val LOOK = Frame.BOLD or Frame.ITALIC or Frame.UNDERLINE or Frame.STRIKE
        private const val CURSOR = 0xFFFFB454.toInt(); private const val ON_CURSOR = 0xFF2B1600.toInt()
        private const val PICKED = 1; private const val FOUND = 2; private const val HERE = 3; private const val EARLIER = 1; private const val LATER = 2; private const val GRIP = 9f
        private const val PICKED_BACK = 0xFF6B4A14.toInt(); private const val ON_PICKED = 0xFFF3DF; private const val FOUND_BACK = 0xFF54421F.toInt(); private const val ON_FOUND = 0xFFE2B5
        private const val DONE = 0xFFA9DDB9.toInt(); private const val FAILED = 0xFFFFB4AB.toInt(); private const val FAILED_BACK = 0xFF33161C.toInt()
        private val KEYS = mapOf(
            KeyEvent.KEYCODE_ENTER to Keys.ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER to Keys.ENTER, KeyEvent.KEYCODE_DEL to Keys.BACKSPACE, KeyEvent.KEYCODE_FORWARD_DEL to Keys.DELETE,
            KeyEvent.KEYCODE_TAB to Keys.TAB, KeyEvent.KEYCODE_ESCAPE to Keys.ESCAPE, KeyEvent.KEYCODE_DPAD_UP to Keys.UP, KeyEvent.KEYCODE_DPAD_DOWN to Keys.DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT to Keys.LEFT, KeyEvent.KEYCODE_DPAD_RIGHT to Keys.RIGHT, KeyEvent.KEYCODE_MOVE_HOME to Keys.HOME, KeyEvent.KEYCODE_MOVE_END to Keys.END,
            KeyEvent.KEYCODE_PAGE_UP to Keys.PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN to Keys.PAGE_DOWN, KeyEvent.KEYCODE_INSERT to Keys.INSERT,
        ) + (0..11).associate { KeyEvent.KEYCODE_F1 + it to Keys.F1 + it }
        @Suppress("DEPRECATION") private fun android.util.DisplayMetrics.scaledDensity() = scaledDensity
    }
}
