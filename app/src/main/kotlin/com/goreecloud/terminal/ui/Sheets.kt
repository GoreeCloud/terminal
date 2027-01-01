// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.Line

/** A question that stands over a session that is just starting. Only its answers lead on. */
@Composable
internal fun Question(under: String, title: String, ground: Color, inner: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(Ink.ground)) {
    Words(under, Modifier.safeDrawingPadding().padding(16.dp, 16.dp), 13.sp, Color(0xFF4F525A), mono = true)
    Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(10.dp).clip(RoundedCornerShape(36.dp)).background(ground).semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(24.dp, 26.dp, 24.dp, 14.dp), Arrangement.spacedBy(16.dp)) { inner() }
}

/** The approved drawing "First connection" (docs/design/first-connection.png). */
@Composable
fun FirstConnection(name: String, key: HostKey, copy: (String) -> Unit, yes: () -> Unit, no: () -> Unit) = Question("Connecting to $name…", "First connection", Ink.raised) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Title("Is this really $name?", size = 26.sp); Words("This phone has never met it. It shows this picture and code. Compare them once, then I remember them.", color = Ink.soft) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Dots(key.picture); Words(key.groups, size = 15.sp, weight = FontWeight.SemiBold, high = 1.6f, mono = true) }
    val command = "ssh-keygen -lvf /etc/ssh/ssh_host_${kind(key)}_key.pub"
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF3A3D45)))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Words("See it on the computer itself with", size = 14.sp, color = Ink.quiet, high = 1.4f); Words(command, size = 12.5.sp, mono = true) }
        Round(Lines.COPY, "Copy the command", Color(0xFF3A3D45)) { copy(command) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Main("It matches, connect", Modifier.fillMaxWidth(), 56.dp, yes); Plain("Don’t connect", Modifier.fillMaxWidth(), press = no) }
}
private fun kind(k: HostKey) = when { "ed25519" in k.type -> "ed25519"; "ecdsa" in k.type -> "ecdsa"; else -> "rsa" }

/** The picture of a server's key. How large a dot is says how often that place was visited. */
@Composable
private fun Dots(picture: List<Int>) = Drawing(308f, 164f, "Picture made from the code. Read the code below instead") {
    picture.forEachIndexed { i, n -> drawCircle(if (n > 0) Ink.amber else Ink.off, if (n == 0) 2f else minOf(8.2f, 3.4f + n * 1.1f), Offset(10f + i % 17 * 18, 10f + i / 17 * 18)) }
}

/** The approved drawing "Changed computer" (docs/design/changed-computer.png). [now] is empty if the computer shows no key at all. */
@Composable
fun ChangedComputer(name: String, since: String?, before: HostKey, now: HostKey?, no: () -> Unit, again: () -> Unit) = Question("Connecting to $name…", "Changed computer", Ink.alarm) {
    Drawing(322f, 118f, "The connection is cut before the server") {
        phone(4f, 8f, 58f, 102f, Ink.black); dots("M74 59h62", Ink.amber, 6f, 13f); stroke("m150 42 34 34M184 42l-34 34", Color(0xFFFF8A7D), 10f); dots("M200 59h26", Color(0xFF7E4A4F), 6f, 13f); server(238f, 18f, 80f, 37f, 8f, Ink.red, Ink.alarm)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Title("Stopped. This is not the $name you know", size = 26.sp)
        Words("Its code has changed" + (since?.let { " since $it" } ?: "") + ". Someone may be pretending to be it. It can also mean that the server was set up again.", color = Ink.alarmText)
        Words("Nothing was sent, and your key was not used.", color = Ink.alarmText)
    }
    // As wide as the word needs, also when a person has made all text larger.
    val wide = with(LocalDensity.current) { 62.sp.toDp() }
    Column { for ((label, k) in listOf("Known" to before, "Now" to now)) Row { Words(label, Modifier.width(wide), 13.sp, Ink.red, high = 1.6f); Words(k?.groups?.take(24)?.plus("…") ?: "shows none", size = 13.sp, color = Ink.alarmText, high = 1.6f, mono = k != null) } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Push("Don’t connect", Modifier.fillMaxWidth(), Ink.alarmButton, Ink.onAlarm, 56.dp, no); Plain("I set it up again", Modifier.fillMaxWidth(), Color(0xFFFFE4E1), again) }
}

/** The lower part of the approved drawing "Lost connection" (docs/design/lost-connection.png). It takes the place of the key row. [kept] is false if the server does not keep the session. */
@Composable
fun LostConnection(kept: Boolean, next: Int?, retry: () -> Unit, close: () -> Unit) = NoLine(
    if (kept) "Your work goes on" else "The signal is gone",
    if (kept) "The server keeps your session. You come back to this exact place as soon as there is a signal." else "This server can’t keep a session, so what was running there has probably stopped. The text above stays.",
    { DotsFall(kept) }, "Try now", retry, "Close", close, when (next) { null -> "Waiting for a signal"; 0 -> "Trying now"; 1 -> "Next try in 1 second"; else -> "Next try in $next seconds" })

