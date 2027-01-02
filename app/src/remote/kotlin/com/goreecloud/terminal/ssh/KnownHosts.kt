// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import com.goreecloud.terminal.core.Terminalcore
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** What a computer shows to prove which one it is. */
class HostKey internal constructor(val type: String, private val blob: ByteArray) {
    private val print = MessageDigest.getInstance("SHA-256").digest(blob)
    /** The same letters that ssh-keygen -l shows after "SHA256:". */
    val code: String = Base64.getEncoder().withoutPadding().encodeToString(print)
    /** The code in groups of four, so that a person can compare it. */
    val groups: String = code.chunked(4).joinToString(" ")
    /** The picture that ssh-keygen -lv draws: 9 rows of 17 places, and how often each was visited, up to 9. */
    val picture: List<Int> = Terminalcore.picture(print.joinToString("") { "%02x".format(it) }).map { it - '0' }
    internal fun line(name: String) = "$name $type ${Base64.getEncoder().encodeToString(blob)}"
    override fun equals(other: Any?) = other is HostKey && other.type == type && other.blob.contentEquals(blob)
    override fun hashCode() = blob.contentHashCode()
}

/** What came of looking at a computer before anything is sent to it. */
sealed interface Look {
    data object Known : Look
    /** Never met. A person has to compare the code. */
    class New(val key: HostKey) : Look
    /** Not the one that was accepted. [now] is empty if it no longer offers that kind of key and shows no other. */
    class Changed(val before: HostKey, val now: HostKey?) : Look
    class Unreachable(val why: Why) : Look
    enum class Why { NAME, REFUSED, TIME, NO_NETWORK, OTHER }
}

/** The computers that the person has accepted, in OpenSSH's own file. ssh checks it again by itself for each connection. */
class KnownHosts(private val ssh: Ssh) {
    private val file get() = ssh.knownHosts
    private fun name(c: Computer) = c.host.lowercase().let { if (c.port == 22) it else "[$it]:${c.port}" }

    fun find(c: Computer): HostKey? = synchronized(lock) { file.readLines().firstNotNullOfOrNull { read(it, name(c)) } }

    /** Asks the computer who it is and compares. Nothing is signed, and nobody is signed in. Not for the main thread. */
    fun look(c: Computer, kind: String? = null): Look {
        val before = find(c)
        val temp = File.createTempFile("look", null, file.parentFile)
        try {
            fun shown(types: String?): Pair<HostKey?, String> { temp.writeText(""); val said = ssh.ask(c, temp, types); return temp.readLines().firstNotNullOfOrNull { read(it, name(c)) } to said }
            // Ask for the kind that is known. A server with several kinds would otherwise look changed.
            var (now, said) = shown(before?.type ?: kind ?: vouched[name(c)]?.firstOrNull()?.type)
            if (before != null && now == null && "no matching host key type" in said) { now = shown(null).first; return Look.Changed(before, now) }
            return when {
                now == null -> Look.Unreachable(why(said))
                before == null -> Look.New(now)
                now == before -> Look.Known
                else -> Look.Changed(before, now)
            }
        } finally { temp.delete() }
    }
    /** The person has compared the code and said yes. This takes the place of an earlier key. */
    fun accept(c: Computer, key: HostKey) = rewrite { lines -> lines.filter { read(it, name(c)) == null } + key.line(name(c)) }
    private val vouched = java.util.concurrent.ConcurrentHashMap<String, List<HostKey>>()
    /** A computer that the person trusts says how it recognizes [c]: lines of its own list, with commas between them. */
    fun vouch(c: Computer, lines: String) { vouched[name(c)] = lines.split(',').mapNotNull { l -> l.trim().split(' ').takeIf { it.size >= 3 }?.let { w -> try { HostKey(w[1], Base64.getDecoder().decode(w[2])) } catch (e: IllegalArgumentException) { null } } } }
    fun vouched(c: Computer, key: HostKey) = vouched[name(c)]?.contains(key) == true
    fun forget(c: Computer) = rewrite { lines -> lines.filter { read(it, name(c)) == null } }

    private fun rewrite(change: (List<String>) -> List<String>) = synchronized(lock) {
        val new = File(file.path + ".new")
        new.outputStream().use { o -> o.write(change(file.readLines().filter(String::isNotBlank)).joinToString("") { it + "\n" }.toByteArray()); o.fd.sync() }
        check(new.renameTo(file)) { "the list of known computers could not be saved" }
    }
    private fun read(line: String, name: String): HostKey? {
        val w = line.trim().split(Regex("\\s+"))
        if (w.size < 3 || w[0].startsWith("#") || w[0].startsWith("@") || name !in w[0].split(',')) return null
        return try { HostKey(w[1], Base64.getDecoder().decode(w[2])) } catch (e: IllegalArgumentException) { null }
    }
    private fun why(said: String) = when {
        "ould not resolve" in said || "No address associated" in said -> Look.Why.NAME
        "refused" in said -> Look.Why.REFUSED
        "timed out" in said || "Timeout" in said -> Look.Why.TIME
        "unreachable" in said || "No route" in said -> Look.Why.NO_NETWORK
        else -> Look.Why.OTHER
    }
    private companion object { val lock = Any() }
}
