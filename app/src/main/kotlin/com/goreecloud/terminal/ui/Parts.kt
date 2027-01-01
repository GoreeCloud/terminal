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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.R
import com.goreecloud.terminal.data.Saved

/** Android offers what is typed in a field to the password manager of the phone, and that one asks whether it may keep it. A password here is used once and forgotten, so no field of this app is offered. */
internal fun SemanticsPropertyReceiver.keptOut() { contentDataType = ContentDataType.None }

/** The colors of the approved drawings. */
internal object Ink {
    val ground = Color(0xFF121316); val raised = Color(0xFF25272C); val button = Color(0xFF34363D); val line = Color(0xFF2A2C32); val off = Color(0xFF43464F)
    val text = Color(0xFFF1F2F5); val soft = Color(0xFFCCD0D8); val quiet = Color(0xFFB9BDC6); val faint = Color(0xFF8F939D)
    val amber = Color(0xFFFFB454); val onAmber = Color(0xFF2B1600); val gold = Color(0xFFFFC67D)
    val green = Color(0xFFA9DDB9); val red = Color(0xFFFFB4AB); val blue = Color(0xFFB9CDF5); val white = Color(0xFFF5F6F8); val black = Color(0xFF16171B)
    val field = Color(0xFF1F2126); val sheet = Color(0xFF3A3D45); val dim = Color(0xFF6E727C)
    val alarm = Color(0xFF33161C); val alarmText = Color(0xFFF0CFCB); val alarmButton = Color(0xFFFFDAD5); val onAlarm = Color(0xFF4A0F0A)
}
internal fun Saved.Color.ink() = when (this) { Saved.Color.GREEN -> Ink.green; Saved.Color.RED -> Ink.red; Saved.Color.BLUE -> Ink.blue; Saved.Color.YELLOW -> Color(0xFFF2DC8C); Saved.Color.VIOLET -> Color(0xFFD8C2F3); Saved.Color.GREY -> Color(0xFFC9CED9) }
internal val Mono = FontFamily(Font(R.font.jetbrains_mono_regular), Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold))

internal object Lines {
    const val BACK = "m15 5-7 7 7 7"; const val NEXT = "m9 6 6 6-6 6"; const val MENU = "M4 7h16M4 12h10M4 17h16"
    const val COPY = "M12 9h5a3 3 0 0 1 3 3v5a3 3 0 0 1-3 3h-5a3 3 0 0 1-3-3v-5a3 3 0 0 1 3-3zM15 5.500A2.500 2.500 0 0 0 12.500 4h-6A2.500 2.500 0 0 0 4 6.500v6A2.500 2.500 0 0 0 5.500 15"
    const val SETTINGS = "M4 7h9M19 7h1M4 17h1M11 17h9M18.600 7a2.600 2.600 0 1 1-5.200 0 2.600 2.600 0 1 1 5.200 0M10.600 17a2.600 2.600 0 1 1-5.200 0 2.600 2.600 0 1 1 5.200 0"
    const val FIND = "M17 11a6 6 0 1 1-12 0 6 6 0 1 1 12 0M16 16l4 4"; const val CLOSE = "M7 7l10 10M17 7 7 17"; const val DONE = "m5 12.500 4.500 4.500L19 7.500"; const val PLUS = "M12 5v14M5 12h14"
    const val LESS_IN = "M20 5v14M15 12H4m4-4-4 4 4 4"; const val MORE_IN = "M4 5v14M9 12h11m-4-4 4 4-4 4"; const val UNDO = "M8 5 4 9l4 4M4 9h10a5.500 5.500 0 0 1 0 11h-3"; const val AGAIN = "m16 5 4 4-4 4M20 9H10a5.500 5.500 0 0 0 0 11h3"
    const val MORE = "M12 5.500v.1M12 12v.1M12 18.500v.1"
}

