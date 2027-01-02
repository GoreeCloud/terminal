// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors

/** A tool that can be added. [mark] stands for it in the list. */
class Tool(val pack: String, val name: String, val does: String, val mark: String)

/** What can be added to Debian with a tap. The packages come from Debian's own servers, and Debian checks their signatures before anything of them runs. */
class Tools(private val debian: Debian) {
    sealed interface State { data object Absent : State; class Adding(val percent: Int) : State; data object Here : State; class Failed(val why: String) : State }
    val known = listOf(
        Tool("nodejs", "Node.js", "Run JavaScript", "js"), Tool("neovim", "Neovim", "Edit text like a pro", "vi"), Tool("ffmpeg", "FFmpeg", "Video and sound", "ff"), Tool("rustc", "Rust", "Build fast programs", "rs"), Tool("docker-cli", "Docker client", "For the Docker of your servers", "do"),
        Tool("golang-go", "Go", "Build programs for servers", "go"), Tool("php-cli", "PHP", "Run PHP", "php"), Tool("ruby", "Ruby", "Run Ruby", "rb"), Tool("sqlite3", "SQLite", "Ask small databases", "sql"), Tool("rsync", "rsync", "Keep two folders the same", "rs"), Tool("gcc", "GCC", "Build C programs", "c"), Tool("imagemagick", "ImageMagick", "Change pictures", "im"),
    )
    val state = mutableStateMapOf<String, State>(); val sizes = mutableStateMapOf<String, String>()
    /** What was found for the words that a person typed. Null before anything was looked for. */
    val found = mutableStateListOf<Tool>(); var looking by mutableStateOf(false); private set
    var ready by mutableStateOf(0); private set
    private val main = Handler(Looper.getMainLooper())
    // One after the other, because Debian lets only one change its packages at a time.
    private val line = Executors.newSingleThreadExecutor()

    /** Looks at what is there. */
    fun look() = line.execute { val all = debian.installed(); main.post { ready = all.size; for (t in known + found) if (state[t.pack] !is State.Adding) state[t.pack] = if (t.pack in all) State.Here else State.Absent } }

    /** Gets the lists of Debian if they are missing or older than a day. */
    private fun lists(): Boolean = debian.quietly(Debian.Who.ROOT, "[ -n \"$(find /var/lib/apt/lists -maxdepth 1 -name '*Packages*' -mtime -1 -print -quit)\" ] || /usr/bin/apt-get -q update") == 0

    /** How much has to be loaded for each of [which]. It is only shown when it is known. */
    fun weigh(which: List<Tool>) = line.execute {
        val open = which.filter { sizes[it.pack] == null && PACK.matches(it.pack) }; if (open.isEmpty() || !lists()) return@execute
        for (t in open) { val sum = longArrayOf(0); debian.quietly(Debian.Who.ROOT, "/usr/bin/apt-get -qq -y --print-uris install ${t.pack}") { l -> if (l.startsWith("'")) sum[0] += l.split(' ').getOrNull(2)?.toLongOrNull() ?: 0 }; if (sum[0] > 0) main.post { sizes[t.pack] = if (sum[0] < 1_000_000) "${sum[0] / 1000} KB" else "${(sum[0] + 500_000) / 1_000_000} MB" } }
    }
    /** Looks in all of Debian. */
    fun find(words: String) {
        val w = words.trim(); if (w.length < 2) { found.clear(); return }
        looking = true
        line.execute {
            val hits = ArrayList<Tool>()
            // Only letters, digits and a few signs go in, so the words can't become an order.
            if (lists()) debian.quietly(Debian.Who.ROOT, "/usr/bin/apt-cache search --names-only -- '${w.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in " .+-" }}'") { l -> val p = l.split(" - ", limit = 2); if (p.size == 2 && PACK.matches(p[0]) && hits.size < 400) hits += Tool(p[0], p[0], p[1], p[0].take(2)) }
            val best = hits.sortedWith(compareBy({ it.pack != w.lowercase() }, { !it.pack.startsWith(w.lowercase()) }, { it.pack.length })).take(40); val all = debian.installed()
            main.post { found.clear(); found += best; for (t in best) if (state[t.pack] !is State.Adding) state[t.pack] = if (t.pack in all) State.Here else State.Absent; looking = false }
        }
    }
    fun add(t: Tool) {
        if (state[t.pack] is State.Adding || !PACK.matches(t.pack)) return
        state[t.pack] = State.Adding(0)
        line.execute {
            var last = -1; var why = ""
            val ok = lists() && debian.quietly(Debian.Who.ROOT, "/usr/bin/apt-get -y -o APT::Status-Fd=1 install ${t.pack}") { l ->
                val w = Work.of(l)
                // Loading is the first half, unpacking and setting up the second.
                if (w != null) { val p = if (w.loads) w.percent / 2 else 50 + w.percent / 2; if (p > last) { last = p; main.post { state[t.pack] = State.Adding(p) } } } else if (l.startsWith("E: ")) why = l.substring(3)
            } == 0
            main.post { state[t.pack] = if (ok) State.Here else State.Failed(when { "Unable to fetch" in why || "Failed to fetch" in why || why.isEmpty() -> "Debian could not be reached."; "space" in why -> "There is not enough room."; else -> "This did not work." }) }
            val n = debian.installed().size; main.post { ready = n }
        }
    }
    private companion object { val PACK = Regex("[a-z0-9][a-z0-9+.-]{1,79}") }
}

/** The servers that the person has written into ~/.ssh/config by name. */
internal fun servers(config: String): List<String> = config.lineSequence().map { it.trim() }.filter { it.startsWith("Host ", ignoreCase = true) }.flatMap { it.substring(5).trim().split(Regex("\\s+")) }.filter { n -> n.isNotEmpty() && n.all { it.isLetterOrDigit() || it in "._-" } && !n.startsWith("-") }.distinct().take(20).toList()
