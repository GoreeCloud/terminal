// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.files.Check
import com.goreecloud.terminal.files.Mistake
import com.goreecloud.terminal.files.Refused
import com.goreecloud.terminal.files.Sftp
import com.goreecloud.terminal.files.TextFile
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.Line
import com.goreecloud.terminal.ui.AddScreen
import com.goreecloud.terminal.ui.ChangedComputer
import com.goreecloud.terminal.ui.ClashSheet
import com.goreecloud.terminal.ui.CodeView
import com.goreecloud.terminal.ui.ComputerScreen
import com.goreecloud.terminal.ui.Connecting
import com.goreecloud.terminal.ui.DotsReturn
import com.goreecloud.terminal.ui.EditorScreen
import com.goreecloud.terminal.ui.Entry
import com.goreecloud.terminal.ui.FilesScreen
import com.goreecloud.terminal.ui.FirstConnection
import com.goreecloud.terminal.ui.Folder
import com.goreecloud.terminal.ui.Ink
import com.goreecloud.terminal.ui.KeysScreen
import com.goreecloud.terminal.ui.LostConnection
import com.goreecloud.terminal.ui.MistakeSheet
import com.goreecloud.terminal.ui.NotConnected
import com.goreecloud.terminal.ui.SessionScreen
import com.goreecloud.terminal.ui.Sidebar
import com.goreecloud.terminal.ui.AskSheet
import com.goreecloud.terminal.ui.OtherWays
import com.goreecloud.terminal.ui.PasswordOnce
import com.goreecloud.terminal.ui.ReadyScreen
import com.goreecloud.terminal.ui.ScanScreen
import com.goreecloud.terminal.ssh.Code
import com.goreecloud.terminal.ui.StartScreen
import com.goreecloud.terminal.ui.TerminalView
import com.goreecloud.terminal.ui.Verdict
import com.goreecloud.terminal.ui.differs
import com.goreecloud.terminal.ui.words
import kotlinx.coroutines.delay
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Where the person is. It outlives the screen, so turning the phone or coming back later leads to the same place. */
class Nav {
    sealed interface Page { class Edit(val old: Saved?) : Page; class Details(val id: Long) : Page; data object Keys : Page; data object Scan : Page; class Browse(val files: Desk.Files, val path: String?) : Page; class Write(val files: Desk.Files, val doc: Doc) : Page }
    /** What lies over the session. The last one is seen. */
    val pages = mutableStateListOf<Page>()
    var here by mutableStateOf<Desk.Open?>(null)
    var list by mutableStateOf(false)
    /** What is to be written into a file, while the person chooses a place for it in Android's own picker. */
    var keeping: Pair<String, (Boolean) -> Unit>? = null
    /** What came of an OpenSSH file. */
    var brought by mutableStateOf<String?>(null)

    fun go(p: Page) { list = false; pages += p }
    fun back() { val p = pages.removeLastOrNull(); val f = (p as? Page.Browse)?.files ?: (p as? Page.Write)?.files; if (f != null && pages.none { it is Page.Browse && it.files === f || it is Page.Write && it.files === f }) f.close() }
    fun home() { while (pages.isNotEmpty()) back(); list = false }
    fun to(o: Desk.Open) { home(); here = o }
}

