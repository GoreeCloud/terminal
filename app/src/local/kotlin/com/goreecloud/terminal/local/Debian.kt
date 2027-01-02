// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goreecloud.terminal.engine.Program
import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * The Debian that lives inside the app. Everything of it lies in the app's own folder, and its programs run as the app. PRoot shows them a
 * root and a folder tree of their own. Android and other apps stay out of their reach, because Android itself keeps the app in its place.
 */
class Debian(private val context: Context) {
    sealed interface State { data object Missing : State; class Unpacking(val percent: Int) : State; data object Ready : State; class Failed(val why: String) : State }
    /** Who runs a program: the person, or root. */
    enum class Who { ME, ROOT }

    val root = File(context.filesDir, "debian"); val home = File(context.filesDir, "home"); private val tmp = File(context.filesDir, "tmp"); private val kept = File(context.filesDir, "kept")
    /** What the programs inside tell the app, each tab in files of its own. A server can't write there. */
    val run = File(root, "run/terminal")
    private val programs = context.applicationInfo.nativeLibraryDir
    var state by mutableStateOf<State>(if (File(root, MARK).exists()) State.Ready else State.Missing); private set
    private val names = context.getSystemService(ConnectivityManager::class.java)

    /** Unpacks it. What is there already stays, also after an update of the app, because it belongs to the person by then. Not for the main thread. */
    @Synchronized fun prepare() {
        if (state is State.Ready) return
        state = State.Unpacking(0)
        state = try {
            fresh { count -> XZInputStream(Counted(context.assets.open("debian.tar.xz"), context.assets.openFd("debian.tar.xz").use { it.length }, count)) }
            begin(); State.Ready
        } catch (e: IOException) { State.Failed(if (room() < 400_000_000) "There is not enough room on the phone." else "It could not be unpacked.") } catch (e: ErrnoException) { State.Failed("It could not be unpacked.") }
    }
    private fun room(): Long = try { context.getSystemService(StorageManager::class.java).run { getAllocatableBytes(getUuidForPath(context.filesDir)) } } catch (e: IOException) { 0 }
    // First beside its place, and then there at once. So a half of it is never taken for the whole.
    private fun fresh(open: ((Int) -> Unit) -> InputStream) {
        val part = File(context.filesDir, "debian.part"); val old = File(context.filesDir, "debian.old")
        part.deleteRecursively(); old.deleteRecursively(); part.mkdirs(); tmp.mkdirs()
        open { p -> if ((state as? State.Unpacking)?.percent != p) state = State.Unpacking(p) }.use { Unpack.tar(it, part) }
        if (!home.exists()) { val me = File(part, "home/me"); if (me.isDirectory) me.copyRecursively(home, overwrite = true); home.mkdirs() }
        for (d in listOf("proc", "sys", "dev", "tmp", "home/me")) File(part, d).mkdirs()
        File(part, MARK).run { parentFile!!.mkdirs(); writeText("1\n") }
        if (root.exists() && !root.renameTo(old)) throw IOException("the old one does not move")
        if (!part.renameTo(root)) { old.renameTo(root); throw IOException("the new one does not move") }
        old.deleteRecursively()
    }

