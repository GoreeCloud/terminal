// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.files

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import kotlin.concurrent.thread

/** A thing in a folder of another computer. */
class Entry(val name: String, val folder: Boolean, val link: Boolean, val size: Long, val mode: Int, val changed: Long)

/** What the server said when it would not do something. */
class Refused(val code: Int, message: String) : IOException(message) {
    val missing get() = code == 2
    val forbidden get() = code == 3
}

/**
 * The files of another computer, through OpenSSH (SFTP version 3, draft-ietf-secsh-filexfer-02, and OpenSSH's PROTOCOL file).
 * ssh does the connection and the encryption. This only asks. One request at a time, from any thread but the main one.
 */
class Sftp internal constructor(private val ssh: Process) : Closeable {
    private val out = DataOutputStream(ssh.outputStream.buffered())
    private val input = DataInputStream(ssh.inputStream.buffered())
    private val said = StringBuffer()
    private val listener: Thread
    private var id = 0
    private val more = HashSet<String>()

    init {
        listener = thread(name = "files", isDaemon = true) { try { ssh.errorStream.bufferedReader().forEachLine { if (said.length < 4000) said.append(it).append('\n') } } catch (_: IOException) {} }
        try {
            send(1) { writeInt(3) }
            val (type, r) = receive()
            if (type != 2 || r.readInt() < 3) throw IOException("this is not SFTP")
            while (r.available() > 0) { more += r.text(); r.bytes() }
        } catch (e: IOException) { val w = why(); close(); throw IOException(w, e) }
    }
    /** What ssh said before it ended. It comes on another way than the answers, so it can be a moment late. */
    private fun why(): String { listener.join(2000); return said.toString().trim().ifEmpty { "the connection ended" } }

    class Attributes(val size: Long, val uid: Int, val gid: Int, val mode: Int, val changed: Long) {
        val file get() = mode and 0xF000 == 0x8000
        val folder get() = mode and 0xF000 == 0x4000
        val link get() = mode and 0xF000 == 0xA000
    }
    /** The full path without links. "." is the folder where a session starts. */
    fun real(path: String): String = ask(16, 104) { text(path) }.run { readInt(); text() }
    fun look(path: String): Attributes = ask(17, 105) { text(path) }.attributes()

    /** What is in a folder: folders first, then by name. Names that are not UTF-8 are left out, because they could not be opened again. */
    fun list(path: String): List<Entry> {
        val h = ask(11, 102) { text(path) }.bytes(); val all = ArrayList<Entry>()
        try {
            while (true) {
                val r = try { ask(12, 104) { bytes(h) } } catch (e: Refused) { if (e.code == 1) break else throw e }
                repeat(r.readInt()) {
                    val raw = r.bytes(); r.bytes(); val a = r.attributes(); val name = String(raw)
                    if (name != "." && name != ".." && name.toByteArray().contentEquals(raw)) all += Entry(name, a.folder, a.link, a.size, a.mode and 0xFFF, a.changed)
                }
                if (all.size > MOST) break
            }
        } finally { done(h) }
        return all.sortedWith(compareBy({ !it.folder }, { it.name.lowercase() }, { it.name }))
    }
    /** Reads a whole file. Too large is an error, not half a file. */
    fun read(path: String, limit: Int): ByteArray {
        val h = open(path, READ); val all = ByteArrayOutputStream()
        try {
            while (true) {
                val part = try { ask(5, 103) { bytes(h); writeLong(all.size().toLong()); writeInt(PART) }.bytes() } catch (e: Refused) { if (e.code == 1) break else throw e }
                all.write(part)
                if (all.size() > limit) throw TooLarge()
            }
        } finally { done(h) }
        return all.toByteArray()
    }
    class TooLarge : IOException("the file is too large")
    /** Whether this person may change the file. Opening it for writing changes nothing yet. */
    fun writable(path: String): Boolean = try { done(open(path, WRITE)); true } catch (e: Refused) { false }
    /** Makes a new file. It is an error if there is one already. [mode] null leaves the rights to the server. */
    fun create(path: String, data: ByteArray, mode: Int?) {
        val h = open(path, WRITE or CREATE or EXCLUSIVE, mode)
        try { write(h, data); sync(h) } finally { done(h) }
    }
    /** Puts [data] into the file at [path] and keeps the file itself, so its rights, owner and links stay. [copy] already holds the same data. */
    fun fill(path: String, data: ByteArray, copy: String?) {
        val h = open(path, WRITE)
        try {
            if (copy != null && "copy-data" in more) { // The server copies by itself. A lost signal can't leave half a file.
                val from = open(copy, READ)
                try { ask(200, 101) { text("copy-data"); bytes(from); writeLong(0); writeLong(0); bytes(h); writeLong(0) } } finally { done(from) }
            } else write(h, data)
            ask(10, 101) { bytes(h); writeInt(1); writeLong(data.size.toLong()) } // cut off what is left of a longer file
            sync(h)
        } finally { done(h) }
    }
    fun remove(path: String) { ask(13, 101) { text(path) } }