@Composable internal fun Words(text: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp, color: Color = Ink.text, weight: FontWeight = FontWeight.Normal, high: Float = 1.5f, mono: Boolean = false, tight: Boolean = false, align: TextAlign = TextAlign.Start) =
    BasicText(text, modifier, TextStyle(color, size, weight, fontFamily = if (mono) Mono else null, lineHeight = high.em, letterSpacing = if (tight) (-0.015).em else 0.em, textAlign = align, lineBreak = if (tight) LineBreak.Heading else LineBreak.Paragraph))

@Composable internal fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 32.sp) = Words(text, modifier.semantics { heading() }, size, weight = FontWeight.Bold, high = 1.18f, tight = true)
@Composable internal fun Group(text: String) = Words(text, Modifier.semantics { heading() }, 14.sp, Ink.gold, FontWeight.SemiBold, 1.4f)

/** A sign made of lines, from the same path as in the drawing. Whoever uses it says what it means. */
@Composable internal fun Sign(path: String, color: Color = Ink.text, size: Dp = 22.dp, width: Float = 1.8f) {
    val p = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(Modifier.size(size)) { scale(this.size.width / 24, Offset.Zero) { drawPath(p, color, style = Stroke(if (path == Lines.MORE) 3.4f else width, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}
@Composable internal fun Round(sign: String, says: String, ground: Color = Ink.raised, size: Dp = 48.dp, ink: Color = Ink.text, press: () -> Unit) =
    Box(Modifier.size(size).clip(CircleShape).background(ground).clickable(role = Role.Button, onClick = press).semantics { contentDescription = says }, Alignment.Center) { Sign(sign, ink) }

@Composable internal fun Push(text: String, modifier: Modifier = Modifier, ground: Color = Ink.button, ink: Color = Ink.text, high: Dp = 54.dp, press: () -> Unit) =
    Box(modifier.heightIn(min = high).clip(RoundedCornerShape(high / 2)).background(ground).clickable(role = Role.Button, onClick = press).padding(horizontal = 20.dp, vertical = 8.dp), Alignment.Center) { Words(text, color = ink, weight = FontWeight.SemiBold, high = 1.3f, align = TextAlign.Center) }
@Composable internal fun Main(text: String, modifier: Modifier = Modifier, high: Dp = 54.dp, press: () -> Unit) = Push(text, modifier, Ink.amber, Ink.onAmber, high, press)
/** A choice without a ground of its own. */
@Composable internal fun Plain(text: String, modifier: Modifier = Modifier, ink: Color = Ink.text, press: () -> Unit) =
    Box(modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClick = press).padding(horizontal = 12.dp), Alignment.Center) { Words(text, color = ink, weight = FontWeight.SemiBold, high = 1.3f, align = TextAlign.Center) }

/** One line of a list: a name, what it is set to, and what a tap does. Without [press], it only tells. */
@Composable internal fun Item(name: String, value: String, mono: Boolean = false, color: Color = Ink.quiet, last: Boolean = false, press: (() -> Unit)?) = Under(last) {
    Row((if (press != null) Modifier.clickable(role = Role.Button, onClick = press) else Modifier).fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Words(name, weight = FontWeight.Medium, high = 1.35f); Words(value, size = if (mono) 13.sp else 14.sp, color = color, high = 1.4f, mono = mono) }
        if (press != null) Sign(Lines.NEXT, Ink.faint, 18.dp, 2.4f)
    }
}
@Composable internal fun Choice(name: String, value: String, on: Boolean, last: Boolean = false, change: (Boolean) -> Unit) = Under(last) {
    Row(Modifier.toggleable(on, role = Role.Switch, onValueChange = change).fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Words(name, weight = FontWeight.Medium, high = 1.35f); Words(value, size = 14.sp, color = Ink.quiet, high = 1.4f) }
        Box(Modifier.size(52.dp, 32.dp).clip(CircleShape).background(if (on) Ink.amber else Ink.off)) { Box(Modifier.offset(if (on) 24.dp else 4.dp, 4.dp).size(24.dp).clip(CircleShape).background(if (on) Ink.onAmber else Color(0xFFC9CED9))) }
    }
}
@Composable private fun Under(last: Boolean, inner: @Composable () -> Unit) = Column { inner(); if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line)) }

