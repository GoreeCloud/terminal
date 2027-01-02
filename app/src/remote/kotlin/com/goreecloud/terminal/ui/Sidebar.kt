// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.data.Saved

internal fun Saved.Color.ink() = when (this) { Saved.Color.GREEN -> Ink.green; Saved.Color.RED -> Ink.red; Saved.Color.BLUE -> Ink.blue; Saved.Color.YELLOW -> Color(0xFFF2DC8C); Saved.Color.VIOLET -> Color(0xFFD8C2F3); Saved.Color.GREY -> Color(0xFFC9CED9) }

/** One line of the sidebar: an open session or a computer. [says] stands below the name. A tap goes there at once, and holding it shows its settings. */
class Entry(val computer: Saved, val says: String, val here: Boolean = false, val hold: (() -> Unit)? = null, val press: () -> Unit)

/** The approved drawing "Sidebar" (docs/design/sidebar.png). It lies over the session, and a tap beside it closes it. Without a session there is nothing to
 * close, so [close] is null and it takes the whole width. [settings] is null until there are any. */
@Composable
fun Sidebar(open: List<Entry>, computers: List<Entry>, close: (() -> Unit)?, new: () -> Unit, settings: (() -> Unit)? = null) = Box(Modifier.fillMaxSize().then(if (close == null) Modifier.background(Ink.ground) else Modifier)) {
    if (close != null) BackHandler(onBack = close)
    if (close != null) Box(Modifier.fillMaxSize().background(Color(0x73000000)).pointerInput(close) { detectTapGestures { close() } }.semantics { contentDescription = "Close the list"; onClick { close(); true } })
    Column(
        Modifier.safeDrawingPadding().padding(10.dp, 8.dp, 10.dp, 10.dp).then(if (close == null) Modifier.widthIn(max = 560.dp).fillMaxWidth() else Modifier.widthIn(max = 318.dp)).fillMaxHeight().clip(RoundedCornerShape(36.dp)).background(Color(0xFF282A30))
            .pointerInput(Unit) { detectTapGestures {} }.semantics { paneTitle = "Sessions and computers" }.padding(14.dp, 22.dp, 14.dp, 14.dp), Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(40.dp)) { Drawing(108f, 108f, null) { box(0f, 0f, 108f, 108f, 26f, Ink.amber); stroke("M20 47 39 66 20 85", Ink.button, 12f); box(61f, 49f, 16f, 40f, 5f, Color.White); stroke("M57 35.5A14 14 0 0 1 81 35.5M48 27.5A26 26 0 0 1 90 27.5", Color.White, 6.5f) } }
            Title("Terminal Remote", size = 22.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(20.dp)) { if (open.isNotEmpty()) Part("Open now", open); if (computers.isNotEmpty()) Part("Computers", computers) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Main("New session", Modifier.weight(1f), 52.dp, new); if (settings != null) Round(Lines.SETTINGS, "Settings", Ink.off, 52.dp, press = settings) }
    }
}
@Composable
private fun Part(title: String, entries: List<Entry>) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Words(title, Modifier.padding(10.dp, 0.dp, 10.dp, 6.dp), 13.sp, Color(0xFFBFC3CC), FontWeight.SemiBold, 1.4f)
    for (e in entries) Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(20.dp)).background(if (e.here) Color(0xFF484B54) else Color.Transparent).combinedClickable(role = Role.Button, onLongClickLabel = "Show its settings", onLongClick = e.hold, onClick = e.press).semantics { selected = e.here }.padding(12.dp, 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(e.computer.color.ink()), Alignment.Center) { Words(e.computer.name.take(1).uppercase(), size = 15.sp, color = Ink.black, weight = FontWeight.Bold, high = 1.2f) }
        Column(Modifier.weight(1f)) { Words(e.computer.name, size = 15.sp, weight = FontWeight.SemiBold, high = 1.35f); Words(e.says, size = 13.sp, color = Color(0xFFBFC3CC), high = 1.35f) }
    }
}
