// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.ssh.DeviceKey

/** The approved drawing "Computer" (docs/design/computer.png). [state] says in words whether it answers, and [good] colors it.
 * The three dots of the drawing come when there is something behind them. "Files" was added, because the drawings show no other way to them. */
@Composable
fun ComputerScreen(
    c: Saved, state: String, good: Boolean, key: String, recognized: String, back: () -> Unit, connect: () -> Unit, address: () -> Unit, keys: () -> Unit, files: () -> Unit,
    change: (Saved) -> Unit, forgetSays: String = "Forget this computer", forget: () -> Unit,
) = Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp), Arrangement.SpaceBetween) { Round(Lines.BACK, "Back", press = back) }
        Row(Modifier.padding(24.dp, 14.dp, 24.dp, 0.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(Modifier.size(84.dp)) { Drawing(84f, 84f, null) { server(2f, 8f, 80f, 31f, 6f, c.color.ink(), Ink.black) } }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Title(c.name, size = 28.sp); Words(state, size = 15.sp, color = if (good) Ink.green else Ink.gold, high = 1.4f) }
        }
        Main("Connect", Modifier.padding(24.dp, 20.dp, 24.dp, 0.dp).fillMaxWidth(), press = connect)
        Column(Modifier.padding(24.dp, 22.dp, 24.dp, 0.dp)) {
            Group("Connection")
            Item("Address", "${c.to.user}@${c.to.host}, port ${c.to.port}", mono = true, press = address)
            Item("Key", key, press = keys)
            Item("Files", "Open, change and save them", press = files)
            Item("Goes through", "Nothing, connects directly", last = true, press = null)
            Spacer(Modifier.height(14.dp))
            Group("While you work")
            Choice("Keep my work alive", "Programs go on when the signal drops", c.keepAlive) { change(c.copy(keepAlive = it)) }
            Choice("This is production", "Always asks before a risky command", c.production) { change(c.copy(production = it)) }
            Item("How I recognize it", recognized, last = true, press = null)
        }
    }
    Plain(forgetSays, Modifier.padding(12.dp, 6.dp, 24.dp, 20.dp), Ink.red, forget)
}

/** The approved drawing "Keys" (docs/design/keys.png). [others] are keys that came from elsewhere, by name. [says] takes the place of where the key lies, after something was done. */
@Composable
fun KeysScreen(kept: DeviceKey.Protection, opens: List<Saved>, ask: Boolean, others: List<String>, back: () -> Unit, add: () -> Unit, copy: () -> Unit, change: (Boolean) -> Unit, open: (String) -> Unit = {}, make: (() -> Unit)? = null, says: String? = null, askSays: String = "Each time the key is used") =
    Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(12.dp, 8.dp, 12.dp, 0.dp)) { Round(Lines.BACK, "Back", press = back) }
            Title("Keys", modifier = Modifier.padding(24.dp, 10.dp, 24.dp, 0.dp))
            KeyPicture(opens)
            Column(Modifier.padding(24.dp, 14.dp, 24.dp, 0.dp), Arrangement.spacedBy(6.dp)) {
                Title("This phone", size = 21.sp); Words(says ?: where(kept), size = 15.sp, color = if (says != null) Ink.gold else Ink.soft)
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) { Main("Add to a computer", Modifier.weight(1f), 52.dp, add); Round(Lines.COPY, "Copy the public half", Ink.button, 52.dp, press = copy) }
            }
            Column(Modifier.padding(24.dp, 18.dp, 24.dp, 0.dp)) {
                Choice("Ask for my fingerprint", askSays, ask, last = others.isEmpty(), change = change)
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp)); Group("Brought from elsewhere")
                    others.forEachIndexed { i, n -> Item(n, "Weaker, because copies may exist", color = Ink.gold, last = i == others.lastIndex) { open(n) } }
                }
            }
        }
        if (make != null) Push("New key", Modifier.padding(24.dp, 12.dp, 24.dp, 16.dp).fillMaxWidth(), high = 52.dp, press = make)
    }

/** Says where the key really lies on this phone. A promise that a phone can't keep would be worse than none. */
internal fun where(p: DeviceKey.Protection) = when (p) {
    DeviceKey.Protection.OWN_CHIP -> "Kept in a security chip of its own. Nobody can copy it, not even this app."
    DeviceKey.Protection.HARDWARE -> "Kept in the protected part of the processor. Nobody can copy it, not even this app."
    DeviceKey.Protection.SOFTWARE -> "Kept by Android, but this device has no protected place for it. Someone who breaks into Android could copy it."
}

/** The phone holds the key, and dotted lines lead to at most three computers. */
@Composable
private fun KeyPicture(opens: List<Saved>) {
    val shown = opens.take(3); val names = shown.joinToString { it.name }
    val at = when (shown.size) { 0 -> emptyList(); 1 -> listOf(98f); 2 -> listOf(58f, 138f); else -> listOf(36f, 98f, 160f) }
    Box(Modifier.fillMaxWidth()) {
        Drawing(390f, 196f, if (shown.isEmpty()) "The key of this phone. It opens nothing yet" else "The key of this phone opens $names" + if (opens.size > 3) " and ${opens.size - 3} more" else "") {
            box(24f, 16f, 104f, 164f, 26f, Ink.white); box(32f, 24f, 88f, 148f, 19f, Ink.button)
            stroke("M93 76a17 17 0 1 1-34 0 17 17 0 1 1 34 0M76 94v40M76 114h13M76 129h9", Ink.amber, 10f)
            for (y in at) dots(if (y == 98f) "M134 98h102" else if (y < 98f) "M134 98h36q22 0 22-22V${y + 22}q0-22 22-22h22" else "M134 98h36q22 0 22 22V${y - 22}q0 22 22 22h22", Ink.amber, 5f, 12f)
            shown.forEachIndexed { i, c -> box(246f, at[i] - 22, 44f, 44f, 14f, c.color.ink()) }
        }
        shown.forEachIndexed { i, c ->
            // Compose text over the drawing, so that it stays sharp and follows the person's text size.
            Layer(246f, at[i] - 22, 44f, 44f) { BasicText(c.name.take(1).uppercase(), style = TextStyle(Ink.black, 18.sp, FontWeight.Bold)) }
            Layer(298f, at[i] - 22, 84f, 44f, Alignment.CenterStart) { BasicText(c.name, style = TextStyle(Ink.soft, 14.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
        }
    }
}
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Layer(x: Float, y: Float, w: Float, h: Float, at: Alignment = Alignment.Center, inner: @Composable () -> Unit) =
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize()) { val k = maxWidth / 390; Box(Modifier.padding(start = k * x, top = k * y).size(k * w, k * h), at) { inner() } }
