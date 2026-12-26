// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

private val Ground = Color(0xFF121316)
private val Raised = Color(0xFF25272C)
private val Text1 = Color(0xFFF1F2F5)
private val Text2 = Color(0xFFB9BDC6)
private val Amber = Color(0xFFFFB454)
private val OnAmber = Color(0xFF2B1600)

/** The approved drawing "Session" (docs/design/session.png), as far as the engine proof needs it. */
@Composable
fun SessionScreen(name: String, state: String, session: Session, onView: (TerminalView) -> Unit = {}) {
    val context = LocalContext.current
    var ctrl by remember { mutableStateOf(false) }
    val view = remember { TerminalView(context).also { v -> v.onCtrl = { ctrl = it }; onView(v) } }
    Column(Modifier.fillMaxSize().background(Ground).safeDrawingPadding()) {
        Column(Modifier.padding(12.dp, 8.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(Raised).padding(horizontal = 18.dp), verticalArrangement = Arrangement.Center) {
            BasicText(name, style = TextStyle(Text1, 15.sp, FontWeight.SemiBold))
            BasicText(state, style = TextStyle(Text2, 12.sp))
        }
        AndroidView({ view }, Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp).clipToBounds(), update = { if (it.session !== session) it.session = session })
        Row(Modifier.padding(12.dp, 10.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Raised).padding(6.dp)) {
            Key("esc", "Escape") { view.press(Keys.ESCAPE) }
            Key("ctrl", "Control", held = ctrl) { view.ctrl = !view.ctrl }
            Key("tab", "Tab") { view.press(Keys.TAB) }
            Key("|", "Pipe") { view.type("|") }
            Key("↑", "Up") { view.press(Keys.UP) }
            Key("↓", "Down") { view.press(Keys.DOWN) }
            Key("⌨", "Show keyboard") { view.requestFocus(); view.keyboard() }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Key(label: String, says: String, held: Boolean? = null, press: () -> Unit) {
    Box(
        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(20.dp)).background(if (held == true) Amber else Color.Transparent)
            .clickable(role = Role.Button, onClick = press).semantics { contentDescription = says; if (held != null) stateDescription = if (held) "Held" else "Not held" },
        Alignment.Center,
    ) { BasicText(label, style = TextStyle(if (held == true) OnAmber else Text1, 14.sp, FontWeight.SemiBold)) }
}
