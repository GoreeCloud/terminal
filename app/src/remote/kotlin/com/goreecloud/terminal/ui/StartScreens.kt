// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.Desk
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.ssh.Computer

/** The approved drawing "First start" (docs/design/start.png). [says] tells what came of an OpenSSH file. */
@Composable
fun StartScreen(says: String?, add: () -> Unit, bring: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f).widthIn(max = 480.dp).verticalScroll(rememberScrollState())) {
        Drawing(390f, 330f, "A phone with a prompt, and three empty places for computers") {
            box(40f, 40f, 140f, 250f, 34f, Ink.white); box(51f, 51f, 118f, 228f, 25f, Ink.button)
            stroke("m76 140 26 25-26 25", Ink.white, 14f); box(118f, 134f, 24f, 62f, 6f, Ink.amber); dots("M192 165h34", Ink.amber, 7f, 15f)
            for (y in listOf(58f, 216f)) drawRoundRect(Color(0xFF5A5E69), Offset(246f, y), Size(108f, 56f), CornerRadius(18f), Stroke(4f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 11f))))
            box(244f, 134f, 112f, 62f, 19f, Ink.amber); dash(300f, 150f, 300f, 180f, Ink.onAmber, 8f); dash(285f, 165f, 315f, 165f, Ink.onAmber, 8f)
        }
        Column(Modifier.padding(24.dp, 14.dp, 24.dp, 0.dp), Arrangement.spacedBy(10.dp)) { Title("Which computer first?"); Words(says ?: "All you need is its address and your user name. Everything else can wait.", color = if (says != null) Ink.gold else Ink.soft) }
    }
    Column(Modifier.widthIn(max = 480.dp).padding(24.dp, 12.dp, 24.dp, 20.dp), Arrangement.spacedBy(6.dp)) { Main("Add a computer", Modifier.fillMaxWidth(), 56.dp, add); Plain("Bring them from an OpenSSH file", Modifier.fillMaxWidth(), press = bring) }
}

