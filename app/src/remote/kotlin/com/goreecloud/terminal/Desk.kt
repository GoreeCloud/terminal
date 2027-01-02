// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.goreecloud.terminal.core.Address
import com.goreecloud.terminal.core.Settings
import com.goreecloud.terminal.data.Computers
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.files.Sftp
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.KeyAgent
import com.goreecloud.terminal.ssh.KnownHosts
import com.goreecloud.terminal.ssh.Line
import com.goreecloud.terminal.ssh.Order
import com.goreecloud.terminal.ssh.Ssh
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

class App : Application(), Holds { val desk by lazy { Desk(this) }; val nav = Nav(); override val sessions get() = desk.open.size; override fun closeAll() = desk.closeAll() }

/** Everything that is open, and the computers that are saved. It lives as long as the app does, with or without a screen. Its lists belong to the main thread. */
class Desk(private val app: Application) {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newCachedThreadPool()
    private val order = Executors.newSingleThreadExecutor() // what is written to the list happens one after the other
    private val store by lazy { Computers(app) }
    val ssh = Ssh(app); val known = KnownHosts(ssh); val approve = Approve(app); val near = Near(app); val setup = Setup(this)
    private val notes = app.getSharedPreferences("desk", Context.MODE_PRIVATE)

    val computers = mutableStateListOf<Saved>()
    /** False until the list was read once. Nothing is shown before that, so that nothing wrong flashes up. */
    var loaded by mutableStateOf(false); private set
    val open = mutableStateListOf<Open>()
    /** What is known about the key of this phone. Null until it was looked at. */
    var key by mutableStateOf<KeyState?>(null); private set
    class KeyState(val protection: DeviceKey.Protection, val asks: Boolean, val line: String)

    /** One open session. */
    class Open internal constructor(val computer: Saved) {
        var state by mutableStateOf<Line.State>(Line.State.Connecting); internal set
        /** When the line was first there. A new connection does not start it again. */
        var since by mutableStateOf<Long?>(null); internal set
        /** When the signal was lost, by the clock on the wall. */
        var lost by mutableStateOf<Long?>(null); internal set
        /** True for a moment after a lost signal came back. */
        var back by mutableStateOf(false); internal set
        /** The ways in that the computer named when it did not know this phone. */
        var ways: Set<String> = emptySet(); internal set
        /** Computers that this one knows and this phone does not. They are offered once. */
        val others = mutableStateListOf<Other>()
        /** The person has seen them. */
        var met by mutableStateOf(false)
        internal var agent: KeyAgent? = null
        var line: Line? = null; internal set
        internal var closed = false
        // Never used twice. The agent of a session that was just closed would otherwise take the socket of the next one with it.
        internal val socket = "s${serial.incrementAndGet()}"
    }

    /** A computer that another one knows. It is only saved once it lets this phone in. */
    class Other internal constructor(val to: Saved, internal val keys: String) {
        enum class State { NEW, BUSY, IN, NO }
        var state by mutableStateOf(State.NEW); internal set
        var says by mutableStateOf<String?>(null); internal set
        var saved: Saved? = null; internal set
    }