/** The whole app. [asks] things that only an activity can do. */
@Composable
fun Pages(desk: Desk, nav: Nav, asks: Asks) = Box(Modifier.fillMaxSize()) {
    Page(desk, nav, asks)
    // A computer can ask at any time while it is set up, so its question lies over everything.
    desk.setup.ask?.let { a -> BackHandler { a.say(null) }; AskSheet(a.who, a.text, a.again, a::say) }
}
@Composable
private fun Page(desk: Desk, nav: Nav, asks: Asks) {
    if (!desk.loaded) return Box(Modifier.fillMaxSize().background(Ink.ground)) {}
    fun connect(c: Saved, folder: String? = null, another: Boolean = false) { asks.notices(); nav.to(desk.connect(c, folder, another)) }
    val p = nav.pages.lastOrNull()
    if (p != null) BackHandler { nav.back() }
    when (p) {
        null -> Home(desk, nav, asks, ::connect)
        is Nav.Page.Edit -> key(p) {
            AddScreen(p.old, Saved.Color.entries[desk.computers.size % Saved.Color.entries.size], keyWords(desk), nav::back, { nav.go(Nav.Page.Keys) }, { asks.camera { nav.go(Nav.Page.Scan) } }, asks::pickSettings) { s ->
                desk.save(s) { r -> if (p.old == null) connect(r) else nav.back() }
            }
        }
        is Nav.Page.Details -> desk.computers.find { it.id == p.id }.let { c -> if (c == null) LaunchedEffect(p) { nav.back() } else Details(desk, nav, c, ::connect) }
        Nav.Page.Keys -> Keys(desk, nav, asks)
        Nav.Page.Scan -> Scan(desk, nav, ::connect)
        is Nav.Page.Browse -> key(p) { Browse(desk, nav, p.files, p.path) { path -> connect(p.files.computer, path) } }
        is Nav.Page.Write -> key(p.doc) { Write(desk, nav, p.doc) }
    }
}
/** What only an activity can do. */
interface Asks { fun notices(); /** [then] only comes after a yes. */ fun camera(then: () -> Unit); fun near(then: () -> Unit); fun pickSettings(); fun copy(text: String)
    /** Puts what a server printed into the clipboard, marked as private. False if Android did not take it. */
    fun clip(text: String): Boolean
    /** Empties the clipboard. */
    fun unclip()
    /** Lets the person choose a place, and writes [text] there. [then] does not come if the person chose none. */
    fun save(name: String, text: String, then: (Boolean) -> Unit)
}

private fun keyWords(desk: Desk) = when { desk.key?.asks == false -> "This phone, without asking"; else -> "This phone, asks for your fingerprint" }

/** A clock that ticks often enough for what is shown. */
@Composable private fun ticks(every: Long): Long { var t by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }; LaunchedEffect(every) { while (true) { delay(every); t = SystemClock.elapsedRealtime() } }; return t }
private fun lasted(ms: Long): String { val m = ms / 60_000; return when { m < 1 -> "just now"; m < 60 -> "$m min"; else -> "${m / 60} h ${m % 60} min" } }
private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
private fun Desk.Open.says(now: Long, short: Boolean): String = when (val s = state) {
    Line.State.Connecting -> "Connecting"
    is Line.State.First, is Line.State.Changed -> "Waiting for you"
    is Line.State.Open -> (since?.let { lasted(now - it) } ?: "").let { if (it == "just now" || it.isEmpty()) "Connected" else if (short) "Open for $it" else "Connected, $it" }
    is Line.State.Lost -> "No connection" + (lost?.let { " since ${clock(it)}" } ?: "")
    is Line.State.Failed -> "Not connected"
    is Line.State.Ended -> "Closed"
}

@Composable
private fun Home(desk: Desk, nav: Nav, asks: Asks, connect: (Saved, String?, Boolean) -> Unit) {
    val o = nav.here?.takeIf { it in desk.open } ?: desk.open.lastOrNull()
    if (o == null && desk.computers.isEmpty()) return StartScreen(nav.brought, { nav.go(Nav.Page.Edit(null)) }, asks::pickSettings)
    val now = ticks(15_000)
    if (o != null) key(o) { One(desk, nav, asks, o, now) }
    if (o == null || nav.list) Sidebar(
        desk.open.map { x -> Entry(x.computer, x.says(now, true), x === o, { nav.go(Nav.Page.Details(x.computer.id)) }) { nav.to(x) } },
        desk.computers.sortedBy { it.name.lowercase() }.map { c -> Entry(c, c.to.host, false, { nav.go(Nav.Page.Details(c.id)) }) { connect(c, null, false) } },
        if (o == null) null else ({ nav.list = false }), { nav.go(Nav.Page.Edit(null)) })
}

