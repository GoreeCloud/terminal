// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.engine.Session
import java.util.Locale

/** How much text something is. */
class Amount(val lines: Int, val bytes: Int) {
    constructor(text: String) : this(if (text.isEmpty()) 0 else text.trimEnd('\n').count { it == '\n' } + 1, text.toByteArray().size)
    fun lines() = lines(lines)
    fun size() = when { bytes < 1024 -> "$bytes bytes"; bytes < 1_048_576 -> "${bytes / 1024} KB"; else -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0) }
    companion object { fun number(n: Int): String = String.format(Locale.US, "%,d", n); fun lines(n: Int) = if (n == 1) "1 line" else "${number(n)} lines" }
}

private object Deeds {
    const val SEEN = "M4 5h16v14H4zM8 9h8M8 13h5"; const val LAST = "m5 8 4 4-4 4M12 16h7"; const val PICK = "M5 4h4M7 4v16M5 20h4M13 8h7M13 12h7M13 16h4"
    const val FILE = "M6 3h8l4 4v14H6zM14 3v4h4M12 11v6M9.500 14.500 12 17l2.500-2.500"; const val COMPUTER = "M4 5h16v6H4zM4 13h16v6H4zM8 8h.01M8 16h.01"
    const val UP = "m6 15 6-6 6 6"; const val DOWN = "m6 9 6 6 6-6"
}

/** What lies over a session and leaves it dimmed. A tap beside it is the same as [leave], and so is the way back. */
@Composable internal fun Over(title: String, leave: () -> Unit, inner: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(Color(0x9E121316)).pointerInput(leave) { detectTapGestures { leave() } }) {
    Column(Modifier.align(Alignment.BottomCenter).padding(10.dp).clip(RoundedCornerShape(36.dp)).background(Ink.raised).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(24.dp, 24.dp, 24.dp, 12.dp), Arrangement.spacedBy(14.dp)) { inner() }
}
/** The choice that most people want. */
@Composable internal fun Lead(sign: String, name: String, value: String, press: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(26.dp)).background(Ink.amber).clickable(role = Role.Button, onClick = press).padding(20.dp, 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Sign(sign, Ink.onAmber, 26.dp, 2f); Column(Modifier.weight(1f)) { Words(name, size = 17.sp, color = Ink.onAmber, weight = FontWeight.SemiBold, high = 1.3f); Words(value, size = 13.sp, color = Color(0xFF4A2A00), high = 1.4f) }
    }
@Composable internal fun Deed(sign: String, name: String, value: String? = null, first: Boolean = false, press: () -> Unit) = Column {
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.sheet))
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(role = Role.Button, onClick = press).padding(4.dp, 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Sign(sign); Column(Modifier.weight(1f)) { Words(name, weight = FontWeight.SemiBold, high = 1.3f); if (value != null) Words(value, size = 13.sp, color = Ink.quiet, high = 1.4f) }
    }
}

/** What the menu of a session leads to. */
class Deal(val all: () -> Unit, val seen: () -> Unit, val last: () -> Unit, val pick: () -> Unit, val find: () -> Unit, val about: () -> Unit, val end: () -> Unit, val leave: () -> Unit)

/** The approved drawing "The menu of a session" (docs/design/copy.png). [all] is null while the lines are counted. While a program is [filled], there is no more than what is [seen]. [last] is null if the shell does not say where a command begins. [about] says what there is to know about a computer, if there is a page for it. */
@Composable
fun SessionMenu(name: String, about: String?, all: Amount?, filled: Boolean, seen: Amount?, last: String?, deal: Deal) = Over("Menu of this session", deal.leave) {
    Title("What do you need?", size = 26.sp)
    val some = seen?.lines() ?: "What is on the screen"
    if (filled) Lead(Deeds.SEEN, "Copy what you see", "$some. A program fills the screen, so the text before it is out of reach.", deal.seen)
    else Lead(Lines.COPY, "Copy all text", if (all == null) "Counting the lines…" else "${all.lines()} of this session, ${all.size()}", deal.all)
    Column {
        if (!filled) Deed(Deeds.SEEN, "Copy what you see", some, first = true, press = deal.seen)
        if (last != null) Deed(Deeds.LAST, "Copy the last command", "$last and its answer", press = deal.last)
        Deed(Deeds.PICK, "Pick text by hand", "Or hold a word in the session", first = filled, press = deal.pick)
        Deed(Lines.FIND, "Find in this session", press = deal.find)
        if (about != null) Deed(Deeds.COMPUTER, "About $name", about, press = deal.about)
        Deed(Lines.CLOSE, "End this session", press = deal.end)
    }
}

