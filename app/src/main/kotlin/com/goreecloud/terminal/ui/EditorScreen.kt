// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goreecloud.terminal.files.Mistake
import com.goreecloud.terminal.files.Mistake.Kind

/** How the text looks to the check. [good] is null while nothing is known, or if this kind of file can't be checked. */
class Verdict(val says: String?, val good: Boolean?)

/** The approved drawing "Editor" (docs/design/editor.png). [save] is null while there is nothing to save or nothing may be saved. [over] lies on top: a mistake or a clash. */
@Composable
fun EditorScreen(name: String, state: String, tone: Color, view: CodeView, verdict: Verdict, canUndo: Boolean, canRedo: Boolean, readOnly: Boolean, back: () -> Unit, save: (() -> Unit)?, over: (@Composable () -> Unit)? = null, dim: Boolean = false) = Box(Modifier.fillMaxSize().background(Ink.ground)) {
    var find by remember { mutableStateOf<String?>(null) }; var none by remember { mutableStateOf(false) }
    val behind = over != null
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.padding(12.dp, 8.dp, 12.dp, 10.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Round(Lines.BACK, "Back", press = back)
            Column(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Ink.raised).padding(horizontal = 18.dp, vertical = 4.dp), Arrangement.Center) { Words(name, size = 15.sp, weight = FontWeight.SemiBold, high = 1.25f); Words(state, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 12.sp, tone, high = 1.3f) }
            if (save != null && !behind) Main("Save", high = 48.dp, press = save)
        }
        AndroidView({ view }, Modifier.weight(1f).fillMaxWidth().clipToBounds().then(if (dim) Modifier.alpha(.4f) else Modifier).then(if (behind) Modifier.clearAndSetSemantics {} else Modifier))
        if (!behind) Column(Modifier.padding(top = 8.dp, bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (find != null) Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Find", find!!, Modifier.weight(1f), "Not in this file".takeIf { none }, keys = KeyboardOptions(imeAction = ImeAction.Search), done = { none = !view.find(find!!) }) { find = it; none = false }
                Round(Lines.CLOSE, "Close the search") { find = null; none = false; view.requestFocus() }
            } else if (verdict.says != null) Row(Modifier.padding(horizontal = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (verdict.good == true) Sign(Lines.DONE, Ink.green, 18.dp, 2.6f); Words(verdict.says, size = 14.sp, color = if (verdict.good == true) Ink.green else if (verdict.good == false) Ink.red else Ink.quiet, high = 1.4f) }
            // Eight keys that each fit a finger. A narrow screen gives them its edges too, and on a very narrow one they can be moved.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val side = ((maxWidth - KEY * 8) / 2).coerceIn(0.dp, 12.dp); val w = ((maxWidth - side * 2) / 8).coerceAtLeast(KEY)
                Row(Modifier.padding(horizontal = side).then(if (readOnly) Modifier else Modifier.fillMaxWidth()).clip(RoundedCornerShape(26.dp)).background(Ink.raised).horizontalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                    if (!readOnly) {
                        Tool(w, "Less indent", Lines.LESS_IN) { view.indent(false) }; Tool(w, "More indent", Lines.MORE_IN) { view.indent(true) }
                        Letter(w, "Dash", "-") { view.put("- ") }; Letter(w, "Colon", ":") { view.put(": ") }; Letter(w, "Comment", "#") { view.remark() }
                        Tool(w, "Undo", Lines.UNDO, canUndo) { view.undo() }; Tool(w, "Do again", Lines.AGAIN, canRedo) { view.redo() }
                    }
                    Tool(w, "Find", Lines.FIND) { find = find ?: ""; if (find!!.isNotEmpty()) none = !view.find(find!!) }
                }
            }
        }
    }
    over?.invoke()
}
private val KEY = 48.dp
@Composable
private fun Tool(w: Dp, says: String, sign: String, on: Boolean = true, press: () -> Unit) = Box(Modifier.size(w, 48.dp).clip(RoundedCornerShape(20.dp)).clickable(on, role = Role.Button, onClick = press).semantics { contentDescription = says }, Alignment.Center) { Sign(sign, if (on) Ink.text else Ink.dim, 22.dp, 2f) }
@Composable
private fun Letter(w: Dp, says: String, letter: String, press: () -> Unit) = Box(Modifier.size(w, 48.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = press).clearAndSetSemantics { contentDescription = says; role = Role.Button; onClick { press(); true } }, Alignment.Center) { Words(letter, size = 15.sp, weight = FontWeight.SemiBold, high = 1.2f) }

