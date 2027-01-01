// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.UpdateAppearance
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import com.goreecloud.terminal.R

/** Writes text with numbers beside the lines. Android's own text field does the writing, so every keyboard and screen reader works. Only the lines that can be seen get colors. */
@SuppressLint("AppCompatCustomView") // There is no AppCompat in this app.
class CodeView(context: Context) : EditText(context) {
    // The text of a file is not for the password manager of the phone, see keptOut.
    override fun getAutofillType() = AUTOFILL_TYPE_NONE
    private val d = resources.displayMetrics.density
    private val numbers = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = resources.getFont(R.font.jetbrains_mono_regular); textAlign = Paint.Align.RIGHT }
    private val fill = Paint()
    private val seen = Rect()
    /** Called after each change by the person, with the whole text. Not for what [show] puts in. */
    var onText: (String) -> Unit = {}
    /** What can be undone and done again. */
    var onHistory: (Boolean, Boolean) -> Unit = { _, _ -> }
    /** The lines that differ from the file, counted from 0. */
    var changed: Set<Int> = emptySet(); set(v) { if (field != v) { field = v; invalidate() } }
    /** The line with a mistake, counted from 0, or -1. */
    var wrong = -1; set(v) { if (field != v) { field = v; invalidate() } }
    /** How many spaces one level has. */
    var step = 2
    var yaml = false

    private class Edit(val at: Int, val old: String, val new: String, val time: Long)
    private val done = ArrayDeque<Edit>(); private val undone = ArrayDeque<Edit>(); private var quiet = false
    private var old = ""

    init {
        typeface = resources.getFont(R.font.jetbrains_mono_regular); textSize = 14f; fontFeatureSettings = "'liga' 0, 'calt' 0"
        setTextColor(TEXT); background = null; gravity = Gravity.TOP or Gravity.START; includeFontPadding = false
        lineHeight = maxOf((27 * d * resources.configuration.fontScale).toInt(), 1)
        // No learning, no corrections, no filling in, and nothing kept by Android: what is written here can be a password.
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        typeface = resources.getFont(R.font.jetbrains_mono_regular)
        imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setHorizontallyScrolling(true); isSaveEnabled = false; importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        if (android.os.Build.VERSION.SDK_INT >= 30) importantForContentCapture = IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        highlightColor = 0x55FFB454; textCursorDrawable = android.graphics.drawable.GradientDrawable().apply { setColor(AMBER); setSize((2 * d).toInt(), 0) }
        side(1)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, at: Int, count: Int, after: Int) { if (!quiet) old = s.subSequence(at, at + count).toString() }
            override fun onTextChanged(s: CharSequence, at: Int, before: Int, count: Int) { if (!quiet) remember(at, old, s.subSequence(at, at + count).toString()) }
            override fun afterTextChanged(s: Editable) { written++; side(lineCount); if (!quiet) onText(s.toString()) }
        })
    }
    // Room for the numbers: three digits always, more when there are more.
    private fun side(lines: Int) { numbers.textSize = textSize; val w = (numbers.measureText("0") * maxOf(2, lines.toString().length) + 26 * d).toInt(); if (paddingLeft != w) setPadding(w, (6 * d).toInt(), (16 * d).toInt(), (40 * d).toInt()) }

    /** Puts in another text. It is not something that can be undone. */
    fun show(t: String) { quiet = true; setText(t); quiet = false; done.clear(); undone.clear(); onHistory(false, false); setSelection(0) }
    /** Puts in another text, and undo brings the one before back. Only what differs is touched, so the place on the screen stays. */
    fun change(t: String) {
        val o = text.toString(); if (o == t) return
        val a = o.commonPrefixWith(t).length; val b = minOf(o.commonSuffixWith(t).length, minOf(o.length, t.length) - a)
        text.replace(a, o.length - b, t, a, t.length - b)
    }
    private fun remember(at: Int, was: String, now: String) {
        if (was == now) return
        undone.clear(); val last = done.lastOrNull(); val time = System.currentTimeMillis()
        // Letters that follow each other are undone together, a word at a time.
        if (last != null && was.isEmpty() && now.length == 1 && last.new.isNotEmpty() && last.old.isEmpty() && last.at + last.new.length == at && time - last.time < 1500 && !now[0].isWhitespace() && '\n' !in last.new) { done.removeLast(); done.addLast(Edit(last.at, "", last.new + now, time)) }
        else done.addLast(Edit(at, was, now, time))
        // A keyboard may put in a whole word again for each letter.
        var kept = 0; for (e in done) kept += e.old.length + e.new.length; while (kept > 4_000_000 || done.size > 2000) { val e = done.removeFirst(); kept -= e.old.length + e.new.length }
        onHistory(done.isNotEmpty(), false)
    }
    fun undo() { val e = done.removeLastOrNull() ?: return; put(e.at, e.new.length, e.old); undone.addLast(e); onHistory(done.isNotEmpty(), true) }
    fun redo() { val e = undone.removeLastOrNull() ?: return; put(e.at, e.old.length, e.new); done.addLast(e); onHistory(true, undone.isNotEmpty()) }
    private fun put(at: Int, n: Int, t: String) { quiet = true; text.replace(at, at + n, t); quiet = false; setSelection(at + t.length); onText(text.toString()) }

    /** Moves the chosen lines by one level. */
    fun indent(more: Boolean) {
        val t = text; val from = t.lastIndexOf('\n', selectionStart - 1) + 1; val end = t.indexOf('\n', maxOf(from, selectionEnd - if (selectionEnd > selectionStart) 1 else 0)).let { if (it < 0) t.length else it }
        val lines = t.substring(from, end).split('\n'); val first = lines[0].length
        val out = lines.map { l -> if (more) if (l.isBlank() && lines.size > 1) l else " ".repeat(step - front(l) % step) + l else l.drop(((front(l) - 1).mod(step) + 1).coerceAtMost(front(l))) }
        val a = selectionStart; val b = selectionEnd; val moved = out[0].length - first; val all = out.sumOf { it.length } - lines.sumOf { it.length }
        t.replace(from, end, out.joinToString("\n")); setSelection(maxOf(from, a + moved).coerceAtMost(t.length), maxOf(from, b + all).coerceAtMost(t.length))
    }
    private fun front(l: String) = l.length - l.trimStart(' ').length
    /** Writes [t] where the cursor is. */
    fun put(t: String) { val a = minOf(selectionStart, selectionEnd); val b = maxOf(selectionStart, selectionEnd); text.replace(maxOf(0, a), maxOf(0, b), t) }
    /** Makes the line a remark, or a normal line again. */
    fun remark() {
        val t = text; val from = t.lastIndexOf('\n', selectionStart - 1) + 1; var i = from; while (i < t.length && t[i] == ' ') i++
        if (i < t.length && t[i] == '#') t.delete(i, if (i + 1 < t.length && t[i + 1] == ' ') i + 2 else i + 1) else t.insert(i, "# ")
    }
    /** Goes to the next place where [what] stands. False if there is none. */
    fun find(what: String): Boolean {
        if (what.isEmpty()) return true
        val t = text.toString(); val from = maxOf(selectionStart, selectionEnd)
        var i = t.indexOf(what, from, ignoreCase = true); if (i < 0) i = t.indexOf(what, 0, ignoreCase = true); if (i < 0) return false
        setSelection(i, i + what.length); post { bringPointIntoView(i) }; return true
    }
    fun goTo(line: Int) { val l = layout ?: return; if (line in 0 until l.lineCount) { setSelection(l.getLineEnd(line).let { if (it > l.getLineStart(line) && text[it - 1] == '\n') it - 1 else it }); post { bringPointIntoView(selectionStart) } } }
    fun keyboard() { requestFocus(); context.getSystemService(InputMethodManager::class.java).showSoftInput(this, 0) }

    // Android would leave the keyboard over whatever comes next.
    override fun onDetachedFromWindow() { context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0); super.onDetachedFromWindow() }

    /** A new line starts below the text above it. After a colon in YAML, it starts one level further in. */
    private fun enter() {
        val t = text; val at = minOf(selectionStart, selectionEnd); val from = t.lastIndexOf('\n', at - 1) + 1; val l = t.substring(from, at)
        val list = if (yaml && l.trimStart().startsWith("- ") && ":" in l) 2 else 0
        put("\n" + " ".repeat(front(l) + list + if (yaml && l.trimEnd().endsWith(":") && !l.trimStart().startsWith("#")) step else 0))
    }
    override fun onCreateInputConnection(o: EditorInfo) = super.onCreateInputConnection(o)?.let { c ->
        object : android.view.inputmethod.InputConnectionWrapper(c, true) {
            override fun commitText(t: CharSequence, at: Int): Boolean { if (t.toString() == "\n") { finishComposingText(); enter(); return true }; return super.commitText(t, at) }
        }
    }
    override fun onKeyDown(code: Int, e: android.view.KeyEvent): Boolean {
        if (code == android.view.KeyEvent.KEYCODE_ENTER) { enter(); return true }
        if (code == android.view.KeyEvent.KEYCODE_TAB) { indent(!e.isShiftPressed); return true }
        if (e.isCtrlPressed && code == android.view.KeyEvent.KEYCODE_Z) { if (e.isShiftPressed) redo() else undo(); return true }
        return super.onKeyDown(code, e)
    }
    // Android's own undo knows nothing of ours.
    override fun onTextContextMenuItem(id: Int): Boolean = when (id) { android.R.id.undo -> { undo(); true }; android.R.id.redo -> { redo(); true }; android.R.id.paste -> super.onTextContextMenuItem(android.R.id.pasteAsPlainText); else -> super.onTextContextMenuItem(id) }

    override fun onDraw(c: Canvas) {
        val l = layout; if (l == null) { super.onDraw(c); return }
        c.getClipBounds(seen); val top = totalPaddingTop
        val first = l.getLineForVertical(maxOf(0, seen.top - top)); val last = l.getLineForVertical(maxOf(0, seen.bottom - top))
        val s = scrollX.toFloat(); val here = if (isFocused) l.getLineForOffset(maxOf(0, selectionStart)) else -1
        for (y in first..last) {
            val a = (top + l.getLineTop(y)).toFloat(); val b = (top + l.getLineTop(y) + lineHeight).toFloat()
            if (y == wrong) { fill.color = WRONG_BACK; c.drawRect(s, a, s + width, b, fill) } else if (y == here) { fill.color = HERE; c.drawRect(s, a, s + width, b, fill) }
        }
        colors(first, last)
        super.onDraw(c)
        // The numbers stay where they are when a long line is moved, so they get a ground of their own.
        val w = paddingLeft - 12 * d; fill.color = GROUND; if (scrollX > 0) c.drawRect(s, seen.top.toFloat(), s + w, seen.bottom.toFloat(), fill)
        for (y in first..last) {
            val a = (top + l.getLineTop(y)).toFloat(); val base = (top + l.getLineBaseline(y)).toFloat()
            if (y in changed) { fill.color = AMBER; c.drawRect(s, a, s + 3 * d, a + lineHeight, fill) }
            numbers.color = if (y == wrong) WRONG else if (y == here) TEXT else DIM; c.drawText((y + 1).toString(), s + w, base, numbers)
        }
    }

    private class Ink2(val color: Int) : CharacterStyle(), UpdateAppearance { override fun updateDrawState(p: TextPaint) { p.color = color } }
    private var coloredFrom = -1; private var coloredTo = -1; private var written = 0; private var coloredAt = -1
    /** Colors the lines from [first] to [last] and some around them, and takes the colors of the rest away. The next frame then shows them. */
    private fun colors(first: Int, last: Int) {
        if (coloredAt == written && first >= coloredFrom && last <= coloredTo) return
        val l = layout; val t = text as Spannable
        coloredFrom = maxOf(0, first - 60); coloredTo = minOf(l.lineCount - 1, last + 60); coloredAt = written
        val a = l.getLineStart(coloredFrom); val b = l.getLineEnd(coloredTo)
        for (s in t.getSpans(0, t.length, Ink2::class.java)) t.removeSpan(s)
        for ((x, y, c) in Colors.of(t.substring(a, b), yaml)) t.setSpan(Ink2(c), a + x, a + y, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    companion object {
        private const val TEXT = 0xFFF1F2F5.toInt(); private const val DIM = 0xFF6E727C.toInt(); private const val AMBER = 0xFFFFB454.toInt(); private const val GROUND = 0xFF121316.toInt()
        private const val HERE = 0xFF1B1D21.toInt(); private const val WRONG_BACK = 0xFF33161C.toInt(); private const val WRONG = 0xFFFFB4AB.toInt()
    }
}

/** Colors for the parts of a line. It goes by the look of a line and not by the whole file, so it can be wrong inside a long text. It only colors. */
internal object Colors {
    private const val NAME = 0xFFB9CDF5.toInt(); private const val WORD = 0xFFA9DDB9.toInt(); private const val NUMBER = 0xFFFFC67D.toInt(); private const val REMARK = 0xFF8F939D.toInt()
    private val pair = Regex("^(\\s*(?:- +)*)(\"[^\"]*\"|'[^']*'|[^\\s#\"'\\[{][^:#]*?)(:)(?=\\s|$)"); private val dash = Regex("^\\s*(?:- +)+"); private val setting = Regex("^(\\s*(?:export +)?)([A-Za-z_][A-Za-z0-9_.-]*)( *=)")
    private val number = Regex("-?\\d+(\\.\\d+)?|true|false|null|yes|no|~"); private val json = Regex("(\"(?:[^\"\\\\]|\\\\.)*\")(\\s*:)?|-?\\b\\d+(?:\\.\\d+)?\\b|\\b(?:true|false|null)\\b")
    fun of(text: String, yaml: Boolean): List<Triple<Int, Int, Int>> {
        val out = ArrayList<Triple<Int, Int, Int>>(); var at = 0
        for (l in text.split('\n')) { if (l.length < 2000) line(l, at, yaml, out); at += l.length + 1 }
        return out
    }
    private fun line(l: String, at: Int, yaml: Boolean, out: MutableList<Triple<Int, Int, Int>>) {
        fun add(a: Int, b: Int, c: Int) { if (b > a) out += Triple(at + a, at + b, c) }
        val trimmed = l.trimStart(); val front = l.length - trimmed.length
        if (trimmed.startsWith("#") || trimmed.startsWith("//")) return add(front, l.length, REMARK)
        var from = front
        val p = (if (yaml) pair else null)?.find(l)
        if (p != null) { val n = p.groups[2]!!.range; add(n.first, n.last + 1, NAME); from = p.range.last + 1 }
        else if (yaml) dash.find(l)?.let { from = it.range.last + 1 }
        else { val s = setting.find(l); if (s != null) { val n = s.groups[2]!!.range; add(n.first, n.last + 1, NAME); from = s.range.last + 1 } else { for (m in json.findAll(l)) add(m.range.first, m.groups[1]?.range?.last?.plus(1) ?: (m.range.last + 1), if (m.groups[2] != null) NAME else if (m.groups[1] != null) WORD else NUMBER); return } }
        // A remark at the end begins with a space before it, and not inside quotes.
        var end = l.length; var q = ' '
        for (i in from until l.length) { val c = l[i]; if (q != ' ') { if (c == q) q = ' ' } else if ((c == '"' || c == '\'') && (i == from || !l[i - 1].isLetterOrDigit())) q = c else if (c == '#' && i > 0 && l[i - 1] == ' ') { end = i; break } }
        val v = l.substring(from, end); val a = from + (v.length - v.trimStart().length); val b = from + v.trimEnd().length
        if (b > a) add(a, b, if (number.matches(l.substring(a, b))) NUMBER else WORD)
        add(end, l.length, REMARK)
    }
}
