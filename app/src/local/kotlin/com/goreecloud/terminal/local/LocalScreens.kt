// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.ui.Deed
import com.goreecloud.terminal.ui.Drawing
import com.goreecloud.terminal.ui.Ink
import com.goreecloud.terminal.ui.Lead
import com.goreecloud.terminal.ui.Lines
import com.goreecloud.terminal.ui.Main
import com.goreecloud.terminal.ui.Over
import com.goreecloud.terminal.ui.Plain
import com.goreecloud.terminal.ui.Push
import com.goreecloud.terminal.ui.Round
import com.goreecloud.terminal.ui.Sign
import com.goreecloud.terminal.ui.Title
import com.goreecloud.terminal.ui.Words
import com.goreecloud.terminal.ui.box
import com.goreecloud.terminal.ui.keptOut
import com.goreecloud.terminal.ui.stroke

/** The signs of the approved drawings 29 to 35. */
internal object Marks {
    const val PHONE = "M7 3h10a1.5 1.5 0 0 1 1.5 1.5v15A1.5 1.5 0 0 1 17 21H7a1.5 1.5 0 0 1-1.5-1.5v-15A1.5 1.5 0 0 1 7 3zM11 18h2"
    const val BOX = "M12 3 20 7.5v9L12 21 4 16.5v-9zM4 7.5 12 12l8-4.5M12 12v9"
    const val HOUSE = "M4 11 12 4l8 7M6 9.5V20h12V9.5M10 20v-6h4v6"; const val BOOK = "M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3zM5 17a3 3 0 0 1 3-3h11"
    const val SERVER = "M4 5h16v6H4zM4 13h16v6H4zM8 8h.01M8 16h.01"; const val KEEP = "M4 12a8 8 0 1 0 2.5-5.8M4 4v4.5h4.5M12 8v4.5l3 2"
}
internal val onRed = Color(0xFF3B0906); internal val onGreen = Color(0xFF0E2417); private val calm = Color(0xFFBFC3CC)

private fun DrawScope.fill(path: String, c: Color) = drawPath(PathParser().parsePathString(path).toPath(), c)

/** A bar that fills. [says] is for those who can't see it. */
@Composable internal fun Bar(percent: Int, says: String) = Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color(0xFF33363D)).semantics { contentDescription = says }) { Box(Modifier.fillMaxWidth(percent.coerceIn(1, 100) / 100f).height(8.dp).clip(CircleShape).background(Ink.amber)) }

/** The approved drawing 29, "First start" (docs/design/local-start.png). While Debian is unpacked, a bar takes the place of the button. */
@Composable
fun FirstStart(state: Debian.State, go: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f).widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp, 20.dp, 24.dp, 8.dp)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Box(Modifier.widthIn(max = 300.dp)) { Drawing(300f, 236f, "A phone with a prompt and a small house inside") {
            fill("M30 196c20-52 62-52 84-24 14-44 66-54 96-18 22-22 52-12 62 42z", Color(0xFF26282E))
            box(88f, 14f, 124f, 210f, 26f, Ink.sheet); box(98f, 24f, 104f, 190f, 18f, Color(0xFF17181C))
            fill("M98 150c20-14 36-10 52 2s34 12 52 0v44a18 18 0 0 1-18 18h-68a18 18 0 0 1-18-18z", Color(0xFF54421F))
            fill("M98 172c26-12 46 4 104-6v30a18 18 0 0 1-18 18h-68a18 18 0 0 1-18-18z", Color(0xFF6B4A14))
            stroke("m114 56 20 17-20 17", Ink.white, 10f); box(146f, 52f, 17f, 42f, 4.5f, Ink.amber)
            fill("M134 156v-20l17-14 17 14v20z", Ink.text); stroke("m128 139 23-19 23 19", Ink.amber, 6f); box(146f, 145f, 10f, 11f, 0f, Ink.button)
            stroke("M184 166v-14M114 168v-9", Ink.green, 4f); drawCircle(Ink.green, 9f, Offset(184f, 146f)); drawCircle(Ink.green, 7f, Offset(114f, 154f))
            drawCircle(Ink.amber, 4f, Offset(44f, 62f)); drawCircle(Ink.amber, 5f, Offset(250f, 44f)); drawCircle(Ink.soft, 3f, Offset(262f, 104f))
        } } }
        Title("A computer inside your phone", Modifier.padding(top = 22.dp)); Words("Your device. Your command line.", Modifier.padding(top = 6.dp, bottom = 22.dp), color = Ink.soft)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { Fact(Marks.HOUSE, "Everything stays here", "No account, and it works offline"); Fact(Marks.BOX, "The tools are inside", "Git, Python, SSH and more"); Fact(Marks.SERVER, "Your servers are one word away", "ssh home") }
    }
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp, 8.dp, 24.dp, 22.dp), Arrangement.spacedBy(10.dp)) {
        when (state) {
            is Debian.State.Unpacking -> Column(Modifier.heightIn(min = 60.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Words("Moving in", weight = FontWeight.SemiBold); Words("Only this once", color = Ink.quiet) }; Bar(state.percent, "${state.percent} percent") }
            is Debian.State.Failed -> { Words(state.why, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.red); Main("Try again", Modifier.fillMaxWidth(), 60.dp, go) }
            else -> Main("Open it", Modifier.fillMaxWidth(), 60.dp, go)
        }
    }
}
@Composable private fun Fact(sign: String, name: String, says: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Ink.raised), Alignment.Center) { Sign(sign, Ink.amber) }; Column(Modifier.weight(1f)) { Words(name, weight = FontWeight.SemiBold, high = 1.3f); Words(says, size = 13.sp, color = Ink.quiet, high = 1.4f) }
}