/** One session in whatever state it is. */
@Composable
private fun One(desk: Desk, nav: Nav, asks: Asks, o: Desk.Open, now: Long) {
    val name = o.computer.name; val line = o.line; val s = o.state; val c = LocalContext.current
    when (s) {
        is Line.State.First -> { BackHandler { desk.close(o) }; return FirstConnection(name, s.key, { (c as? MainActivity)?.copy(it) }, { line?.yes() }) { desk.close(o) } }
        is Line.State.Changed -> { BackHandler { desk.close(o) }; return ChangedComputer(name, null, s.before, s.now, { desk.close(o) }) { line?.yes() } }
        Line.State.Connecting -> { BackHandler { desk.close(o) }; return Connecting(name) }
        else -> {}
    }
    if (s is Line.State.Failed) BackHandler { desk.close(o) }
    if (s is Line.State.Failed && s.why == Line.Why.KEY_NOT_ALLOWED) return LetIn(desk, nav, asks, o)
    if (s is Line.State.Open && o.others.isNotEmpty() && !o.met) { BackHandler { o.met = true }; return ReadyScreen(name, o.others, { desk.add(o, it) }, { x -> o.met = true; x.saved?.let { nav.to(desk.connect(it)) } }) { o.met = true } }
    var view by remember { mutableStateOf<TerminalView?>(null) }
    val below: (@Composable () -> Unit)? = when {
        s is Line.State.Lost -> ({ val n = s.next; val t = if (n == null || n == 0L) 0L else ticks(500); LostConnection(s.kept, n?.let { if (it == 0L) 0 else maxOf(0L, (it - t + 999) / 1000).toInt() }, { line?.again() }) { desk.close(o) } })
        s is Line.State.Failed -> ({ NotConnected(name, o.computer.to.host, o.computer.to.port, s.why, { line?.again() }, { nav.go(Nav.Page.Keys) }, { asks.near { line?.again() } }) { desk.close(o) } })
        o.back -> ({ DotsReturn() })
        else -> null
    }
    val session = line?.session; val scope = rememberCoroutineScope(); val take = remember(session) { session?.let { Taking(name, it, asks, scope) } }
    DisposableEffect(take) { onDispose { take?.leave() } }
    SideEffect { view?.let { v -> take?.view = v; v.onPick = { take?.onPicked(it) }; v.onCopy = { if (v.picking) take?.copyPicked() else take?.copyAll() }; v.onFind = { take?.find() }; v.onFit = { take?.fit() } } }
    val mode = take?.mode ?: Taking.Mode.NONE
    fun about() = nav.go(Nav.Page.Details(o.computer.id))
    if (mode != Taking.Mode.NONE) BackHandler { take?.leave() }
    if (take != null) { LaunchedEffect(take.words, mode) { delay(150); take.look() }; LaunchedEffect(take.note) { if (take.note != null) { delay(8000); take.note = null } } }
    SessionScreen(name, o.says(now, false), session, { nav.list = true }, { if (take != null) take.menu() else about() }, s !is Line.State.Open,
        if (take != null && (mode == Taking.Mode.PICK || mode == Taking.Mode.FIND)) ({ take.Below() }) else below, if (take != null && mode == Taking.Mode.FIND) ({ take.Head() }) else null,
        if (take?.note != null) ({ take.Say() }) else null, if (take?.over == true) ({ take.Over(::about) { desk.close(o) } }) else null) { view = it }
    // The keyboard makes room for the menu and comes back afterwards, if it was there.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0; var typed by remember { mutableStateOf(false) }; var before by remember { mutableStateOf(mode) }
    LaunchedEffect(mode) {
        if (before == Taking.Mode.NONE && mode != before) typed = typing
        if (mode == Taking.Mode.NONE) { if (before != mode && typed) view?.let { it.requestFocus(); it.keyboard() } } else if (mode != Taking.Mode.FIND) view?.noKeyboard()
        before = mode
    }
    // Ready to type as soon as the server is there.
    LaunchedEffect(view, s is Line.State.Open, nav.list) { view?.let { if (s is Line.State.Open && !nav.list) { it.requestFocus(); it.keyboard() } else it.noKeyboard() } }
}

/** The computer is there, but it does not know this phone. */
@Composable
private fun LetIn(desk: Desk, nav: Nav, asks: Asks, o: Desk.Open) {
    val c = o.computer; val strict = "password" !in o.ways && "keyboard-interactive" !in o.ways; val via = desk.helper(c)
    var other by remember { mutableStateOf(strict) }; var busy by remember { mutableStateOf(false) }; var says by remember { mutableStateOf<String?>(null) }; var copied by remember { mutableStateOf(false) }
    fun done(no: String?) { busy = false; says = no; if (no == null) o.line?.again() }
    if (!other) PasswordOnce(c.name, c.to.user, says, busy, { w -> busy = true; says = null; desk.setup.password(c, w, ::done) }) { if (!busy) { says = null; other = true } }
    else OtherWays(c.name, strict, via?.name, says, busy, { if (!busy && via != null) { busy = true; says = null; desk.setup.through(via, c, ::done) } }, { asks.camera { nav.go(Nav.Page.Scan) } },
        { desk.key?.let { asks.copy(desk.addCommand(it.line)); copied = true; says = "A command is copied. Run it once on ${c.name}, and then try again here." } }, if (copied) "Try again" else if (strict) "Not now" else "Back") {
        if (copied) o.line?.again() else if (strict) desk.close(o) else { says = null; other = false }
    }
}