/** A place to write one line. [wrong] says what is not right with it and takes the place of the name. */
@Composable internal fun Field(name: String, value: String, modifier: Modifier = Modifier, wrong: String? = null, mono: Boolean = true, keys: KeyboardOptions = KeyboardOptions.Default, done: () -> Unit = {}, change: (String) -> Unit) {
    var here by remember { mutableStateOf(false) }
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Words(wrong ?: name, size = 14.sp, color = if (wrong != null) Ink.red else Ink.quiet, high = 1.4f)
        BasicTextField(value, { v -> change(v.replace("\n", "")) }, Modifier.fillMaxWidth().onFocusChanged { here = it.isFocused }.semantics(mergeDescendants = true) { contentDescription = if (wrong != null) "$name. $wrong" else name; keptOut() },
            textStyle = TextStyle(Ink.text, if (mono) 16.sp else 17.sp, fontFamily = if (mono) Mono else null), singleLine = true, keyboardOptions = keys.copy(autoCorrectEnabled = false), keyboardActions = KeyboardActions { done() }, cursorBrush = SolidColor(Ink.amber),
            decorationBox = { inner -> Box(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp)).background(Ink.field).border(2.dp, if (here) Ink.amber else if (wrong != null) Ink.red else Color.Transparent, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 8.dp), Alignment.CenterStart) { inner() } })
    }
}

/** A drawing on a grid of [w] by [h], as large as there is room. */
@Composable internal fun Drawing(w: Float, h: Float, says: String?, modifier: Modifier = Modifier, draw: DrawScope.() -> Unit) =
    Canvas(modifier.fillMaxWidth().aspectRatio(w / h).then(if (says != null) Modifier.semantics { contentDescription = says } else Modifier)) { scale(size.width / w, Offset.Zero) { draw() } }

internal fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) = drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))
internal fun DrawScope.dash(x1: Float, y1: Float, x2: Float, y2: Float, c: Color, width: Float) = drawLine(c, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)
internal fun DrawScope.dots(path: String, c: Color, width: Float, step: Float) = drawPath(PathParser().parsePathString(path).toPath(), c, style = Stroke(width, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, step))))
internal fun DrawScope.stroke(path: String, c: Color, width: Float) = drawPath(PathParser().parsePathString(path).toPath(), c, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
/** Two parts of a server, one above the other. [k] makes them smaller, [second] is how long the lower line is. */
internal fun DrawScope.server(x: Float, y: Float, w: Float, h: Float, gap: Float, c: Color, ink: Color, second: Float = 1f) {
    for (i in 0..1) { val top = y + i * (h + gap); val mid = top + h / 2; val from = x + w * .42f; box(x, top, w, h, h * .35f, c); drawCircle(ink, h * .135f, Offset(x + w * .2f, mid)); dash(from, mid, from + w * .37f * if (i == 1) second else 1f, mid, ink, h * .165f) }
}
/** The phone with the prompt of the icon. */
internal fun DrawScope.phone(x: Float, y: Float, w: Float, h: Float, inside: Color) {
    val e = w * .1f; box(x, y, w, h, w * .28f, Ink.white); box(x + e, y + e, w - 2 * e, h - 2 * e, w * .19f, inside)
    val m = y + h / 2; stroke("M${x + w * .31f} ${m - w * .19f}l${w * .17f} ${w * .19f}-${w * .17f} ${w * .19f}", Ink.white, w * .086f); box(x + w * .57f, m - w * .22f, w * .155f, w * .44f, w * .043f, Ink.amber)
}