/** Shows where the commands go: on the phone, as root inside Terminal, or on a server. */
@Composable internal fun Chip(who: Debian.Who, server: String?, size: Dp = 26.dp, corner: Dp = size / 2) {
    val (ground, ink) = when { server != null -> Ink.green to onGreen; who == Debian.Who.ROOT -> Ink.red to onRed; else -> Ink.sheet to Ink.amber }
    Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(ground), Alignment.Center) { if (server != null) Words(server.take(1).uppercase(), size = if (size > 30.dp) 16.sp else 13.sp, color = ink, weight = FontWeight.Bold, high = 1.2f) else Sign(if (who == Debian.Who.ROOT) Marks.BOX else Marks.PHONE, ink, size * .58f, 2.1f) }
}

/** The approved drawing 31, "Become root, inside" (docs/design/local-root.png). [wants] is the command that asks for it. [kept] is when a copy was made, [busy] what is done with it now. */
@Composable
fun BecomeRoot(wants: String, kept: String?, busy: String?, says: String?, yes: () -> Unit, keep: () -> Unit, back: () -> Unit, no: () -> Unit) = Over("Become root inside Terminal", no) {
    Drawing(322f, 128f, "A phone with a part of its own in front") {
        box(14f, 6f, 74f, 116f, 16f, Ink.sheet); box(21f, 13f, 60f, 102f, 10f, Color(0xFF17181C)); for ((x, y) in listOf(31f to 27f, 50f to 27f, 31f to 46f)) box(x, y, 12f, 12f, 1f, Color(0xFF565A64))
        box(33f, 68f, 92f, 52f, 14f, Ink.amber); stroke("M49 84v22M58 84v22M44 90h19M44 100h19", Ink.onAmber, 4.5f); box(76f, 83f, 11f, 24f, 3f, Ink.onAmber)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Title("You are the boss in here", size = 26.sp); Words("As root you may change everything inside Terminal. Android and your other apps stay out of reach.", size = 15.sp, color = Ink.soft) }
    if (wants.isNotBlank()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ink.ground).padding(16.dp, 12.dp)) { Words("This is waiting for it", size = 13.sp, color = Ink.quiet); Words(wants.trim(), size = 14.sp, mono = true) }
    Lead(Marks.BOX, "Open as root", "Until you close the tab") { if (busy == null) yes() }
    Column {
        Deed(Marks.KEEP, if (busy != null) busy else if (kept == null) "Keep a copy first" else "Keep a new copy", says ?: if (busy != null) "This takes a minute" else if (kept == null) "So you can go back" else "The last one is from $kept", first = true) { if (busy == null) keep() }
        if (kept != null) Deed(Lines.UNDO, "Go back to the copy", "Your home folder stays as it is") { if (busy == null) back() }
    }
    Plain("Not now", Modifier.fillMaxWidth(), press = no)
}

