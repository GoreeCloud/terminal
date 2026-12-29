// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.engine

import java.nio.ByteBuffer

/** The calls in engine.c. Only [Session] and [Program] use them. */
internal object Native {
    init { System.loadLibrary("gcterminal") }
    @JvmStatic external fun open(cols: Int, rows: Int, scrollbackBytes: Long, fg: Int, bg: Int): Long
    @JvmStatic external fun close(h: Long)
    @JvmStatic external fun feed(h: Long, data: ByteArray, len: Int)
    @JvmStatic external fun reply(h: Long): ByteArray?
    @JvmStatic external fun event(h: Long, out: LongArray): ByteArray?
    @JvmStatic external fun resize(h: Long, cols: Int, rows: Int, w: Int, ht: Int)
    @JvmStatic external fun scroll(h: Long, delta: Int)
    @JvmStatic external fun snapshot(h: Long, limit: Int): ByteArray?
    @JvmStatic external fun frame(h: Long, buffer: ByteBuffer, all: Boolean): Int
    @JvmStatic external fun key(h: Long, key: Int, mods: Int, letter: Int): ByteArray?
    @JvmStatic external fun spawn(argv: Array<ByteArray>, env: Array<ByteArray>, cols: Int, rows: Int, out: IntArray)
    @JvmStatic external fun size(fd: Int, cols: Int, rows: Int, w: Int, h: Int)
    @JvmStatic external fun await(pid: Int): Int
    @JvmStatic external fun hangup(pid: Int, force: Boolean)
}
