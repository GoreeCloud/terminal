// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goreecloud.terminal.engine.Session
import com.goreecloud.terminal.ui.Amount
import com.goreecloud.terminal.ui.Copied
import com.goreecloud.terminal.ui.Deal
import com.goreecloud.terminal.ui.FindBar
import com.goreecloud.terminal.ui.FindField
import com.goreecloud.terminal.ui.HIDDEN
import com.goreecloud.terminal.ui.PickBar
import com.goreecloud.terminal.ui.SessionMenu
import com.goreecloud.terminal.ui.TerminalView
import com.goreecloud.terminal.ui.TooMuch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** What a person does with the text of one session: its menu, copying, picking by hand, and finding. Nothing is copied or saved without a tap. */
internal class Taking(private val name: String, private val session: Session, private val asks: Clip, private val scope: CoroutineScope, private val about: String? = "Address, key and files") {
    enum class Mode { NONE, MENU, TOO_MUCH, PICK, FIND }
    /** What came of it, for a moment. */
    class Note(val what: String, val more: String, val ok: Boolean = true, val clear: Boolean = false)

    var mode by mutableStateOf(Mode.NONE); private set
    var note by mutableStateOf<Note?>(null)
    var view: TerminalView? = null
    private var all by mutableStateOf<Amount?>(null); private var seen by mutableStateOf<Amount?>(null); private var last by mutableStateOf<String?>(null); private var filled by mutableStateOf(false)
    // Too much to copy: the whole text, and where it is from.
    private var large = ""; private var tail = ""; private var whole = true; private var sizes by mutableStateOf<Pair<Amount, Amount>?>(null)
    private var picked by mutableIntStateOf(0)
    var words by mutableStateOf(""); private set
    private var hit by mutableStateOf<Session.Hit?>(null); private var looked by mutableStateOf(false)
    // One after the other, because reading and finding both take the whole session.
    private val io = Dispatchers.IO.limitedParallelism(1)
    /** Null if the session was closed meanwhile, or if a program took the screen. */
    private suspend fun <T> read(what: () -> T): T? = withContext(io) { try { what() } catch (e: IllegalStateException) { null } }

    fun menu() {
        if (mode == Mode.MENU) return leave()
        leave(); all = null; seen = null; last = null; note = null; mode = Mode.MENU
        scope.launch {
            filled = read { session.filled } == true; seen = read { session.text(Session.Part.SEEN)?.let(::Amount) }; last = read { session.last()?.first?.lineSequence()?.first()?.trim()?.take(60) }?.takeIf { it.isNotEmpty() }
            if (!filled) all = read { session.text(Session.Part.ALL)?.let(::Amount) }
        }
    }
    fun leave() {
        val before = mode; mode = Mode.NONE; large = ""; tail = ""; sizes = null
        if (before == Mode.PICK) view?.stopPicking()
        if (before == Mode.FIND) { words = ""; hit = null; looked = false; session.find(null) }
    }

    private fun take(wholeSession: Boolean, what: () -> String?) = scope.launch {
        val t = read(what)
        when {
            t == null -> { leave(); note = Note("This could not be copied", "The text is not there any more.", ok = false) }
            t.isBlank() -> { leave(); note = Note("There is nothing to copy", "The screen is empty.", ok = false) }
            read { t.toByteArray().size > Session.CLIP } == true -> { leave(); large = t; whole = wholeSession; read { tail = Session.end(t) }; sizes = Amount(large) to Amount(tail); mode = Mode.TOO_MUCH }
            else -> give(t)
        }
    }
    private fun give(t: String) {
        leave()
        note = if (asks.clip(t)) Note("${Amount(t).let { if (it.lines == 1) "1 line is" else "${it.lines()} are" }} copied", HIDDEN, clear = true) else Note("This could not be copied", "Android did not take the text.", ok = false)
    }
    fun copyAll() = take(true) { session.text(Session.Part.ALL) }
    private fun copySeen() = take(true) { session.text(Session.Part.SEEN) }
    private fun copyLast() = take(false) { session.last()?.second }
    fun copyPicked() = take(false) { session.text(Session.Part.PICKED) }
    private fun save() {
        val t = large; val n = Amount(t).lines(); leave()
        asks.save("${name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "session" }}-${LocalDate.now()}.txt", t) { ok -> note = if (ok) Note("$n are saved", "In the file that you chose.") else Note("This could not be saved", "The file may be incomplete.", ok = false) }
    }

    fun pick() { leave(); if (view?.pickLast() != true) note = Note("There is nothing to pick", "The screen is empty.", ok = false) }
    /** The view says how many lines are picked, also when a person held a word. */
    fun onPicked(lines: Int) { if (lines > 0) { if (mode != Mode.PICK) { leave(); note = null; mode = Mode.PICK }; picked = lines } else if (mode == Mode.PICK) mode = Mode.NONE }

    fun find(first: String = "") { leave(); note = null; words = first; mode = Mode.FIND }
    private fun findPicked() { scope.launch { val t = read { session.text(Session.Part.PICKED) }.orEmpty().lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(200).orEmpty(); find(t) } }
    /** Begins to look for [words], from the newest place on. */
    suspend fun look() { if (mode != Mode.FIND) return; val w = words; val h = read { if (mode != Mode.FIND) null else { session.find(w); if (w.isEmpty()) null else session.step(newer = false) } }; if (w == words && mode == Mode.FIND) { hit = h; looked = w.isNotEmpty() } }
    private var fitting: Job? = null
    /** The keyboard came or went. Where the words are is looked up again, once it is still. */
    fun fit() { if (mode == Mode.FIND) { fitting?.cancel(); fitting = scope.launch { delay(150); val h = read { session.refind() }; if (h != null && mode == Mode.FIND) hit = h } } }
    private fun step(newer: Boolean) { scope.launch { val h = read { session.step(newer) }; if (mode == Mode.FIND) hit = h } }

    @Composable fun Over(about: () -> Unit, end: () -> Unit) {
        if (mode == Mode.MENU) SessionMenu(name, about, all, filled, seen, last, Deal(::copyAllNow, ::copySeenNow, ::copyLastNow, ::pick, { find() }, { leave(); about() }, { leave(); end() }, ::leave))
        else sizes?.let { (a, e) -> TooMuch(a, e, seen, whole, ::save, { give(tail) }, ::copySeenNow, ::leave) }
    }
    private fun copyAllNow() { copyAll() }
    private fun copySeenNow() { copySeen() }
    private fun copyLastNow() { copyLast() }
    val over get() = mode == Mode.MENU || mode == Mode.TOO_MUCH
    @Composable fun Head() = FindField(words, hit.let { h -> if (h != null) "${Amount.number(h.at)} of ${Amount.number(h.of)}" else if (looked) "None" else "" }, ::leave, { step(newer = false) }) { words = it; looked = false; hit = null }
    @Composable fun Below() = if (mode == Mode.PICK) PickBar(picked, { copyPicked() }, { view?.pickAll() }, ::findPicked, ::leave) else {
        val h = hit
        FindBar(when { h != null -> h.command?.let { "In ${it.lineSequence().first().take(60)}" } ?: "Found in this session"; looked -> "This is not in the session"; else -> "Type what you look for" }, if (h != null) "Line ${Amount.number(h.row)} of ${Amount.number(h.rows)}" else "", h != null, { step(newer = false) }, { step(newer = true) })
    }
    @Composable fun Say() { note?.let { n -> Copied(n.what, n.more, n.ok, if (n.clear) ({ asks.unclip(); note = null }) else null) } }
}