/** What stands above the keys for root, as in the approved drawing 32, "As root" (docs/design/local-as-root.png). */
@Composable
fun RootNote(work: Work?) = Column(Modifier.padding(horizontal = 12.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    if (work != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.raised).padding(18.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { Words(if (work.loads) "Loading packages" else "Installing ${work.what}", Modifier.weight(1f), 15.sp, weight = FontWeight.SemiBold, high = 1.35f); Words("${work.percent} %", size = 15.sp, color = Ink.gold, weight = FontWeight.SemiBold, high = 1.35f) }
        Bar(work.percent, "${work.percent} percent")
    }
    Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Sign(Marks.BOX, Ink.red, 16.dp, 2f); Words("Only inside Terminal. Android stays as it is.", size = 13.sp, color = Ink.red, high = 1.4f) }
}

/** The approved drawing 33, "Tools" (docs/design/local-tools.png). */
@Composable
fun ToolsScreen(words: String, list: List<Tool>, looking: Boolean, found: Boolean, state: (Tool) -> Tools.State, size: (Tool) -> String?, back: () -> Unit, change: (String) -> Unit, find: () -> Unit, add: (Tool) -> Unit) = Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding()) {
    BackHandler(onBack = back)
    Row(Modifier.padding(12.dp, 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Round(Lines.BACK, "Back", press = back)
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Ink.raised).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Sign(Lines.FIND, Ink.quiet, 20.dp, 2f)
            BasicTextField(words, { change(it.replace("\n", "")) }, Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Find a tool"; keptOut() }, textStyle = TextStyle(Ink.text, 15.sp), singleLine = true, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions { find() }, cursorBrush = SolidColor(Ink.amber),
                decorationBox = { inner -> Box(Modifier.heightIn(min = 48.dp), Alignment.CenterStart) { if (words.isEmpty()) Words("Find a tool", size = 15.sp, color = Ink.quiet); inner() } })
        }
    }
    Column(Modifier.weight(1f).align(Alignment.CenterHorizontally).widthIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(20.dp, 10.dp, 20.dp, 20.dp)) {
        Title("Tools", Modifier.padding(bottom = 16.dp), 30.sp)
        if (!found) Row(Modifier.padding(bottom = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Ink.amber).padding(20.dp, 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Words("Ready from the start", size = 17.sp, color = Ink.onAmber, weight = FontWeight.Bold, high = 1.35f); Words("Shell, Git, Python, SSH, nano, tar, curl and many more", size = 13.sp, color = Color(0xFF4A2A00), high = 1.45f) }; Sign(Marks.BOX, Ink.onAmber, 40.dp)
        }
        if (looking) Words("Looking in Debian…", Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.quiet)
        else if (found && list.isEmpty()) Words("Debian has nothing by this name.", Modifier.padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.quiet)
        for ((i, t) in list.withIndex()) {
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
            val s = state(t); val (ground, ink) = Hues[i % Hues.size]
            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(ground), Alignment.Center) { Words(t.mark, size = 15.sp, color = ink, weight = FontWeight.Bold, high = 1.2f, mono = true) }
                Column(Modifier.weight(1f)) { Words(t.name, weight = FontWeight.SemiBold, high = 1.3f); Words((s as? Tools.State.Failed)?.why ?: (t.does + (size(t)?.let { ", $it" } ?: "")), size = 13.sp, color = if (s is Tools.State.Failed) Ink.red else Ink.quiet, high = 1.4f) }
                when (s) {
                    is Tools.State.Adding -> Column(Modifier.widthIn(min = 72.dp, max = 72.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(6.dp)) { Words("Adding", size = 14.sp, color = Ink.gold, weight = FontWeight.SemiBold, high = 1.3f); Bar(s.percent, "${s.percent} percent of ${t.name}") }
                    Tools.State.Here -> Row(Modifier.padding(end = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Sign(Lines.DONE, Ink.green, 18.dp, 2.4f); Words("Ready", size = 14.sp, color = Ink.green, weight = FontWeight.SemiBold, high = 1.3f) }
                    else -> Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF33363D)).clickable(role = Role.Button) { add(t) }.semantics { contentDescription = "${if (s is Tools.State.Failed) "Try again" else "Add"} ${t.name}" }.padding(horizontal = 18.dp), Alignment.Center) { Words(if (s is Tools.State.Failed) "Again" else "Add", size = 14.sp, weight = FontWeight.SemiBold, high = 1.3f) }
                }
            }
        }
        Words("From Debian. Signatures are checked before anything runs.", Modifier.padding(top = 18.dp), 13.sp, Ink.quiet)
    }
}
private val Hues = listOf(Color(0xFFC8E6A8) to Color(0xFF1B2E06), Color(0xFFBBD4FF) to Color(0xFF08214D), Color(0xFFFFC2D6) to Color(0xFF4A0A22), Color(0xFFFFD3A6) to Color(0xFF3D1E00), Color(0xFFC9C4F5) to Color(0xFF1C1650))

