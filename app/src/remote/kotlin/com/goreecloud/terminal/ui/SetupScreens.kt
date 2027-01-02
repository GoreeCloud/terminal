// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.goreecloud.terminal.Desk

/** The key of the drawings. [x] and [y] are its middle. */
private fun DrawScope.key(x: Float, y: Float, s: Float, turn: Float = 0f) = withTransform({ translate(x, y); rotate(turn, Offset.Zero); scale(s, s, Offset.Zero) }) {
    drawCircle(Ink.amber, 10f, Offset(0f, -15f), style = Stroke(7f)); dash(0f, -5f, 0f, 23f, Ink.amber, 7f); dash(0f, 11f, 9f, 11f, Ink.amber, 7f); dash(0f, 22f, 8f, 22f, Ink.amber, 7f)
}
private fun DrawScope.keyPhone(x: Float, y: Float, w: Float, h: Float, inside: Color, s: Float) { val e = w * .1f; box(x, y, w, h, w * .27f, Ink.white); box(x + e, y + e, w - 2 * e, h - 2 * e, w * .19f, inside); key(x + w / 2, y + h / 2 - 2 * s, s) }

/** A code as the drawings show it: soft dots with whole corners. It is a picture and leads nowhere. */
@Composable internal fun CodePicture(ink: Color, size: Dp) {
    val m = remember { Encoder.encode("gc-terminal add, a picture of a code", ErrorCorrectionLevel.L).matrix }
    Canvas(Modifier.size(size)) {
        val n = m.width; val u = this.size.width / n
        fun corner(x: Int, y: Int) = x < 7 && y < 7 || x >= n - 7 && y < 7 || x < 7 && y >= n - 7
        for (y in 0 until n) for (x in 0 until n) if (m[x, y] == 1.toByte() && !corner(x, y)) drawCircle(ink, u * .46f, Offset((x + .5f) * u, (y + .5f) * u))
        for ((x, y) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) { drawRoundRect(ink, Offset((x + .5f) * u, (y + .5f) * u), Size(6 * u, 6 * u), CornerRadius(1.9f * u), Stroke(u)); drawRoundRect(ink, Offset((x + 2f) * u, (y + 2f) * u), Size(3 * u, 3 * u), CornerRadius(u)) }
    }
}

/** One line that only the person may read. It is empty again as soon as it was used. */
@Composable private fun Secret(name: String, wrong: Boolean, busy: Boolean, value: String, change: (String) -> Unit, done: () -> Unit) {
    var open by remember { mutableStateOf(false) }; val here = remember { FocusRequester() }
    LaunchedEffect(busy) { if (!busy) here.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Words(name, size = 14.sp, color = Ink.quiet, high = 1.4f)
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp)).background(Ink.black).border(2.dp, if (wrong) Ink.red else Ink.amber, RoundedCornerShape(18.dp)).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(value, { change(it.replace("\n", "")) }, Modifier.weight(1f).focusRequester(here).semantics(mergeDescendants = true) { contentDescription = name; keptOut(); if (!open) password() }, enabled = !busy, textStyle = TextStyle(Ink.text, 17.sp, fontFamily = if (open) Mono else null, letterSpacing = if (open) 0.sp else 3.sp), singleLine = true,
                visualTransformation = if (open) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go), keyboardActions = KeyboardActions { done() }, cursorBrush = SolidColor(Ink.amber))
            Round("M2.500 12S6 5.500 12 5.500 21.500 12 21.500 12 18 18.500 12 18.500 2.500 12 2.500 12zM15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0", if (open) "Hide it" else "Show it", Color.Transparent) { open = !open }
        }
    }
}