/** What is wrong, in words for a person: a headline and an explanation. */
internal fun words(m: Mistake, text: String): Pair<String, String> {
    val lines = text.split('\n'); val l = lines.getOrElse(m.line - 1) { "" }
    fun front(s: String) = s.length - s.trimStart(' ').length
    fun name(s: String) = s.trim().removePrefix("- ").substringBefore(':').trim().trim('"', '\'').takeIf { it.isNotEmpty() && it.length <= 40 }
    return when (m.kind) {
        Kind.INDENT -> {
            val n = m.detail.toIntOrNull()
            if (n == null) "Line ${m.line} starts at the wrong place" to "YAML goes by the spaces in front. This line fits to none of the lines above it, and there is more than one way to mend it. Nothing is saved yet."
            else {
                val fits = front(l) - n; val near = (listOf(m.line, m.line - 2)).mapNotNull { lines.getOrNull(it) }.firstOrNull { it.isNotBlank() && front(it) == fits && name(it) != null }
                val count = kotlin.math.abs(n); val many = if (count == 1) "one space" else "${listOf("", "", "two", "three", "four", "five", "six", "seven", "eight").getOrElse(count) { count.toString() }} spaces"
                "Line ${m.line} is $many " + (if (n > 0) "too far in" else "too far out") to "YAML goes by the spaces in front. " + (if (near != null && name(l) != null) "${name(l)} and ${name(near)} belong together, so they have to start at the same place. " else "") + "Nothing is saved yet."
            }
        }
        Kind.TAB -> "Line ${m.line} starts with a tab" to "It looks like spaces, but YAML does not allow it. Nothing is saved yet."
        Kind.COLON -> "Line ${m.line} needs a space" to "After a colon there has to be a space. Otherwise it is read as one word. Nothing is saved yet."
        Kind.QUOTE -> "A quote on line ${m.line} never ends" to "It begins there, and everything after it belongs to it. Nothing is saved yet."
        Kind.BRACKET -> "A bracket on line ${m.line} never ends" to "It is opened there and not closed. Nothing is saved yet."
        Kind.TWICE -> "${m.detail.take(40)} is there twice" to "The second one is on line ${m.line}. Many programs quietly use only one of them. Nothing is saved yet."
        Kind.OTHER -> "Line ${m.line} can’t be read" to (m.detail.take(160).replaceFirstChar(Char::uppercaseChar).let { if (it.isEmpty()) "" else it.trimEnd('.') + ". " }) + "Nothing is saved yet."
    }
}
/** The lines of [new] that are not in [old] at that place, counted from 0. Quick, and good enough for marks at the side. */
internal fun differs(old: String, new: String): Set<Int> {
    if (old == new) return emptySet()
    val a = old.split('\n'); val b = new.split('\n')
    var i = 0; while (i < a.size && i < b.size && a[i] == b[i]) i++
    var j = 0; while (j < a.size - i && j < b.size - i && a[a.size - 1 - j] == b[b.size - 1 - j]) j++
    val mid = i until b.size - j
    return (if (a.size == b.size) mid.filter { a[it] != b[it] } else mid.toList()).toSet().ifEmpty { setOf(minOf(i, b.lastIndex)) }
}