/** One line of the sidebar. */
class Way(val name: String, val says: String, val here: Boolean = false, val chip: @Composable () -> Unit, val close: (() -> Unit)? = null, val press: () -> Unit)

/** The approved drawing 35, "Sidebar" (docs/design/local-sidebar.png). It lies over the session, and a tap beside it closes it. */
@Composable
fun LocalSidebar(open: List<Way>, places: List<Way>, close: () -> Unit, new: () -> Unit) = Box(Modifier.fillMaxSize()) {
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().background(Color(0x73000000)).pointerInput(close) { detectTapGestures { close() } }.semantics { contentDescription = "Close the list"; onClick { close(); true } })
    Column(Modifier.safeDrawingPadding().padding(10.dp, 8.dp, 10.dp, 10.dp).widthIn(max = 318.dp).fillMaxHeight().clip(RoundedCornerShape(36.dp)).background(Color(0xFF282A30)).pointerInput(Unit) { detectTapGestures {} }.semantics { paneTitle = "Tabs and places" }.padding(12.dp, 22.dp, 12.dp, 14.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.padding(horizontal = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(40.dp)) { Drawing(108f, 108f, null) { box(0f, 0f, 108f, 108f, 26f, Ink.button); stroke("M25 30 50 54 25 78", Ink.white, 14f); box(64f, 23f, 25f, 62f, 6f, Ink.amber) } }; Title("Terminal", size = 22.sp) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) { if (open.isNotEmpty()) Group("Open now", open); Group("Places", places) }
        Main("New tab", Modifier.fillMaxWidth(), 52.dp, new)
    }
}
@Composable private fun Group(title: String, ways: List<Way>) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Words(title, Modifier.padding(12.dp, 0.dp, 12.dp, 4.dp), 13.sp, calm, FontWeight.SemiBold, 1.4f)
    for (w in ways) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (w.here) Color(0xFF474A54) else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 64.dp).clickable(role = Role.Button, onClick = w.press).semantics { selected = w.here }.padding(12.dp, 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { w.chip(); Column(Modifier.weight(1f)) { Words(w.name, weight = FontWeight.SemiBold, high = 1.3f); Words(w.says, size = 13.sp, color = calm, high = 1.4f) } }
        if (w.close != null && w.here) Round(Lines.CLOSE, "Close ${w.name}", Color.Transparent, press = w.close)
    }
}
@Composable internal fun Spot(sign: String) = Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF33363D)), Alignment.Center) { Sign(sign) }
@Composable internal fun Named(name: String) = Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFBBD4FF)), Alignment.Center) { Words(name.take(1).uppercase(), size = 16.sp, color = Color(0xFF08214D), weight = FontWeight.Bold, high = 1.2f) }

/** A session that could not begin, or nothing that is open. */
@Composable internal fun Empty(new: () -> Unit, menu: () -> Unit) = Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Sign(Marks.PHONE, Ink.amber, 56.dp, 1.4f); Title("Nothing is open", size = 26.sp); Main("New tab", Modifier.widthIn(max = 320.dp).fillMaxWidth(), press = new); Push("Tools and places", Modifier.widthIn(max = 320.dp).fillMaxWidth(), press = menu)
}