@Composable
private fun Scan(desk: Desk, nav: Nav, connect: (Saved, String?, Boolean) -> Unit) {
    var says by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf<String?>(null) }; var used by remember { mutableStateOf("") }
    // A code that did not work may work a little later, for example in another network.
    LaunchedEffect(says) { if (says != null) { delay(5000); used = "" } }
    ScanScreen(says, busy, { t ->
        // The camera sees the same code many times a second.
        if (busy == null && t != used) { used = t; val code = Code.read(t); if (code == null) says = "This is another kind of code." else { busy = "Going to ${code.name}"; says = null
            desk.setup.pair(code, { busy = "Say yes on ${code.name}"; says = "It asks on its own screen if this phone may come in." }) { c, no -> busy = null; says = no; if (c != null) connect(c, null, false) } } }
    }, nav::back) { nav.back(); if (nav.pages.lastOrNull() !is Nav.Page.Edit) nav.go(Nav.Page.Edit(null)) }
}

@Composable
private fun Details(desk: Desk, nav: Nav, c: Saved, connect: (Saved, String?, Boolean) -> Unit) {
    var way by remember(c.to) { mutableStateOf<Pair<String, Boolean>?>(null) }; var code by remember(c.to) { mutableStateOf<HostKey?>(null) }; var sure by remember { mutableStateOf(false) }
    LaunchedEffect(c.to) { desk.reach(c.to) { ms -> way = if (ms != null) "Ready, answers in ${maxOf(1, ms)} ms" to true else "Does not answer right now" to false }; desk.code(c.to) { code = it } }
    ComputerScreen(c, way?.first ?: "Knocking…", way?.second ?: true, keyWords(desk), code?.let { "Its code begins with ${it.code.take(4)} ${it.code.substring(4, 8)}" } ?: "You have not met yet", nav::back, { connect(c, null, true) },
        { nav.go(Nav.Page.Edit(c)) }, { nav.go(Nav.Page.Keys) }, { nav.go(Nav.Page.Browse(desk.files(c), null)) }, { desk.save(it) }, if (sure) "Tap again to forget ${c.name}" else "Forget this computer") { if (sure) { nav.back(); desk.forget(c) } else sure = true }
    LaunchedEffect(sure) { if (sure) { delay(4000); sure = false } }
}

@Composable
private fun Keys(desk: Desk, nav: Nav, asks: Asks) {
    LaunchedEffect(Unit) { desk.prepareKey() }
    val k = desk.key ?: return Box(Modifier.fillMaxSize().background(Ink.ground)) {}
    var says by remember { mutableStateOf<String?>(null) }; var sure by remember { mutableStateOf(false) }; var was by remember { mutableStateOf(k.line) }
    LaunchedEffect(k.line) { if (k.line != was) { was = k.line; says = "This is a new key. Your computers do not know it yet, so add it to them again." } }
    LaunchedEffect(sure) { if (sure) { delay(6000); sure = false } }
    KeysScreen(k.protection, desk.computers.filter { it.used > 0 }.sortedByDescending { it.used }, k.asks, emptyList(), nav::back,
        { asks.copy(desk.addCommand(k.line)); says = "A command is copied. Run it once on the computer that is to know this phone." }, { asks.copy(k.line); says = "The public half is copied. It is no secret." },
        { ask -> if (sure) { sure = false; desk.newKey(ask) } else sure = true }, says = says, askSays = if (sure) "This needs a new key. Tap again to make it" else "Each time the key is used")
}

private fun trouble(e: IOException, c: Saved): String = when {
    e is Refused && e.missing -> "This folder is not there any more."
    e is Refused && e.forbidden -> "You may not look into this folder."
    "verification failed" in (e.message ?: "") -> "You have not met ${c.name} yet, or it has changed. Connect to it once, then come back."
    "Permission denied" in (e.message ?: "") -> "${c.name} did not let this phone in. The key may be missing there, or you did not agree."
    "subsystem" in (e.message ?: "") -> "${c.name} does not give out files. SFTP is switched off there."
    else -> "There is no connection to ${c.name}."
}