/** It never came to a session. The same picture as for a lost line, with the reason in words. [keys] leads to the key of this phone. */
@Composable
fun NotConnected(name: String, host: String, port: Int, why: Line.Why, retry: () -> Unit, keys: () -> Unit, allow: () -> Unit, close: () -> Unit) {
    val (title, words) = when (why) {
        Line.Why.NAME -> "Nobody knows this name" to "$host can’t be found. Check the address, and whether your private network is on."
        Line.Why.REFUSED -> "$name lets nobody in" to "The computer is there, but nothing listens on port $port. SSH may be switched off."
        Line.Why.TIME -> "$name does not answer" to "It may be switched off, or your private network may be."
        Line.Why.NO_NETWORK -> "There is no way there" to "This phone has no network that leads to $name."
        Line.Why.KEY_NOT_ALLOWED -> "$name does not know this phone yet" to "Add the key of this phone to it once. Under Keys, there is a command that does it."
        Line.Why.SAID_NO -> "The key was not used" to "You did not agree, so nothing was signed."
        Line.Why.NEAR -> "Android blocks the way" to "$name is in your own network. Android keeps apps out of there until you allow it."
        Line.Why.OTHER -> "It did not work" to "If $name said why, it stands above."
    }
    val key = why == Line.Why.KEY_NOT_ALLOWED
    NoLine(title, words, { Drawing(342f, 120f, "No line to the server") { phone(4f, 8f, 60f, 104f, Ink.button); dots("M78 60h44", Ink.amber, 6f, 13f); dots("M180 60h42", Color(0xFF4A4D56), 6f, 13f); server(236f, 18f, 86f, 38f, 8f, Color(0xFF8F939D), Ink.black) } },
        if (why == Line.Why.NEAR) "Allow it" else "Try now", if (why == Line.Why.NEAR) allow else retry, if (key) "Keys" else "Close", if (key) keys else close, null)
}
@Composable
private fun NoLine(title: String, words: String, picture: @Composable () -> Unit, first: String, one: () -> Unit, second: String, two: () -> Unit, foot: String?) = Column(Modifier.fillMaxWidth().background(Ink.ground).padding(24.dp, 0.dp, 24.dp, 20.dp), Arrangement.spacedBy(16.dp)) {
    picture()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title(title, size = 24.sp); Words(words, color = Ink.soft) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Main(first, Modifier.weight(1f), press = one); Push(second, Modifier.width(112.dp), press = two) }
    if (foot != null) Words(foot, Modifier.fillMaxWidth(), 14.sp, Ink.quiet, high = 1.4f, align = TextAlign.Center)
}

/** What is wrong in a file, before it is saved. The approved drawing "Mistake" (docs/design/mistake.png). [old] and [new] show the line before and after. */
@Composable
fun MistakeSheet(title: String, words: String, old: String?, new: String?, fix: (() -> Unit)?, edit: () -> Unit, anyway: () -> Unit) = Below("Mistake") {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Title(title, size = 26.sp); Words(words, color = Ink.soft) }
    if (old != null && new != null) Column(Modifier.horizontalScroll(rememberScrollState())) { Words("-$old", size = 14.sp, color = Ink.red, high = 1.7f, mono = true); Words("+$new", size = 14.sp, color = Ink.green, high = 1.7f, mono = true) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (fix != null) Main("Fix it and save", Modifier.fillMaxWidth(), 56.dp, fix) else Main("Keep editing", Modifier.fillMaxWidth(), 56.dp, edit)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (fix != null) Push("Keep editing", Modifier.weight(1f), Ink.sheet, high = 50.dp, press = edit); Push("Save anyway", Modifier.weight(1f), Ink.sheet, high = 50.dp, press = anyway) }
    }
}

/** Someone else has changed the file. The approved drawing "Clash" (docs/design/clash.png). Without [both], the two changes are at the same place. */
@Composable
fun ClashSheet(where: String, time: String?, theirs: Pair<Int, String>, mine: Pair<Int, String>, both: (() -> Unit)?, onlyMine: () -> Unit, onlyTheirs: () -> Unit) = Below("Changed by someone else") {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title("This file has changed on $where", size = 26.sp)
        Words("It was saved there${time?.let { " at $it" } ?: ""}, while you were editing. Nothing is overwritten." + if (both == null) " Both changes are at the same place, so only one can stay." else "", color = Ink.soft)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for ((label, l, c) in listOf(Triple("There now", theirs, Ink.blue), Triple("Yours", mine, Ink.gold))) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Words("$label, line ${l.first}", size = 14.sp, color = Ink.quiet, high = 1.4f); Words(l.second.trim().take(200).ifEmpty { "nothing" }, size = 14.sp, color = c, high = 1.6f, mono = l.second.isNotBlank()) } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (both != null) Main("Keep both changes", Modifier.fillMaxWidth(), 56.dp, both)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Push("Only mine", Modifier.weight(1f), Ink.sheet, high = 50.dp, press = onlyMine); Push("Only theirs", Modifier.weight(1f), Ink.sheet, high = 50.dp, press = onlyTheirs) }
    }
}
/** A question over the editor. What lies behind it can be seen but not touched. */
@Composable
private fun Below(title: String, inner: @Composable () -> Unit) = Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }) {
    Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(10.dp).widthIn(max = 560.dp).clip(RoundedCornerShape(36.dp)).background(Ink.raised).semantics { paneTitle = title }.verticalScroll(rememberScrollState()).padding(24.dp, 26.dp, 24.dp, 18.dp), Arrangement.spacedBy(16.dp)) { inner() }
}