    /** What the app itself puts inside. It is written again at each start, so an update of the app reaches it. */
    fun begin() {
        if (!File(root, MARK).exists()) return
        tmp.mkdirs(); home.mkdirs(); run.deleteRecursively(); run.mkdirs()
        for ((name, to) in INSIDE) File(root, to).run { parentFile!!.mkdirs(); delete(); context.assets.open("inside/$name").use { i -> outputStream().use { i.copyTo(it) } }; Os.chmod(path, if (name == "bashrc") 0x1A4 else 0x1ED) }
        servers(names.activeNetwork?.let(names::getLinkProperties))
        if (!watched) { watched = true; names.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() { override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = servers(linkProperties) }) }
    }
    private var watched = false
    // Debian asks the same name servers as the phone does.
    private fun servers(p: LinkProperties?) { val s = p?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty(); if (s.isNotEmpty()) try { File(root, "etc/resolv.conf").writeText(s.joinToString("") { "nameserver ${it.substringBefore('%')}\n" }) } catch (_: IOException) {} }

    /** The whole command that runs [what] inside. */
    fun command(who: Who, what: List<String>, more: List<String> = emptyList()): List<String> = buildList {
        add("$programs/libproot.so"); add("--kill-on-exit"); add("--link2symlink"); add("-L"); add("--sysvipc")
        add(if (who == Who.ROOT) "--root-id" else "--change-id=1000:1000")
        add("--rootfs=${root.path}"); add("--cwd=${if (who == Who.ROOT) "/root" else "/home/me"}")
        for (b in listOf("/dev", "/proc", "/sys", "/proc/self/fd:/dev/fd", "/proc/self/fd/0:/dev/stdin", "/proc/self/fd/1:/dev/stdout", "/proc/self/fd/2:/dev/stderr", "${tmp.path}:/dev/shm", "${home.path}:/home/me") + more) add("--bind=$b")
        addAll(what)
    }
    private fun surroundings(who: Who, tab: String = ""): Map<String, String> = mapOf(
        "PROOT_LOADER" to "$programs/libloader.so", "PROOT_TMP_DIR" to tmp.path, "TERM" to "xterm-256color", "COLORTERM" to "truecolor", "LANG" to "C.UTF-8", "TZ" to TimeZone.getDefault().id,
        "HOME" to if (who == Who.ROOT) "/root" else "/home/me", "USER" to if (who == Who.ROOT) "root" else "me", "LOGNAME" to if (who == Who.ROOT) "root" else "me", "SHELL" to "/bin/bash", "GC_TAB" to tab,
        "PATH" to if (who == Who.ROOT) "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin" else "/home/me/.local/bin:/usr/local/bin:/usr/bin:/bin",
    )
    /** A shell in a terminal of its own. */
    fun shell(who: Who, tab: String, cols: Int, rows: Int) = Program.start(command(who, listOf("/bin/bash")), surroundings(who, tab), cols, rows)
    /** Runs something without a terminal. [each] gets every line that it prints. The result is its exit code, or -1 if it did not start. Not for the main thread. */
    fun quietly(who: Who, script: String, more: List<String> = emptyList(), each: (String) -> Unit = {}): Int = try {
        val p = ProcessBuilder(command(who, listOf("/bin/bash", "-c", script), more)).redirectErrorStream(true).directory(context.filesDir).apply { environment().run { clear(); putAll(surroundings(who)); put("DEBIAN_FRONTEND", "noninteractive") } }.start()
        p.outputStream.close(); p.inputStream.bufferedReader().forEachLine(each); p.waitFor()
    } catch (e: IOException) { -1 }

    /** When the copy was made that a person has kept. */
    var copy by mutableStateOf(File(kept, COPY).takeIf { it.exists() }?.lastModified()); private set
    /** Keeps a copy of everything but the home folder. False if it did not work. Not for the main thread. */
    fun keep(): Boolean {
        kept.mkdirs(); val part = File(kept, "part"); part.delete()
        val r = quietly(Who.ROOT, "set -o pipefail; cd / && tar --exclude=./home/me --exclude=./kept --exclude=./proc --exclude=./sys --exclude=./dev --exclude=./tmp --exclude=./run/terminal --exclude=./var/cache/apt/archives -cf - . | gzip -1 > /kept/part", listOf("${kept.path}:/kept"))
        if (r != 0 || part.length() < 1_000_000 || !part.renameTo(File(kept, COPY))) { part.delete(); return false }
        copy = File(kept, COPY).lastModified(); return true
    }
    /** Goes back to the copy. The home folder stays as it is now. Nothing may run inside meanwhile. False if everything stayed as it was. Not for the main thread. */
    @Synchronized fun back(): Boolean {
        val c = File(kept, COPY); if (!c.exists()) return false
        state = State.Unpacking(0)
        val ok = try { fresh { count -> GZIPInputStream(Counted(c.inputStream(), c.length(), count), 65536) }; true } catch (e: IOException) { false } catch (e: ErrnoException) { false }
        begin(); state = State.Ready; return ok
    }
    /** What is installed, from the list that Debian keeps itself. */
    fun installed(): Set<String> = try {
        val all = HashSet<String>(); var name = ""
        File(root, "var/lib/dpkg/status").forEachLine { if (it.startsWith("Package: ")) name = it.substring(9) else if (it == "Status: install ok installed") all += name }; all
    } catch (e: IOException) { emptySet() }

    private class Counted(from: InputStream, private val size: Long, private val tell: (Int) -> Unit) : FilterInputStream(from) {
        private var n = 0L
        override fun read() = super.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, len).also { if (it > 0) count(it) }
        private fun count(k: Int) { n += k; if (size > 0) tell((n * 100 / size).toInt().coerceAtMost(99)) }
    }
    private companion object {
        const val MARK = "etc/terminal/ready"; const val COPY = "debian.tar.gz"
        val INSIDE = listOf("bashrc" to "etc/terminal/bashrc", "arrived" to "etc/terminal/arrived", "su" to "usr/local/bin/su", "su" to "usr/local/bin/sudo", "ssh" to "usr/local/bin/ssh", "apt" to "usr/local/sbin/apt", "apt" to "usr/local/sbin/apt-get")
    }
}
