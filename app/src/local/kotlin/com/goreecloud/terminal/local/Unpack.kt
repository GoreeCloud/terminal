// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.system.Os
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Unpacks a tar archive into an empty folder. Android's own tar can't do it, because an app may not make a second name for a file.
 * Owners are left out, because there is only one: the app. Devices are left out, because the phone has its own.
 */
internal object Unpack {
    private class Entry(val name: String, val mode: Int, val size: Long, val type: Char, val link: String)

    fun tar(from: InputStream, into: File) {
        val base = into.canonicalPath; val head = ByteArray(512); val buffer = ByteArray(128 * 1024)
        var long: String? = null; var longLink: String? = null; val pax = HashMap<String, String>()
        // What a folder may do is set last. Otherwise nothing could be put into one that is read-only.
        val folders = ArrayList<Pair<File, Int>>()
        while (true) {
            if (!full(from, head, 512)) throw IOException("the archive ends too early")
            if (head.all { it == 0.toByte() }) break
            val e = entry(head)
            when (e.type) {
                'L' -> { long = words(from, e.size); continue }
                'K' -> { longLink = words(from, e.size); continue }
                'x' -> { records(words(from, e.size), pax); continue }
                'g' -> { skip(from, padded(e.size), buffer); continue }
            }
            val name = pax["path"] ?: long ?: e.name; val link = pax["linkpath"] ?: longLink ?: e.link; val size = pax["size"]?.toLong() ?: e.size
            long = null; longLink = null; pax.clear()
            val to = place(base, name)
            if (to == null) { skip(from, padded(size), buffer); continue }
            when (e.type) {
                '5' -> { if (!to.isDirectory && !to.mkdirs()) throw IOException("no folder $name"); folders += to to e.mode }
                '2' -> { ready(to); Os.symlink(link, to.path) }
                // A second name for a file becomes a copy.
                '1' -> { ready(to); val first = place(base, link) ?: throw IOException("a link to nowhere: $name"); first.copyTo(to); Os.chmod(to.path, Os.lstat(first.path).st_mode and 0x1FF) }
                '0', '\u0000' -> {
                    ready(to)
                    to.outputStream().use { o -> var left = size; while (left > 0) { val n = from.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt()); if (n < 0) throw IOException("the archive ends too early"); o.write(buffer, 0, n); left -= n } }
                    skip(from, padded(size) - size, buffer); Os.chmod(to.path, e.mode or 0x180)
                }
                else -> skip(from, padded(size), buffer)
            }
        }
        for ((f, mode) in folders.asReversed()) Os.chmod(f.path, mode or 0x1C0)
    }

    /** Where [name] belongs. Null for the folder itself. Nothing may come to lie outside, also not through a link that came before. */
    private fun place(base: String, name: String): File? {
        val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        if (".." in parts || '\u0000' in name) throw IOException("a name that leads outside: $name")
        val f = File(base, parts.joinToString("/")); val parent = f.parentFile!!.canonicalPath
        if (parent != base && !parent.startsWith("$base/")) throw IOException("a name that leads outside: $name")
        return f
    }
    private fun ready(f: File) { f.parentFile!!.mkdirs(); f.delete() }
    private fun padded(size: Long) = (size + 511) / 512 * 512
    private fun full(from: InputStream, b: ByteArray, n: Int): Boolean { var at = 0; while (at < n) { val r = from.read(b, at, n - at); if (r < 0) return false; at += r }; return true }
    private fun skip(from: InputStream, n: Long, b: ByteArray) { var left = n; while (left > 0) { val r = from.read(b, 0, minOf(left, b.size.toLong()).toInt()); if (r < 0) throw IOException("the archive ends too early"); left -= r } }
    private fun words(from: InputStream, size: Long): String {
        if (size !in 0..1_000_000) throw IOException("a name that is too long")
        val b = ByteArray(padded(size).toInt()); if (!full(from, b, b.size)) throw IOException("the archive ends too early")
        return String(b, 0, size.toInt()).trimEnd('\u0000')
    }
    // Each record: its length, a space, a name, "=", a value and the end of the line.
    private fun records(text: String, into: HashMap<String, String>) {
        val b = text.toByteArray(); var at = 0
        while (at < b.size) {
            val space = (at until b.size).firstOrNull { b[it] == ' '.code.toByte() } ?: break
            val n = String(b, at, space - at).toIntOrNull() ?: break; if (n <= space - at + 1 || at + n > b.size) break
            val r = String(b, space + 1, at + n - space - 2); val eq = r.indexOf('='); if (eq > 0) into[r.substring(0, eq)] = r.substring(eq + 1)
            at += n
        }
    }
    private fun entry(h: ByteArray): Entry {
        fun text(at: Int, n: Int): String { var e = at; while (e < at + n && h[e] != 0.toByte()) e++; return String(h, at, e - at) }
        fun number(at: Int, n: Int): Long = if (h[at].toInt() and 0x80 != 0) (at + 1 until at + n).fold(0L) { a, i -> (a shl 8) or (h[i].toLong() and 0xFF) } else text(at, n).trim().ifEmpty { "0" }.toLongOrNull(8) ?: throw IOException("the archive is damaged")
        val sum = (0 until 512).sumOf { if (it in 148..155) 32 else h[it].toInt() and 0xFF }
        if (number(148, 8).toInt() != sum) throw IOException("the archive is damaged")
        val before = if (text(257, 5) == "ustar" && h[262] == 0.toByte()) text(345, 155) else ""
        val size = number(124, 12); if (size < 0) throw IOException("the archive is damaged")
        return Entry(if (before.isNotEmpty()) "$before/${text(0, 100)}" else text(0, 100), number(100, 8).toInt() and 0x1FF, size, h[156].toInt().toChar(), text(157, 100))
    }
}
