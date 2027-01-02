// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.goreecloud.terminal.Clip
import com.goreecloud.terminal.Taking
import com.goreecloud.terminal.ui.Ink
import com.goreecloud.terminal.ui.SessionScreen
import com.goreecloud.terminal.ui.TerminalView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun lasted(ms: Long): String { val m = ms / 60_000; return when { m < 1 -> "just now"; m < 60 -> "$m min"; else -> "${m / 60} h ${m % 60} min" } }

/** Everything that GoreeCloud Terminal shows, and the way between. */
@Composable
fun LocalPages(tabs: Tabs, clip: Clip, opened: () -> Unit) {
    val d = tabs.debian; var list by remember { mutableStateOf(false) }; var toolbox by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (d.state is Debian.State.Ready) tabs.start() }
    Box(Modifier.fillMaxSize().background(Ink.ground)) {
        val s = d.state; val t = tabs.here
        when {
            s !is Debian.State.Ready -> FirstStart(s) { tabs.start() }
            toolbox -> Toolbox(tabs.tools) { toolbox = false }
            t == null -> Empty({ tabs.new() }, { list = true })
            else -> { LaunchedEffect(Unit) { opened() }; key(t.id) { One(tabs, t, clip, list) { list = true } } }
        }
        if (list && s is Debian.State.Ready) {
            LaunchedEffect(Unit) { tabs.tools.look() }
            var known by remember { mutableStateOf(emptyList<String>()) }; var files by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) { withContext(Dispatchers.IO) { files = d.home.list()?.count { !it.startsWith(".") } ?: 0; known = try { servers(File(d.home, ".ssh/config").readText()) } catch (e: IOException) { emptyList() } } }
            fun then(what: () -> Unit) { list = false; toolbox = false; what() }
            LocalSidebar(tabs.open.map { o -> Way(title(o), says(o, SystemClock.elapsedRealtime()), o === t && !toolbox, { Chip(o.who, o.server, 40.dp, 13.dp) }, { tabs.close(o) }) { then { tabs.go(o) } } },
                listOf(Way("Home folder", if (files == 1) "1 file" else "$files files", chip = { Spot(Marks.HOUSE) }) { then { tabs.new(type = "ls") } }, Way("Tools", if (tabs.tools.ready > 0) "${tabs.tools.ready} packages are ready" else "Add more from Debian", toolbox, { Spot(Marks.BOOK) }) { list = false; toolbox = true }) +
                    known.map { n -> Way(n, "ssh $n", chip = { Named(n) }) { then { tabs.new(type = "ssh $n") } } }, { list = false }) { then { tabs.new() } }
        }
    }
}
private fun title(t: Tab) = t.server ?: if (t.who == Debian.Who.ROOT) "Root, inside Terminal" else "This phone"
private fun says(t: Tab, now: Long) = if (t.server != null) "from this phone, ${lasted(now - t.since)}" else t.work?.let { if (it.loads) "Loading packages" else "Installing ${it.what}" } ?: t.folder

/** One tab. */
@Composable
private fun One(tabs: Tabs, t: Tab, clip: Clip, covered: Boolean, menu: () -> Unit) {
    val scope = rememberCoroutineScope(); val take = remember(t) { Taking(title(t), t.session, clip, scope, null) }; var view by remember { mutableStateOf<TerminalView?>(null) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }; LaunchedEffect(t.server) { now = SystemClock.elapsedRealtime(); while (t.server != null) { delay(20_000); now = SystemClock.elapsedRealtime() } }
    DisposableEffect(take) { onDispose { take.leave() } }
    SideEffect { view?.let { v -> take.view = v; v.onPick = { take.onPicked(it) }; v.onCopy = { if (v.picking) take.copyPicked() else take.copyAll() }; v.onFind = { take.find() }; v.onFit = { take.fit() } } }
    val mode = take.mode; val ask = tabs.ask?.takeIf { t.who == Debian.Who.ME }
    LaunchedEffect(ask) { if (ask != null) take.leave() }
    if (mode != Taking.Mode.NONE) BackHandler { take.leave() } else if (ask != null) BackHandler { tabs.ask = null }
    LaunchedEffect(take.words, mode) { delay(150); take.look() }; LaunchedEffect(take.note) { if (take.note != null) { delay(8000); take.note = null } }
    val root = t.who == Debian.Who.ROOT && t.server == null
    SessionScreen(title(t), says(t, now), t.session, menu, { tabs.ask = null; take.menu() },
        below = if (mode == Taking.Mode.PICK || mode == Taking.Mode.FIND) ({ take.Below() }) else null, head = if (mode == Taking.Mode.FIND) ({ take.Head() }) else null,
        note = if (take.note != null) ({ take.Say() }) else if (root) ({ RootNote(t.work) }) else null,
        over = if (ask != null) ({ Root(tabs, ask, scope) }) else if (take.over) ({ take.Over({}) { tabs.close(t) } }) else null,
        chip = { Chip(t.who, t.server) }, ring = if (t.server != null) Ink.green else if (root) Ink.red else Color.Transparent, menuSays = "Open tabs and places") { view = it }
    // The keyboard makes room for what lies over the session and comes back afterwards, if it was there.
    val busy = mode != Taking.Mode.NONE || ask != null || covered; val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0; var typed by remember { mutableStateOf(true) }; var before by remember { mutableStateOf(false) }
    LaunchedEffect(busy, mode, view) { val v = view ?: return@LaunchedEffect; if (busy && !before) typed = typing; if (!busy) { if (typed) { v.requestFocus(); v.keyboard() } } else if (mode != Taking.Mode.FIND) v.noKeyboard(); before = busy }
}

@Composable
private fun Root(tabs: Tabs, wants: String, scope: kotlinx.coroutines.CoroutineScope) {
    val d = tabs.debian; var busy by remember { mutableStateOf<String?>(null) }; var says by remember { mutableStateOf<String?>(null) }
    BecomeRoot(wants, d.copy?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMMM d, HH:mm")) }, busy, says,
        { tabs.ask = null; tabs.new(Debian.Who.ROOT, wants.trim().ifEmpty { null }) },
        { busy = "Keeping a copy"; says = null; scope.launch { val ok = withContext(Dispatchers.IO) { d.keep() }; busy = null; says = if (ok) null else "The copy could not be made" } },
        { tabs.ask = null; tabs.back { } }, { if (busy == null) tabs.ask = null })
}

@Composable
private fun Toolbox(tools: Tools, back: () -> Unit) {
    var words by remember { mutableStateOf("") }; val found = words.trim().length >= 2
    LaunchedEffect(Unit) { tools.look(); tools.weigh(tools.known) }
    LaunchedEffect(words) { delay(600); tools.find(words) }
    ToolsScreen(words, if (found) tools.found else tools.known, tools.looking, found, { tools.state[it.pack] ?: Tools.State.Absent }, { tools.sizes[it.pack] }, back, { words = it }, { tools.find(words) }, tools::add)
}
