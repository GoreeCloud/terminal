// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.engine

import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.IOException

/** A program that runs in a terminal of its own, such as a shell or ssh. */
class Program private constructor(private val file: ParcelFileDescriptor, private val pid: Int) : Closeable {
    private val input = ParcelFileDescriptor.AutoCloseInputStream(file)
    private val output = java.io.FileOutputStream(file.fileDescriptor)
    @Volatile private var ended = false

    /** Reads what it printed. -1 means that it ended. */
    fun read(into: ByteArray): Int = try { input.read(into) } catch (e: IOException) { -1 }   // The system says "I/O error" when the other side is gone.

    /** Types into it. False if it is gone. */
    fun write(data: ByteArray): Boolean = try { synchronized(output) { output.write(data) }; true } catch (e: IOException) { false }

    fun size(cols: Int, rows: Int, width: Int, height: Int) { if (!ended) Native.size(file.fd, cols, rows, width, height) }

    /** Waits for the end: its exit code, or minus the signal that ended it. Call it once, from the thread that read to the end. */
    fun await(): Int { val r = Native.await(pid); ended = true; return r }

    fun hangup(force: Boolean = false) { if (!ended) Native.hangup(pid, force) }
    override fun close() { hangup(); try { input.close() } catch (_: IOException) {} }

    companion object {
        /** Starts [argv]. The first entry is the full path. Nothing of this app's own surroundings is passed on, only [env]. */
        fun start(argv: List<String>, env: Map<String, String>, cols: Int, rows: Int): Program {
            require(argv.isNotEmpty() && argv[0].startsWith("/")) { "a program needs its full path" }
            require((argv + env.keys + env.values).none { '\u0000' in it }) { "a zero byte in a name" }
            val out = IntArray(2)
            Native.spawn(argv.map { it.toByteArray() }.toTypedArray(), env.map { "${it.key}=${it.value}".toByteArray() }.toTypedArray(), cols, rows, out)
            return Program(ParcelFileDescriptor.adoptFd(out[0]), out[1])
        }
    }
}