@Composable
private fun Browse(desk: Desk, nav: Nav, files: Desk.Files, path: String?, terminal: (String) -> Unit) {
    var folder by remember { mutableStateOf<Folder?>(null) }; var trouble by remember { mutableStateOf<String?>(null) }; var round by remember { mutableStateOf(0) }; var where by remember { mutableStateOf(path ?: "/") }; val c = files.computer
    LaunchedEffect(round) {
        trouble = null
        desk.work {
            try {
                val f = files.use { s -> val real = s.real(path ?: "."); Folder(real, s.list(real)) }; desk.show { where = f.path; folder = f }
                // How many things are in each folder comes afterwards, one by one, so that nobody has to wait for it.
                val n = HashMap<String, Int?>(); for (e in f.things.filter { it.folder && it.mode and 63 != 0 }.take(24)) { n[e.name] = files.use { it.count(f.path.trimEnd('/') + "/" + e.name) }; val now = HashMap(n); desk.show { if (folder?.path == f.path) folder = Folder(f.path, f.things, now) } }
            } catch (e: IOException) { desk.show { if (folder == null) trouble = trouble(e, c) } }
        }
    }
    fun full(name: String) = where.trimEnd('/') + "/" + name
    fun read(p: String, new: Boolean) {
        val was = folder; folder = null
        desk.work {
            try { val f = files.use { if (new) TextFile.create(it, p) else TextFile.open(it, p) }; val at = files.use { it.look(f.path).changed }; desk.show { folder = was; if (new) round++; nav.go(Nav.Page.Write(files, Doc(desk, files, f, at))) } }
            catch (e: IOException) {
                desk.show { folder = was; trouble = when { e is Sftp.TooLarge -> "This file is larger than 2 MB. That is too much for a phone."; e is TextFile.NotText -> "This is not a text file, so it can’t be changed here."; e is TextFile.NotFile -> "This is not a file that can be opened."; e is Refused && e.forbidden -> "You may not open this file."; new && e is Refused -> "A file with this name can’t be made here. It may be there already."; else -> trouble(e, c) } }
            }
        }
    }
    FilesScreen(c, where, folder, trouble, nav::back, { nav.go(Nav.Page.Browse(files, it)) }, { e ->
        if (e.folder) nav.go(Nav.Page.Browse(files, full(e.name)))
        // Where a link leads is only known by following it.
        else if (e.link) desk.work { val f = try { files.use { it.look(it.real(full(e.name))).folder } } catch (x: IOException) { false }; desk.show { if (f) nav.go(Nav.Page.Browse(files, full(e.name))) else read(full(e.name), false) } }
        else read(full(e.name), false)
    }, { n -> when { n.isEmpty() -> "It needs a name"; '/' in n || n == "." || n == ".." || n.length > 200 -> "This can’t be a name"; folder?.things?.any { it.name == n } == true -> "There is one already"; else -> { read(full(n), true); null } } }, { terminal(where) }) { if (folder == null) round++ else trouble = null }
}

/** A file that is open, with what the person has written. It outlives the screen, so nothing that was written gets lost by going back or turning the phone. */
class Doc(private val desk: Desk, val files: Desk.Files, private var file: TextFile, at: Long) {
    val name get() = file.name; val readOnly = !file.writable
    val yaml = Check.kind(file.name) == "YAML"; val kind = Check.kind(file.name)
    var original by mutableStateOf(file.text); private set
    var text by mutableStateOf(file.text)
    var busy by mutableStateOf(false); private set
    var says by mutableStateOf<String?>(null)
    var mistake by mutableStateOf<Mistake?>(null)
    var clash by mutableStateOf<TextFile.Saved.Clash?>(null)
    /** When the file there was changed, by the clock of that computer. */
    var changedAt = at; private set
    /** Called when the text was changed from here and not by typing. */
    var show: (String) -> Unit = {}

