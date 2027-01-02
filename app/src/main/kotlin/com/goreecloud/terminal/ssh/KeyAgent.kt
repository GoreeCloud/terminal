// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Process
import android.system.Os
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.security.Signature
import kotlin.concurrent.thread

/**
 * Answers ssh when it needs a signature (the SSH agent protocol, draft-ietf-sshm-ssh-agent). It knows one key, for one
 * connection, and does two things: name the key, and sign with it. [allow] asks the person first, if the key wants that. Everything else is refused, such as adding keys.
 * The socket is a file in this app's own folder, and the system says which app is on the other side.
 */
class KeyAgent(private val key: DeviceKey, private val path: File, private val allow: (Signature) -> Boolean = { true }) : Closeable {
    private val bound = LocalSocket(LocalSocket.SOCKET_STREAM)
    private val server: LocalServerSocket
    @Volatile private var open = true
    /** How often the key was used. */
    @Volatile var used = 0; private set
    @Volatile var refused = 0; private set
    /** True if the person said no since this was last set to false. */
    @Volatile var saidNo = false

    init {
        require(path.path.length < 100) { "the path of a socket has to be short" }
        path.delete()
        bound.bind(LocalSocketAddress(path.path, LocalSocketAddress.Namespace.FILESYSTEM))
        Os.chmod(path.path, 384) // 0600: only this app
        server = LocalServerSocket(bound.fileDescriptor)
        thread(name = "agent", isDaemon = true) {
            while (open) {
                val s = try { server.accept() } catch (e: IOException) { break }
                if (!open || s.peerCredentials.uid != Process.myUid()) { s.close(); continue }
                thread(name = "agent client", isDaemon = true) { s.use(::serve) }
            }
        }
    }
    private fun serve(s: LocalSocket) = try {
        s.soTimeout = 120_000
        val i = DataInputStream(s.inputStream.buffered())
        while (open) {
            val n = i.readInt()
            if (n < 1 || n > 256 * 1024) break
            val m = ByteArray(n).also(i::readFully)
            val a = answer(m)
            s.outputStream.write(DeviceKey.wire { part(a) })
            s.outputStream.flush()
        }
    } catch (_: EOFException) {} catch (_: IOException) {}

    internal fun answer(m: ByteArray): ByteArray = try {
        when (m[0].toInt()) {
            LIST -> DeviceKey.wire { byte(KEYS); int(1); part(key.blob); text("GoreeCloud Terminal Remote") }
            SIGN -> {
                val d = DataInputStream(m.inputStream(1, m.size - 1))
                fun part(): ByteArray { val n = d.readInt(); require(n in 0..d.available()); return ByteArray(n).also(d::readFully) }
                val which = part(); val data = part(); d.readInt(); require(d.available() == 0)
                val with = if (which.contentEquals(key.blob)) key.begin() else null
                if (with == null) no() else if (!allow(with)) { saidNo = true; no() } else { val sig = key.sign(data, with); used++; DeviceKey.wire { byte(SIGNED); part(sig) } }
            }
            else -> no()
        }
    } catch (e: Exception) { no() }
    private fun no(): ByteArray { refused++; return byteArrayOf(FAILURE.toByte()) }

    override fun close() {
        open = false
        // Closing alone does not wake the thread that waits, so it is called once more.
        try { LocalSocket().use { it.connect(LocalSocketAddress(path.path, LocalSocketAddress.Namespace.FILESYSTEM)) } } catch (_: IOException) {}
        try { server.close(); bound.close() } catch (_: IOException) {}
        path.delete()
    }
    private companion object { const val FAILURE = 5; const val LIST = 11; const val KEYS = 12; const val SIGN = 13; const val SIGNED = 14 }
}
