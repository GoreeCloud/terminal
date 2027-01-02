// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goreecloud.terminal.Holds
import com.goreecloud.terminal.Keep
import com.goreecloud.terminal.engine.Session
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

class LocalApp : Application(), Holds {
    val tabs by lazy { Tabs(this) }
    override val sessions get() = tabs.open.size
    override fun closeAll() = tabs.closeAll()
}

/** One open session: on the phone, as root inside Terminal, or on a server that it has reached from there. */
class Tab(val id: String, val who: Debian.Who, val session: Session) {
    var folder by mutableStateOf(if (who == Debian.Who.ROOT) "/root" else "~"); internal set
    /** The server where the commands go now, as it was called on the command line. Null while they run on the phone. */
    var server by mutableStateOf<String?>(null); internal set
    var since by mutableLongStateOf(SystemClock.elapsedRealtime()); internal set
    /** How far apt is. */
    var work by mutableStateOf<Work?>(null); internal set
    var ended by mutableStateOf(false); internal set
}
/** What apt does right now. It comes as "what:package:percent:words". */
class Work(val loads: Boolean, val what: String, val percent: Int) {
    companion object {
        fun of(line: String): Work? {
            val p = line.split(':', limit = 4); if (p.size < 4) return null
            val n = p[2].toFloatOrNull()?.toInt()?.coerceIn(0, 100) ?: return null
            return when (p[0]) { "dlstatus" -> Work(true, p[3], n); "pmstatus" -> Work(false, p[1].substringBefore('/').take(40), n); else -> null }
        }
    }
}

/** Everything that is open, and what the programs inside tell the app. */
class Tabs(private val app: LocalApp) {
    val debian = Debian(app); val tools = Tools(debian)
    val open = mutableStateListOf<Tab>(); var here by mutableStateOf<Tab?>(null); private set
    /** A program in a tab wants to become root, and for which command. Only a person can say yes. Null if none asks. */
    var ask by mutableStateOf<String?>(null)
    /** Asks Android for the network around the phone, if a window is open. */
    var near: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper()); private var count = 0; private var ear: FileObserver? = null; private var begun = false

    fun go(t: Tab) { if (t in open) here = t }
    /** Gets Debian ready, and then opens the first tab. */
    fun start() = thread(name = "debian") { if (debian.state is Debian.State.Ready && !begun) debian.begin() else debian.prepare(); main.post { if (debian.state is Debian.State.Ready) { begun = true; listen(); if (open.isEmpty()) new() } } }

    /** Opens a tab. [type] is typed into it at once, as if the person had. */
    fun new(who: Debian.Who = Debian.Who.ME, type: String? = null): Tab? {
        if (debian.state !is Debian.State.Ready || open.size >= MOST) return null
        if (!begun) { begun = true; debian.begin(); listen() }
        val id = "t${++count}"
        val session = try { Session(debian.shell(who, id, 80, 24), 80, 24) } catch (e: IOException) { return null }
        val t = Tab(id, who, session); session.onEnd = { main.post { if (t in open) { t.ended = true; close(t) } } }
        // A line may hold nothing that would be a key of its own.
        if (type != null) session.type(type.filter { it >= ' ' } + "\n")
        open += t; here = t
        if (open.size == 1) Keep.start(app) else Keep.show(app, open.size)
        return t
    }
    fun close(t: Tab) {
        val i = open.indexOf(t); if (i < 0) return
        open.removeAt(i); if (here === t) here = open.getOrNull(maxOf(0, i - 1)); t.session.onChange = {}; thread { t.session.close() }
        if (open.isEmpty()) Keep.stop(app) else Keep.show(app, open.size)
    }
    fun closeAll() { for (t in open.toList()) close(t) }

    /** Goes back to the copy that was kept. Everything that runs inside is closed first. [then] says whether it worked. */
    fun back(then: (Boolean) -> Unit) { val all = open.toList(); closeAll(); thread { for (t in all) t.session.close(); ear?.stopWatching(); val ok = debian.back(); main.post { listen(); if (open.isEmpty()) new(); then(ok) } } }

    /** Android has answered about the network around the phone, or need not be asked. ssh waits for this. */
    fun answered() { try { File(debian.run, "near").writeText("") } catch (_: IOException) {} }

    private fun listen() {
        ear?.stopWatching()
        val hear = { name: String? -> if (name != null) { val text = try { File(debian.run, name).run { if (length() > 8000) null else readText() } } catch (e: IOException) { null }; if (text != null) main.post { told(name, text) } } }
        val what = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO
        ear = object : FileObserver(debian.run, what) { override fun onEvent(event: Int, path: String?) { hear(path) } }.also { it.startWatching() }
        if (Build.VERSION.SDK_INT < 37 || app.checkSelfPermission(NEAR) == PackageManager.PERMISSION_GRANTED) answered()
    }
    private fun told(name: String, text: String) {
        val t = open.firstOrNull { it.id == name.substringBefore('.') } ?: return
        when (name.substringAfter('.')) {
            "dir" -> t.folder = text.replace(Regex("^/home/me(?=/|$)"), "~").take(200)
            "on" -> { t.server = text.trim().take(80).ifEmpty { null }; t.since = SystemClock.elapsedRealtime() }
            "apt" -> { t.work = if (text.isEmpty()) null else Work.of(text) ?: t.work; if (text.isEmpty()) tools.look() }
            // Only a tab of the person asks. Root is root already.
            "root" -> if (t.who == Debian.Who.ME) { here = t; ask = text.take(2000) }
            "near" -> near?.invoke() ?: answered()
        }
    }
    companion object { const val NEAR = "android.permission.ACCESS_LOCAL_NETWORK"; private const val MOST = 12 }
}