/** The approved drawing "The password, once" (docs/design/password.png). [says] tells why it did not work the last time. */
@Composable
fun PasswordOnce(name: String, user: String, says: String?, busy: Boolean, go: (CharArray) -> Unit, other: () -> Unit) = Question("Connecting to $name…", "The password, once", Ink.raised) {
    var word by remember { mutableStateOf("") }
    fun use() { if (word.isNotEmpty() && !busy) { val w = word.toCharArray(); word = ""; go(w) } }
    // On a small screen with the keyboard open, the picture makes room, so that both buttons can be seen.
    val edges = WindowInsets.safeDrawing; val density = LocalDensity.current; val free = with(density) { (LocalWindowInfo.current.containerSize.height - edges.getTop(density) - edges.getBottom(density)).toDp() }
    if (free >= 525.dp) Drawing(322f, 92f, "The key of the phone goes to the server") { phone(4f, 0f, 56f, 92f, Ink.black); dots("M76 46h38", Ink.amber, 6f, 13f); key(152f, 46f, .95f, -90f); dots("M190 46h34", Color(0xFF5A5E69), 6f, 13f); server(238f, 8f, 80f, 35f, 6f, Ink.green, Ink.black) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title("Your password, just this once", size = 26.sp); Words("It lets this phone’s key into $name. From then on, your fingerprint is enough.", color = Ink.soft) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Secret("Password of $user on $name", says != null, busy, word, { word = it }, ::use)
        Words(says ?: "Terminal Remote forgets it right away.", size = 14.sp, color = if (says != null) Ink.red else Ink.green, high = 1.4f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Main(if (busy) "One moment…" else "Let this phone in", Modifier.fillMaxWidth(), 56.dp, ::use); Plain("Another way", Modifier.fillMaxWidth(), press = other) }
}

/** The same for what a computer asks in its own words, such as the PIN of its key. The words are its own, so they stand apart from ours. */
@Composable
fun AskSheet(who: String, text: String, again: Boolean, say: (CharArray?) -> Unit) = Box(Modifier.fillMaxSize().background(Color(0x8C08090B)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}) {
    var word by remember(text, again) { mutableStateOf("") }
    fun use() { val w = word.toCharArray(); word = ""; say(w) }
    Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(10.dp).clip(RoundedCornerShape(36.dp)).background(Ink.raised).verticalScroll(rememberScrollState()).padding(24.dp, 26.dp, 24.dp, 14.dp), Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title(if (again) "$who asks again" else "$who asks", size = 26.sp); Words("It needs this to go on. Terminal Remote passes it on and forgets it.", color = Ink.soft) }
        Secret(text.trimEnd(':', ' '), again, false, word, { word = it }, ::use)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Main("Go on", Modifier.fillMaxWidth(), 56.dp, ::use); Plain("Stop", Modifier.fillMaxWidth()) { say(null) } }
    }
}

/** The approved drawing "No passwords here" (docs/design/no-passwords.png). [strict] is false if the person only wants another way. [via] can help. */
@Composable
fun OtherWays(name: String, strict: Boolean, via: String?, says: String?, busy: Boolean, ask: () -> Unit, scan: () -> Unit, copy: () -> Unit, back: String, leave: () -> Unit) = Question("Connecting to $name…", "Other ways in", Ink.raised) {
    Drawing(322f, 104f, if (via != null) "$via stands between the phone and $name and opens the way" else "The phone and $name") { keyPhone(2f, 4f, 58f, 96f, Ink.black, .95f); dots("M76 52h30", Ink.amber, 6f, 13f); server(120f, 10f, 84f, 37f, 6f, if (via != null) Ink.green else Color(0xFF4A4D56), Ink.black); dots("M220 52h22", Ink.amber, 6f, 13f); server(254f, 24f, 58f, 25.5f, 4f, Ink.red, Ink.black) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title(if (strict) "$name takes no passwords" else "Another way into $name", size = 26.sp); Words(says ?: if (strict) "That is safer. Choose another way in. You need it only once." else "Choose one. You need it only once.", color = if (says != null) Ink.gold else Ink.soft) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (via != null) Way(true, if (busy) "One moment…" else "Ask $via", "It knows you both", ask) { Canvas(Modifier.size(42.dp)) { val u = size.width / 42; withTransform({ scale(u, u, Offset.Zero) }) { server(1f, 2f, 40f, 17.6f, 2.8f, Ink.onAmber, Ink.amber) } } }
        Way(via == null, "Scan its code", "$name shows it", scan) { CodePicture(if (via == null) Ink.onAmber else Ink.text, 38.dp) }
        Way(false, "Copy a command", "To run on $name yourself", copy) { Sign(Lines.COPY, size = 28.dp) }
    }
    Plain(back, Modifier.fillMaxWidth(), press = leave)
}
@Composable private fun Way(first: Boolean, name: String, sub: String, press: () -> Unit, picture: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).clip(RoundedCornerShape(26.dp)).background(if (first) Ink.amber else Ink.button).clickable(role = Role.Button, onClick = press).padding(18.dp, 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Box(Modifier.width(44.dp), Alignment.Center) { picture() }
        Column(Modifier.weight(1f)) { Words(name, size = 17.sp, color = if (first) Ink.onAmber else Ink.text, weight = FontWeight.SemiBold, high = 1.35f); Words(sub, size = 14.sp, color = if (first) Color(0xFF4A2A05) else Ink.quiet, high = 1.4f) }
    }