    init {
        ssh.tidy()
        order.execute { val all = store.all(); main.post { computers.addAll(all); loaded = true; shortcuts() } }
        io.execute { lookAtKey(make = false) }
        val net = app.getSystemService(ConnectivityManager::class.java)
        net.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() { override fun onAvailable(n: Network) { main.post { open.forEach { it.line?.network() } } } })
    }
    private fun online() = app.getSystemService(ConnectivityManager::class.java).activeNetwork != null

    // The key of this phone.
    private fun lookAtKey(make: Boolean): DeviceKey? = synchronized(known) {
        val k = DeviceKey.find(KEY) ?: if (make) fresh(true) else null
        val s = k?.let { KeyState(it.protection(), it.asks, it.line(NAME)) }
        main.post { key = s }; k
    }
    // Without a screen lock there is nothing that Android could ask for.
    private fun fresh(ask: Boolean): DeviceKey = if (ask && app.getSystemService(KeyguardManager::class.java).isDeviceSecure) try { DeviceKey.make(KEY, true) } catch (e: Exception) { DeviceKey.find(KEY)?.delete(); DeviceKey.make(KEY, false) } else DeviceKey.make(KEY, false)
    internal fun deviceKey(): DeviceKey = lookAtKey(make = true)!!
    fun prepareKey() { io.execute { lookAtKey(make = true) } }
    /** Whether a key asks is part of the key, so another answer needs another key. The servers have to be told about it. */
    fun newKey(ask: Boolean) { io.execute { synchronized(known) { DeviceKey.find(KEY)?.delete(); fresh(ask) }; lookAtKey(make = false) } }
    /** One command for the computer that is to know this phone. It can be run twice without harm. */
    fun addCommand(line: String) = Order.copy(line)

    // Sessions.
    /** Goes to a computer. The session that is open there already is taken up again, unless a [folder] or [another] is wanted. */
    fun connect(c: Saved, folder: String? = null, another: Boolean = false): Open {
        if (folder == null && !another) open.find { it.computer.id == c.id }?.let { if (it.state is Line.State.Failed) it.line?.again(); return it }
        val o = Open(c)
        // The name on the server stays the same for the first, second, ... session, so that it is found again even after this phone was switched off.
        val place = generateSequence(1) { it + 1 }.first { n -> open.none { it.computer.id == c.id && places[it] == n } }; places[o] = place
        open += o; Keep.start(app)
        val now = System.currentTimeMillis(); order.execute { store.used(c.id, now) }
        computers.indexOfFirst { it.id == c.id }.takeIf { it >= 0 }?.let { computers[it] = computers[it].copy(used = now) }; shortcuts()
        val name = "gct-${mark()}-${c.id}-$place" + if (folder != null) "-${now / 1000}" else ""
        // The first time, it also says which other computers it knows.
        val curious = folder == null && !notes.getBoolean("asked-${c.id}", false)
        io.execute {
            val k = try { lookAtKey(make = true)!! } catch (e: Exception) { main.post { o.state = Line.State.Failed(Line.Why.OTHER) }; return@execute }
            near.ask(c.to.host)
            val a = KeyAgent(k, ssh.socket(o.socket)) { s -> !k.asks || approve.ask("Log in to ${c.name}", s) }
            val l = Line(ssh, known, ssh.socket(o.socket), c, name, ::online, folder, { a.saidNo.also { a.saidNo = false } }, { !k.asks || approve.possible }, curious) { l -> val s = reason(l.state, c); main.post { changed(o, l, s) } }
            main.post { o.agent = a; o.line = l; if (o.closed) { l.close(); a.close() } else changed(o, l, l.state) }
        }
        return o
    }
    /** A way that stays silent can have a reason that only Android knows. */
    private fun reason(s: Line.State, c: Saved) = if (s is Line.State.Failed && s.why in SILENT && near.blocks(c.to.host)) Line.State.Failed(Line.Why.NEAR) else s
    private val places = HashMap<Open, Int>()
    private fun changed(o: Open, l: Line, s: Line.State) {
        if (o.line == null) o.line = l
        val before = o.state; o.state = s
        when (s) {
            is Line.State.Failed -> o.ways = l.ways
            is Line.State.Open -> { meet(o, l); if (o.since == null) o.since = s.since; if (before is Line.State.Lost) { o.back = true; main.postDelayed({ o.back = false }, 1600) }; o.lost = null }
            is Line.State.Lost -> if (o.lost == null) o.lost = System.currentTimeMillis()
            is Line.State.Ended -> close(o)
            else -> {}
        }
        if (o in open) Keep.show(app, open.size)
    }
    private fun meet(o: Open, l: Line) {
        if (l.others.isEmpty() || o.others.isNotEmpty() || notes.getBoolean("asked-${o.computer.id}", false)) return
        notes.edit { putBoolean("asked-${o.computer.id}", true) }
        for ((name, user, host, port, keys) in l.others) {
            val to = try { Computer(host, port.toIntOrNull() ?: 0, user) } catch (e: IllegalArgumentException) { continue }
            // What only means the computer itself leads nowhere from here, unless it is a test on this very device.
            if (LOCAL.matches(host) && !LOCAL.matches(o.computer.to.host)) continue
            fun same(x: Computer) = x.host.equals(host, true) && x.port == to.port
            if (computers.any { same(it.to) && it.to.user == user } || same(o.computer.to) && user == o.computer.to.user || o.others.any { same(it.to.to) }) continue
            o.others += Other(Saved(0, spoken(name), to, Saved.Color.entries[(computers.size + o.others.size) % Saved.Color.entries.size]), keys)
        }
    }
    /** The computer of [o] lets this phone into [x], and only then [x] is saved. */
    fun add(o: Open, x: Other) {
        if (x.state == Other.State.BUSY || x.state == Other.State.IN) return
        x.state = Other.State.BUSY; x.says = null; known.vouch(x.to.to, x.keys)
        setup.through(o.computer, x.to) { no -> if (no != null) { x.state = Other.State.NO; x.says = no } else save(x.to) { x.saved = it; x.state = Other.State.IN } }
    }
    /** The computer that can most likely help with [c]: the last one that was used. */
    fun helper(c: Saved): Saved? = computers.filter { it.id != c.id && it.used > 0 }.maxByOrNull { it.used }
    /** Saves a computer that was found with a code, or takes the one that is there already. */
    internal fun keep(to: Computer, name: String, then: (Saved) -> Unit) {
        val old = computers.find { it.to == to }
        if (old != null) then(old) else save(Saved(0, spoken(name), to, Saved.Color.entries[computers.size % Saved.Color.entries.size]), then)
    }
    fun close(o: Open) {
        if (o.closed) return
        o.closed = true; open -= o; places -= o; o.line?.close(); val a = o.agent; main.postDelayed({ a?.close() }, 1500)
        if (open.isEmpty()) Keep.stop(app) else Keep.show(app, open.size)
    }
    fun closeAll() = open.toList().forEach(::close)
    /** The app is on the screen again, so waiting logins can ask for the key. */
    fun awake() { open.forEach { if (it.state !is Line.State.Open) it.line?.network() } }

    // The list of computers.
    fun save(s: Saved, then: (Saved) -> Unit = {}) = order.execute {
        val r = store.save(s)
        main.post { val i = computers.indexOfFirst { it.id == r.id }; if (i >= 0) computers[i] = r else computers += r; shortcuts(); then(r) }
    }
    fun forget(s: Saved) {
        open.filter { it.computer.id == s.id }.forEach(::close); computers.removeAll { it.id == s.id }; shortcuts()
        order.execute { store.forget(s.id); if (store.all().none { it.to.host.equals(s.to.host, true) && it.to.port == s.to.port }) known.forget(s.to) }
    }
    /** The code of a computer that was accepted. [then] comes back on the main thread. */
    fun code(c: Computer, then: (HostKey?) -> Unit) = io.execute { val k = known.find(c); main.post { then(k) } }
    /** How many milliseconds a computer needs to open its door. Nothing is said to it. Null if it does not answer. */
    fun reach(c: Computer, then: (Long?) -> Unit) = io.execute {
        val t = SystemClock.elapsedRealtime()
        val r = try { Socket().use { it.connect(InetSocketAddress(c.host, c.port), 4000) }; SystemClock.elapsedRealtime() - t } catch (e: IOException) { null } catch (e: RuntimeException) { null }
        main.post { then(r) }
    }
    class Brought(val added: Int, val there: Int, val without: List<String>)
    /** Takes over the computers of an OpenSSH settings file. One without a user name is left out and named, because guessing it would only fail later. */
    fun bring(text: String, then: (Brought) -> Unit) = order.execute {
        val all = store.all().toMutableList(); var added = 0; var there = 0; val without = ArrayList<String>()
        Settings.read(text).use { s ->
            for (i in 0 until s.size()) {
                val name = s.name(i); val user = s.user(i)
                val to = try { Computer(s.host(i), s.port(i).toInt(), user) } catch (e: IllegalArgumentException) { without += name; continue }
                if (all.any { it.to.host.equals(to.host, true) && it.to.port == to.port && it.to.user == to.user }) { there++; continue }
                all += store.save(Saved(0, spoken(name), to, Saved.Color.entries[all.size % Saved.Color.entries.size])); added++
            }
        }
        val now = store.all(); main.post { computers.clear(); computers.addAll(now); shortcuts(); then(Brought(added, there, without)) }
    }
    fun files(c: Saved): Files = Files(c)
    /** The files of one computer. The connection comes with the first question and ends with [close]. Not for the main thread. */
    inner class Files(val computer: Saved) : AutoCloseable {
        private var agent: KeyAgent? = null; private var sftp: Sftp? = null; private val socket = "f${serial.incrementAndGet()}"
        @Synchronized fun <T> use(work: (Sftp) -> T): T {
            val s = sftp ?: run {
                near.ask(computer.to.host)
                val k = lookAtKey(make = true)!!; agent?.close()
                agent = KeyAgent(k, ssh.socket(socket)) { x -> !k.asks || approve.ask("See the files of ${computer.name}", x) }
                ssh.files(computer.to, ssh.socket(socket)).also { sftp = it }
            }
            return try { work(s) } catch (e: IOException) { if (e !is com.goreecloud.terminal.files.Refused && e !is Sftp.TooLarge && e !is com.goreecloud.terminal.files.TextFile.NotText && e !is com.goreecloud.terminal.files.TextFile.NotFile) { s.close(); sftp = null }; throw e }
        }
        override fun close() { io.execute { synchronized(this) { sftp?.close(); sftp = null; agent?.close(); agent = null } } }
    }
    fun work(what: () -> Unit) = io.execute(what)
    fun show(what: () -> Unit) { main.post(what) }

    /** Computers on the app's icon: hold the icon, choose one, and be there. */
    private fun shortcuts() = Shortcuts.set(app, computers.sortedByDescending { it.used }, mark("way"))
    fun fromShortcut(i: Intent): Saved? = if (i.getStringExtra("way") != mark("way")) null else computers.find { it.id == i.getLongExtra("computer", 0) }
    /** A random word that is made once. "phone" tells the sessions of this phone from those of another one. "way" proves that a shortcut came from this app. */
    private fun mark(which: String = "phone"): String = notes.getString(which, null) ?: ByteArray(if (which == "way") 16 else 4).also(java.security.SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }.also { notes.edit { putString(which, it) } }

    companion object {
        private val serial = java.util.concurrent.atomic.AtomicInteger()
        private val SILENT = setOf(Line.Why.TIME, Line.Why.NO_NETWORK, Line.Why.OTHER)
        internal const val NAME = "terminal@phone"
        private val LOCAL = Regex("localhost.*|127\\..*|::1", RegexOption.IGNORE_CASE)
        private val SHORT = setOf("vps", "nas", "pc", "tv", "db", "dns", "vpn", "ai", "vm")
        /** Which key the app uses. Only tests change it. */
        @Volatile internal var KEY = "phone"
        /** "home-server" becomes "Home Server", and "vps" becomes "VPS". */
        fun spoken(name: String) = name.split('-', '_', ' ').filter(String::isNotEmpty).joinToString(" ") { w -> if (w.lowercase() in SHORT) w.uppercase() else w.replaceFirstChar(Char::uppercaseChar) }.ifEmpty { name }.take(60)
        /** What stands before the first dot of an address, as a name. An address made of numbers stays as it is. */
        fun nameOf(host: String) = if (host.matches(Regex("[0-9.]+")) || ':' in host) host else spoken(host.substringBefore('.'))
        /** Reads "ssh sam@home.example -p 22" and the like. Null if it is no address. The last part names what was left out. */
        fun address(line: String): Pair<Triple<String, String, Int>, String>? = try { Address.read(line).use { Triple(it.host(), it.user(), it.port().toInt()) to it.leftOut() } } catch (e: RuntimeException) { null }
    }
}