    private fun open(path: String, how: Int, mode: Int? = null) = ask(3, 102) { text(path); writeInt(how); if (mode == null) writeInt(0) else { writeInt(4); writeInt(mode) } }.bytes()
    private fun done(h: ByteArray) { ask(4, 101) { bytes(h) } }
    private fun sync(h: ByteArray) { if ("fsync@openssh.com" in more) ask(200, 101) { text("fsync@openssh.com"); bytes(h) } }
    private fun write(h: ByteArray, data: ByteArray) { for (at in data.indices step PART) { val n = minOf(PART, data.size - at); ask(6, 101) { bytes(h); writeLong(at.toLong()); writeInt(n); write(data, at, n) } } }

    private fun send(type: Int, body: DataOutputStream.() -> Unit) {
        val b = ByteArrayOutputStream(); DataOutputStream(b).body()
        out.writeInt(b.size() + 1); out.writeByte(type); b.writeTo(out); out.flush()
    }
    private fun receive(): Pair<Int, DataInputStream> {
        val n = input.readInt()
        if (n < 1 || n > 1 shl 20) throw IOException("this is not SFTP")
        val b = ByteArray(n).also(input::readFully)
        return b[0].toInt() and 255 to DataInputStream(b.inputStream(1, n - 1))
    }
    /** Sends one request and gives back the answer, which has to be of the kind [want]. */
    @Synchronized private fun ask(type: Int, want: Int, body: DataOutputStream.() -> Unit): DataInputStream {
        try {
            val mine = ++id
            send(type) { writeInt(mine); body() }
            val (got, r) = receive()
            if (r.readInt() != mine) throw IOException("the answers are out of order")
            if (got == 101) { val code = r.readInt(); val text = if (r.available() >= 4) r.text() else ""; if (code != 0 || want != 101) throw Refused(code, text) }
            else if (got != want) throw IOException("an unexpected answer")
            return r
        } catch (e: EOFException) { throw IOException(why(), e) }
    }
    private fun DataOutputStream.bytes(b: ByteArray) { writeInt(b.size); write(b) }
    private fun DataOutputStream.text(t: String) = bytes(t.toByteArray())
    private fun DataInputStream.bytes(): ByteArray { val n = readInt(); if (n < 0 || n > available()) throw IOException("this is not SFTP"); return ByteArray(n).also(::readFully) }
    private fun DataInputStream.text() = String(bytes())
    private fun DataInputStream.attributes(): Attributes {
        val f = readInt(); var size = 0L; var uid = -1; var gid = -1; var mode = 0; var changed = 0L
        if (f and 1 != 0) size = readLong()
        if (f and 2 != 0) { uid = readInt(); gid = readInt() }
        if (f and 4 != 0) mode = readInt()
        if (f and 8 != 0) { readInt(); changed = readInt().toLong() and 0xFFFFFFFFL }
        if (f < 0) repeat(readInt()) { bytes(); bytes() }
        return Attributes(size, uid, gid, mode, changed)
    }
    override fun close() { try { out.close() } catch (_: IOException) {}; ssh.destroy() }
    private companion object { const val READ = 1; const val WRITE = 2; const val CREATE = 8; const val EXCLUSIVE = 32; const val PART = 32 * 1024; const val MOST = 20_000 }
}