/** The approved drawing "It is in, and it knows others" (docs/design/ready.png). */
@Composable
fun ReadyScreen(name: String, others: List<Desk.Other>, add: (Desk.Other) -> Unit, visit: (Desk.Other) -> Unit, open: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Drawing(390f, 286f, "Phone and server belong together now, and more computers stand behind the server") {
            keyPhone(36f, 66f, 118f, 196f, Ink.button, 2.1f); dots("M172 164h40", Ink.amber, 6f, 13f)
            others.take(2).forEachIndexed { i, o -> val x = if (others.size == 1) 260f else 228f + i * 64f; box(x, 22f, 50f, 42f, 14f, o.to.color.ink()); dots("M${x + 25} 98V76", Color(0xFF5A5E69), 6f, 13f) }
            server(226f, 112f, 118f, 52f, 8f, Ink.green, Ink.black); drawCircle(Ink.ground, 21f, Offset(344f, 112f)); drawCircle(Ink.amber, 16f, Offset(344f, 112f)); stroke("m337 112.500 5 5 9-10", Ink.onAmber, 4f)
        }
        Column(Modifier.padding(24.dp, 6.dp, 24.dp, 0.dp), Arrangement.spacedBy(8.dp)) {
            Title("$name knows this phone now"); Words("One tap and your fingerprint, and you’re in.", color = Ink.soft)
            Column(Modifier.padding(top = 16.dp)) {
                Group(when (others.size) { 1 -> "It knows one more computer"; 2 -> "It knows two more computers"; else -> "It knows ${others.size} more computers" })
                others.forEachIndexed { i, o ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(o.to.color.ink()), Alignment.Center) { Words(o.to.name.take(1).uppercase(), size = 18.sp, color = Ink.black, weight = FontWeight.Bold, high = 1.2f) }
                        Column(Modifier.weight(1f)) { Words(o.to.name, size = 17.sp, weight = FontWeight.SemiBold, high = 1.35f); if (o.says != null) Words(o.says!!, size = 14.sp, color = Ink.red, high = 1.4f) else Words("${o.to.to.user}@${o.to.to.host}", size = 13.sp, color = Ink.quiet, mono = true) }
                        when (o.state) { Desk.Other.State.IN -> Main("Open", high = 48.dp) { visit(o) }; Desk.Other.State.BUSY -> Words("One moment…", size = 14.sp, color = Ink.quiet); else -> Push(if (o.state == Desk.Other.State.NO) "Again" else "Add", high = 48.dp) { add(o) } }
                    }
                }
            }
            Words("$name lets this phone in there. If it needs a password or a PIN for that, you’re asked here.", size = 14.sp, color = Ink.quiet)
        }
    }
    Main("Open $name", Modifier.padding(24.dp, 12.dp, 24.dp, 20.dp).fillMaxWidth(), 56.dp, open)
}