/** The approved drawing "Too much to copy" (docs/design/too-much.png). Nothing is cut off in silence. [whole] is false for what was picked, or for one command. */
@Composable
fun TooMuch(all: Amount, end: Amount, seen: Amount?, whole: Boolean, save: () -> Unit, copyEnd: () -> Unit, copySeen: () -> Unit, leave: () -> Unit) = Over("Too much to copy", leave) {
    Drawing(322f, 124f, "A long page does not fit onto the clipboard") {
        drawRoundRect(Ink.text, Offset(22f, 10f), Size(86f, 110f), CornerRadius(12f)); box(14f, 0f, 102f, 12f, 6f, Ink.soft)
        for ((i, w) in listOf(46f, 58f, 34f, 52f, 40f).withIndex()) dash(36f, 30f + i * 14, 36f + w, 30f + i * 14, Ink.button, 5f)
        dots("M130 62h31", Ink.amber, 6f, 14f); box(180f, 22f, 76f, 92f, 16f, Ink.amber); box(200f, 12f, 36f, 22f, 9f, Ink.onAmber); dash(198f, 56f, 238f, 56f, Ink.onAmber, 5f); dash(198f, 72f, 226f, 72f, Ink.onAmber, 5f)
        drawCircle(Ink.raised, 19f, Offset(256f, 102f)); drawCircle(Ink.gold, 15f, Offset(256f, 102f)); dash(256f, 94f, 256f, 103f, Ink.onAmber, 4f); dash(256f, 109.5f, 256f, 109.6f, Ink.onAmber, 4f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title("This is too much to copy at once", size = 26.sp); Words("${if (whole) "The session holds" else "This is"} ${all.size()} of text. Copying takes up to ${Session.CLIP / 1024} KB. Nothing is copied yet.", size = 15.sp, color = Ink.soft) }
    Lead(Deeds.FILE, "Save all of it as a file", "You choose where", save)
    Column { Deed(Lines.COPY, "Copy the end of it", "The last ${end.lines()}, ${end.size()}", first = true, press = copyEnd); Deed(Deeds.SEEN, "Copy what you see", seen?.lines(), press = copySeen) }
    Plain("Not now", Modifier.fillMaxWidth(), press = leave)
}

/** The approved drawing "Copied" (docs/design/copied.png). It is only shown after Android has taken the text. Not [ok] says that it did not work. */
@Composable
fun Copied(what: String, more: String, ok: Boolean = true, clear: (() -> Unit)?) = Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (ok) Color(0xFF1F3328) else Ink.alarm).padding(14.dp, 12.dp, 10.dp, 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(if (ok) Ink.green else Ink.red), Alignment.Center) { if (ok) Sign(Lines.DONE, Color(0xFF0E2417), 24.dp, 2.6f) else Sign(Lines.CLOSE, Ink.onAlarm, 24.dp, 2.6f) }
    Column(Modifier.weight(1f)) { Words(what, weight = FontWeight.SemiBold, high = 1.3f); Words(more, size = 13.sp, color = if (ok) Color(0xFFBFD9C8) else Ink.alarmText, high = 1.35f) }
    if (clear != null) Push("Clear it", ground = Color(0xFF33503F), ink = Color(0xFFE9F7EE), high = 48.dp, press = clear)
}
/** What is said after copying. Since Android 13, the clipboard can keep its preview hidden. */
val HIDDEN = if (Build.VERSION.SDK_INT >= 33) "As plain text. Android hides the preview." else "As plain text."

/** The approved drawing "Pick text by hand" (docs/design/pick.png), below the session. */
@Composable
fun PickBar(lines: Int, copy: () -> Unit, all: () -> Unit, find: () -> Unit, leave: () -> Unit) = Column(Modifier.padding(12.dp, 10.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
    Words(if (lines == 1) "1 line is picked" else "${Amount.number(lines)} lines are picked", size = 13.sp, color = Ink.quiet, high = 1.3f)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Ink.raised).padding(6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        @Composable fun act(sign: String, name: String, main: Boolean, press: () -> Unit) = Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(if (main) Ink.amber else Color.Transparent).clickable(role = Role.Button, onClick = press), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            val ink = if (main) Ink.onAmber else Ink.text; Sign(sign, ink, 20.dp, 2f); Words(name, size = 15.sp, color = ink, weight = FontWeight.SemiBold, high = 1.3f)
        }
        act(Lines.COPY, "Copy", true, copy); act(Deeds.PICK, "All", false, all); act(Lines.FIND, "Find", false, find); Round(Lines.CLOSE, "Stop picking", Color.Transparent, press = leave)
    }
}

/** The approved drawing "Find in a session" (docs/design/find.png), in place of the name of the computer. [place] says which of how many. */
@Composable
fun FindField(words: String, place: String, leave: () -> Unit, go: () -> Unit, change: (String) -> Unit) = Row(Modifier.padding(12.dp, 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    val here = remember { FocusRequester() }
    LaunchedEffect(Unit) { here.requestFocus() }
    Round(Lines.BACK, "Stop finding", press = leave)
    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF1B1C20)).border(2.dp, Ink.amber, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Sign(Lines.FIND, Ink.amber, 20.dp, 2f)
        BasicTextField(words, { change(it.replace("\n", "")) }, Modifier.weight(1f).heightIn(min = 48.dp).focusRequester(here).semantics(mergeDescendants = true) { contentDescription = "Find in this session"; keptOut() }, textStyle = TextStyle(Ink.text, 15.sp, fontFamily = Mono), singleLine = true,
            // What a person looks for can be as private as what a server prints.
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Search), keyboardActions = KeyboardActions { go() }, cursorBrush = SolidColor(Ink.amber),
            decorationBox = { inner -> Box(Modifier.heightIn(min = 48.dp), Alignment.CenterStart) { if (words.isEmpty()) Words("Find", size = 15.sp, color = Ink.faint, mono = true); inner() } })
        if (place.isNotEmpty()) Words(place, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 13.sp, Ink.quiet)
    }
}
/** Where the place is that is shown, and the way to the others. */
@Composable
fun FindBar(where: String, line: String, more: Boolean, older: () -> Unit, newer: () -> Unit) = Row(Modifier.padding(12.dp, 10.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Ink.raised).padding(20.dp, 6.dp, 6.dp, 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f).heightIn(min = 48.dp), Arrangement.Center) { Words(where, size = 15.sp, weight = FontWeight.SemiBold, high = 1.3f); if (line.isNotEmpty()) Words(line, size = 13.sp, color = Ink.quiet, high = 1.3f) }
    if (more) { Round(Deeds.UP, "The one before", Color(0xFF33363D), press = older); Round(Deeds.DOWN, "The next one", Ink.amber, ink = Ink.onAmber, press = newer) }
}