/** The approved drawing "Add a computer, simpler" (docs/design/add.png). With [old], it changes one that is saved, and shows everything at once. [save] is only called with something that can work. */
@Composable
fun AddScreen(old: Saved?, color: Saved.Color, key: String, back: () -> Unit, keys: () -> Unit, scan: () -> Unit, bring: () -> Unit, save: (Saved) -> Unit) {
    var host by remember { mutableStateOf(old?.to?.host ?: "") }; var user by remember { mutableStateOf(old?.to?.user ?: "") }; var port by remember { mutableStateOf(old?.to?.port?.toString() ?: "22") }
    var name by remember { mutableStateOf(old?.name ?: "") }; var named by remember { mutableStateOf(old != null) }; var paint by remember { mutableStateOf(old?.color ?: color) }; var tried by remember { mutableStateOf(false) }; var left by remember { mutableStateOf("") }; var more by remember { mutableStateOf(old != null) }
    fun ok(h: String, p: String, u: String) = try { Computer(h.trim(), p.trim().toIntOrNull() ?: 0, u.trim()); true } catch (e: IllegalArgumentException) { false }
    val badHost = !ok(host, "22", "a"); val badUser = !ok("a", "22", user); val badPort = !ok("a", port, "a")
    fun done() { tried = true; if (badPort || name.isBlank() && !badHost) more = true; if (!badHost && !badUser && !badPort && name.isNotBlank()) save((old ?: Saved(0, name, Computer("a", 1, "a"))).copy(name = name.trim().take(60), to = Computer(host.trim(), port.trim().toInt(), user.trim()), color = paint)) }
    Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(12.dp, 8.dp, 12.dp, 0.dp)) { Round(Lines.BACK, "Back", press = back) }
            Column(Modifier.padding(24.dp, 10.dp, 24.dp, 0.dp), Arrangement.spacedBy(18.dp)) {
                Title(old?.name ?: "New computer")
                if (old == null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Ink.amber).clickable(role = Role.Button, onClick = scan).padding(18.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(92.dp).clip(RoundedCornerShape(20.dp)).background(Ink.onAmber), Alignment.Center) { CodePicture(Ink.amber, 70.dp) }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Words("Scan its code", size = 20.sp, color = Ink.onAmber, weight = FontWeight.Bold, high = 1.25f); Words("The computer shows it. You type nothing.", size = 15.sp, color = Ink.onAmber, high = 1.4f) }
                }
            }
            Column(Modifier.padding(24.dp, if (old == null) 26.dp else 22.dp, 24.dp, 0.dp), Arrangement.spacedBy(16.dp)) {
                val next = KeyboardOptions(KeyboardCapitalization.None, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
                if (old == null) Group("Or type two things")
                if (left.isNotEmpty()) Words("Left out, because Terminal Remote does not know it yet: $left", size = 15.sp, color = Ink.gold)
                Field("Address", host, wrong = "This is not an address".takeIf { tried && badHost }, keys = next) { v ->
                    // Something longer that came at once was pasted. A whole line such as "ssh sam@home.example" fills both places.
                    val whole = if (v.length > host.length + 3 && (' ' in v.trim() || '@' in v || "://" in v)) Desk.address(v) else null
                    if (whole != null) { host = whole.first.first; if (whole.first.second.isNotEmpty()) user = whole.first.second; port = whole.first.third.toString(); left = whole.second } else { host = v; left = "" }
                    if (!named) name = if (ok(host, "22", "a")) Desk.nameOf(host.trim()) else ""
                }
                Field("User name", user, wrong = "This is not a user name".takeIf { tried && badUser }, keys = next.copy(keyboardType = KeyboardType.Ascii, imeAction = if (more) ImeAction.Next else ImeAction.Go), done = { if (!more) done() }) { user = it }
                if (!more) Item("Name, color and port", listOf(name, paint.name.lowercase(), port).filter { it.isNotBlank() }.joinToString(), last = true) { more = true }
                else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Field("What you call it", name, Modifier.weight(1f), "It needs a name".takeIf { tried && name.isBlank() }, mono = false, keys = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next)) { name = it.take(60); named = name.isNotEmpty() }
                        Field("Port", port, Modifier.width(96.dp), "1 to 65535".takeIf { tried && badPort }, keys = next.copy(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), done = ::done) { port = it.filter(Char::isDigit).take(5) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Words("Color", size = 14.sp, color = Ink.quiet, high = 1.4f); Paints(paint) { paint = it } }
                }
                if (old != null) Item("Key", key, last = true, press = keys)
            }
        }
        if (old != null) Main("Save", Modifier.padding(24.dp, 12.dp, 24.dp, 16.dp).fillMaxWidth(), 56.dp, ::done)
        else Column(Modifier.padding(24.dp, 12.dp, 24.dp, 8.dp), Arrangement.spacedBy(4.dp)) { Push("Connect", Modifier.fillMaxWidth(), high = 56.dp, press = ::done); Plain("Bring them from an OpenSSH file", Modifier.fillMaxWidth(), press = bring) }
    }
}
@Composable
private fun Paints(now: Saved.Color, choose: (Saved.Color) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    // Always one row. On a narrow screen, each gives up the same little bit.
    for (c in Saved.Color.entries) Box(Modifier.weight(1f, fill = false).size(56.dp).then(if (c == now) Modifier.border(3.dp, Ink.amber, RoundedCornerShape(21.dp)) else Modifier).clip(RoundedCornerShape(21.dp)).selectable(c == now, role = Role.RadioButton) { choose(c) }.semantics { contentDescription = c.name.lowercase().replaceFirstChar(Char::uppercaseChar) }, Alignment.Center) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(c.ink()), Alignment.Center) { if (c == now) Sign("m6 12.500 4 4 8-9", Ink.black, 22.dp, 2.6f) }
    }
}
