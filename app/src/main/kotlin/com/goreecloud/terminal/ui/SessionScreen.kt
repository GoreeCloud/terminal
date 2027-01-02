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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.engine.Session

/**
 * The approved drawing "Session" (docs/design/session.png). While the line is gone, [below] takes the place of the keys. So it is while text is
 * picked or found, and then [head] takes the place of the name. [chip] stands before the name and [ring] around it, to show where the commands go. [note] stands above the keys, and [over] lies over everything but the name.
 */
@Composable
fun SessionScreen(name: String, state: String, session: Session?, menu: () -> Unit = {}, options: () -> Unit = {}, trouble: Boolean = false, below: (@Composable () -> Unit)? = null, head: (@Composable () -> Unit)? = null, note: (@Composable () -> Unit)? = null, over: (@Composable () -> Unit)? = null, chip: (@Composable () -> Unit)? = null, ring: Color = Color.Transparent, menuSays: String = "Open sessions and computers", onView: (TerminalView) -> Unit = {}) {
    val context = LocalContext.current
    var ctrl by remember { mutableStateOf(false) }
    val view = remember { TerminalView(context).also { v -> v.onCtrl = { ctrl = it }; onView(v) } }
    Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding()) {
        if (head != null) head() else Row(Modifier.padding(12.dp, 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Round(Lines.MENU, menuSays, press = menu)
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Ink.raised).border(2.dp, ring, RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (chip != null) chip(); Column {
                Words(name, size = 15.sp, weight = FontWeight.SemiBold, high = 1.25f); Words(state, size = 12.sp, color = if (trouble) Ink.gold else Ink.quiet, high = 1.3f)
            } }
            Round(Lines.MORE, "Session options", if (over != null) Ink.amber else Ink.raised, ink = if (over != null) Ink.onAmber else Ink.text, press = options)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { Column(Modifier.fillMaxSize()) {
        AndroidView({ view }, Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp).clipToBounds(), update = { if (it.session !== session) it.session = session })
        if (note != null) note()
        if (below != null) below() else Row(Modifier.padding(12.dp, 10.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Ink.raised).padding(6.dp)) {
            Key("esc", "Escape") { view.press(Keys.ESCAPE) }
            Key("ctrl", "Control", held = ctrl) { view.ctrl = !view.ctrl }
            Key("tab", "Tab") { view.press(Keys.TAB) }
            Key("|", "Pipe") { view.type("|") }
            Key("↑", "Up") { view.press(Keys.UP) }
            Key("↓", "Down") { view.press(Keys.DOWN) }
            Key("⌨", "Show keyboard") { view.requestFocus(); view.keyboard() }
        }
        }; if (over != null) over() }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Key(label: String, says: String, held: Boolean? = null, press: () -> Unit) {
    Box(
        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(20.dp)).background(if (held == true) Ink.amber else Color.Transparent)
            .clickable(role = Role.Button, onClick = press).semantics { contentDescription = says; if (held != null) stateDescription = if (held) "Held" else "Not held" },
        Alignment.Center,
    ) { BasicText(label, style = TextStyle(if (held == true) Ink.onAmber else Ink.text, 14.sp, FontWeight.SemiBold)) }
}