    /** Checks first, then saves. With [anyway], a mistake does not stop it. With [over], what was seen there may be overwritten. */
    fun save(new: String = text, anyway: Boolean = false, over: String? = null, then: () -> Unit = {}) {
        if (busy) return
        busy = true; says = null; mistake = null; clash = null
        desk.work {
            val m = if (anyway || kind == null) null else Check.look(name, new)
            if (m != null) return@work desk.show { busy = false; mistake = m }
            try {
                val r = files.use { s -> file.moved(s); file.save(new, over).also { if (it !is TextFile.Saved.Broken) changedAt = s.look(file.path).changed } }
                desk.show {
                    busy = false
                    when (r) {
                        TextFile.Saved.Done -> { original = new; if (text != new) { text = new; show(new) }; says = "Saved"; then() }
                        is TextFile.Saved.Clash -> clash = r
                        is TextFile.Saved.Broken -> says = "Not saved as it should be." + (r.copy?.let { " Your text is safe in ${it.substringAfterLast('/')}" } ?: "")
                    }
                }
            } catch (e: IOException) { desk.show { busy = false; says = if (e is Refused && e.forbidden) "Not saved. You may not change this file" else if (e is Refused && e.missing) "Not saved. The file is gone" else "Not saved. There is no connection" } }
        }
    }
    /** Takes what is there now and gives up what was written here. Undo brings it back. */
    fun takeTheirs() {
        if (busy) return
        busy = true; clash = null
        desk.work { try { val f = files.use { TextFile.open(it, file.path) }; desk.show { file = f; original = f.text; text = f.text; show(f.text); busy = false; says = "This is what is there now" } } catch (e: IOException) { desk.show { busy = false; says = "There is no connection" } } }
    }
}

@Composable
private fun Write(desk: Desk, nav: Nav, d: Doc) {
    val context = LocalContext.current; val c = d.files.computer
    var undo by remember { mutableStateOf(false) }; var redo by remember { mutableStateOf(false) }; var verdict by remember { mutableStateOf(Verdict(null, null)) }; var leave by remember { mutableStateOf(false) }
    val view = remember { CodeView(context).apply { yaml = d.yaml; step = Check.step(d.text); show(d.text); onText = { d.text = it; d.says = null; leave = false }; onHistory = { u, r -> undo = u; redo = r }; if (d.readOnly) { keyListener = null; setTextIsSelectable(true) } } }
    DisposableEffect(d) { d.show = { view.change(it) }; onDispose { d.show = {} } }
    val changes = remember(d.text, d.original) { differs(d.original, d.text) }
    LaunchedEffect(changes) { view.changed = if (d.text == d.original) emptySet() else changes }
    LaunchedEffect(d.text) {
        view.wrong = -1
        if (d.kind != null) { delay(500); val t = d.text; desk.work { val m = Check.look(d.name, t); desk.show { if (d.text == t) verdict = if (m == null) Verdict(if (t.isBlank()) null else "This ${d.kind} is fine", true) else Verdict(words(m, t).first, false) } } }
    }
    val dirty = d.text != d.original
    val m = d.mistake; val clash = d.clash
    LaunchedEffect(m) { if (m != null) { view.wrong = m.line - 1; view.goTo(m.line - 1) } }
    fun back() { if (dirty && !leave) { leave = true; d.says = "Not saved. Back again to give it up" } else nav.back() }
    BackHandler { when { m != null -> d.mistake = null; clash != null -> d.clash = null; else -> back() } }
    val state = c.name + ", " + when { d.busy -> "saving…"; leave || d.says != null -> d.says!!.replaceFirstChar(Char::lowercaseChar); d.readOnly -> "only for reading"; !dirty -> "nothing changed"; changes.size == 1 -> "1 change" + if (m != null || clash != null) ", not saved" else ""; else -> "${changes.size} changes" + if (m != null || clash != null) ", not saved" else "" }
    EditorScreen(d.name, state, if (m != null) Ink.red else if (clash != null || leave || d.says?.startsWith("Not") == true) Ink.gold else if (d.says == "Saved") Ink.green else Ink.quiet, view, verdict, undo, redo, d.readOnly, ::back, if (dirty && !d.readOnly && !d.busy) ({ d.save() }) else null, when {
        m != null -> ({
            val (title, text) = words(m, d.text); val fixed = m.fixed; val a = d.text.split('\n').getOrNull(m.line - 1); val b = fixed?.split('\n')?.getOrNull(m.line - 1)
            MistakeSheet(title, text, a?.replace("\t", "⇥"), b, fixed?.let { f -> { d.save(f) } }, { d.mistake = null; view.keyboard() }) { d.save(anyway = true) }
        })
        clash != null -> ({
            // The core counts lines from 1.
            fun line(t: String, n: Int) = maxOf(1, n) to t.split('\n').getOrElse(n - 1) { "" }
            ClashSheet(c.name, d.changedAt.takeIf { it > 0 }?.let { clock(it * 1000) }, line(clash.theirs, clash.theirsAt), line(d.text, clash.mineAt), clash.both?.let { b -> { d.save(b, over = clash.theirs) } }, { d.save(over = clash.theirs) }) { d.takeTheirs() }
        })
        else -> null
    }, clash != null)
}
