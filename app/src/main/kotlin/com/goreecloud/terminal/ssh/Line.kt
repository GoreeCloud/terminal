// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import android.os.SystemClock
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.engine.Session
import java.io.Closeable
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The line to one computer, from the first question to the last word. It asks before it trusts, notices when the signal is
 * gone, and comes back by itself. [name] is what the server calls the session that it keeps. [online] says whether the
 * device has any network. [ready] says whether the person can be asked for the key right now, and [saidNo] whether the last
 * login failed because the person did not agree. Nothing here needs a screen.
 */
class Line(private val ssh: Ssh, private val known: KnownHosts, private val agent: File, val computer: Saved, private val name: String, private val online: () -> Boolean = { true }, private val folder: String? = null, private val saidNo: () -> Boolean = { false }, private val ready: () -> Boolean = { true }, private val curious: Boolean = false, private val onState: (Line) -> Unit = {}) : Closeable {
    sealed interface State {
        data object Connecting : State
        /** Never met. [yes] goes on, [close] does not. */
        class First(val key: HostKey) : State
        /** Another key than the one that was accepted. [yes] means "I set it up again" and leads to [First]. */
        class Changed(val before: HostKey, val now: HostKey?) : State
        /** [kept] says whether the server keeps the work if the line breaks. */
        class Open(val since: Long, val kept: Boolean) : State
        /** The line broke. [next] is when it tries again, in the time of SystemClock.elapsedRealtime. 0 means now, and null means as soon as there is a network. */
        class Lost(val kept: Boolean, val next: Long?) : State
        /** It never came to a session. The person can try again. */
        class Failed(val why: Why) : State
        /** The person or the program on the server ended it. */
        class Ended(val code: Int) : State
    }
    enum class Why { NAME, REFUSED, TIME, NO_NETWORK, KEY_NOT_ALLOWED, SAID_NO, OTHER, /** Android keeps the app out of the network around the phone. [Near] finds that out, not the line. */ NEAR }
    private enum class Order { YES, TRY, NETWORK, END, OPEN, CLOSE }

    @Volatile var state: State = State.Connecting; private set
    /** The terminal. It is there as soon as there is something to read, and it stays when the line breaks. */
    @Volatile var session: Session? = null; private set
    /** How large the terminal will be. The screen sets it before there is a session. */
    @Volatile var cols = 80; @Volatile var rows = 24
    /** The ways in that the computer named when it said no to the key: "password" and the like. */
    @Volatile var ways: Set<String> = emptySet(); private set
    /** The other computers that it knows. Only filled if the line was asked to be curious. */
    @Volatile var others: List<List<String>> = emptyList(); private set
    private val orders = LinkedBlockingQueue<Order>()
    private val token = ByteArray(12).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    @Volatile private var kept: Boolean? = null
    // What came before the sign. If ssh gives up, its reason stands there.
    private val early = StringBuilder(); private val sign = Regex("\u001b\\]7700;$token;(kept|plain)\u0007")
    @Volatile private var closed = false; private var over = false
    private val worker = thread(name = "line", isDaemon = true) { try { work() } finally { synchronized(orders) { over = true; if (closed) session?.close() } } }

    /** The answer to [State.First] and [State.Changed]. */
    fun yes() { orders += Order.YES }
    /** Try now instead of waiting. */
    fun again() { orders += Order.TRY }
    /** There is a network again, or another one. */
    fun network() { orders += Order.NETWORK }
    /** Ends the line without waiting for it. What a server keeps goes on there. Call it once. */
    override fun close() = synchronized(orders) { closed = true; orders += Order.CLOSE; if (over) session?.close() else session?.let { if (it.exit == null) it.hangup() }; Unit }

    private fun to(s: State) { state = s; onState(this) }
    /** Waits for one of [wanted]. Null if [millis] passed, or if the line was closed. */
    private fun wait(vararg wanted: Order, millis: Long? = null): Order? {
        val end = millis?.let { SystemClock.elapsedRealtime() + it }
        while (!closed) {
            val o = if (end == null) orders.take() else orders.poll(maxOf(0, end - SystemClock.elapsedRealtime()), TimeUnit.MILLISECONDS) ?: return null
            if (o in wanted) return o
        }
        return null
    }

    private fun work() {
        var tries = 0; var was = false
        while (!closed) {
            orders.clear(); if (closed) break
            if (was) to(State.Lost(kept == true, 0)) else to(State.Connecting)
            if (known.find(computer.to) == null) when (val l = known.look(computer.to)) {
                is Look.New -> if (known.vouched(computer.to, l.key)) known.accept(computer.to, l.key) else if (!ask(l.key)) break
                is Look.Unreachable -> { if (!rest(was, l.why, tries++)) break; continue }
                else -> {} // Someone accepted it in the meantime, in another session.
            }
            if (closed) break
            // A login that nobody can agree to would only fail. It waits until the app is on the screen again.
            if (!ready()) { if (was) to(State.Lost(kept == true, null)); if (wait(Order.TRY, Order.NETWORK) == null) break; continue }
            val before = kept; kept = null
            val code = run { was = true; tries = 0 }
            if (closed) break
            // ssh itself says 255 when the line broke or never came to be. All else comes from the server.
            if (code != 255 && code >= 0) return to(State.Ended(code))
            if (kept != null) { orders.clear(); if (!rest(true, null, tries++)) break; continue }
            kept = before
            if ("Permission denied" in early) { ways = NAMED.find(early)?.groupValues?.get(1)?.split(',')?.toSet() ?: emptySet(); to(State.Failed(if (saidNo()) Why.SAID_NO else Why.KEY_NOT_ALLOWED)); was = false; if (wait(Order.TRY) == null) break; continue }
            // It did not get as far as a session. Looking says why.
            when (val l = known.look(computer.to)) {
                is Look.Changed -> { to(State.Changed(l.before, l.now)); if (wait(Order.YES) == null) break; if (l.now == null) { known.forget(computer.to); continue }; if (!ask(l.now)) break }
                is Look.Unreachable -> if (!rest(was, l.why, tries++)) break
                is Look.New -> {}
                // It answers again, so the signal was only gone for a moment.
                Look.Known -> if (!rest(was, null, tries++)) break
            }
        }
        to(State.Ended(0))
    }
    private fun ask(key: HostKey): Boolean { to(State.First(key)); if (wait(Order.YES) == null) return false; known.accept(computer.to, key); return true }

    /** Runs ssh until it ends and gives back its exit code. */
    private fun run(opened: () -> Unit): Int {
        val s = session; val size = s?.size ?: intArrayOf(cols, rows)
        val p = ssh.connect(computer.to, agent, size[0], size[1], ssh.shell(name, token, computer.keepAlive, folder, curious && s == null))
        // The sign comes once, and it may arrive in pieces.
        early.setLength(0)
        val watch = { b: ByteArray, n: Int -> if (kept == null && early.length < 262_144) { early.append(String(b, 0, n, Charsets.ISO_8859_1)); sign.find(early)?.let { if (curious) others = KNOWS(token).findAll(early).map { f -> f.groupValues[1].split(';') }.filter { f -> f.size == 5 }.toList(); kept = it.groupValues[1] == "kept"; early.setLength(0); orders += Order.OPEN } } }
        val end = { _: Int -> orders += Order.END }
        val now = if (s == null) Session(p, cols, rows, tap = watch, onEnd = end).also { session = it } else s.also { it.again(p, watch) }
        if (closed) now.hangup()
        while (true) when (wait(Order.OPEN, Order.END)) {
            Order.OPEN -> { opened(); to(State.Open(SystemClock.elapsedRealtime(), kept == true)) }
            else -> return now.exit ?: 255
        }
    }

    /** Waits until it is time to try again. False if the line was closed. */
    private fun rest(was: Boolean, why: Look.Why?, tries: Int): Boolean {
        if (!was) { to(State.Failed(when (why) { Look.Why.NAME -> Why.NAME; Look.Why.REFUSED -> Why.REFUSED; Look.Why.TIME -> Why.TIME; Look.Why.NO_NETWORK -> Why.NO_NETWORK; else -> Why.OTHER })); return wait(Order.TRY) != null }
        val stays = kept == true
        if (!online()) { to(State.Lost(stays, null)); return wait(Order.TRY, Order.NETWORK) != null }
        val pause = PAUSES[minOf(tries, PAUSES.lastIndex)] * 1000L
        to(State.Lost(stays, SystemClock.elapsedRealtime() + pause)); wait(Order.TRY, Order.NETWORK, millis = pause)
        return !closed
    }
    private companion object { val PAUSES = intArrayOf(1, 2, 4, 8, 15, 30); val NAMED = Regex("Permission denied \\(([a-z0-9,-]*)\\)"); fun KNOWS(word: String) = Regex("\u001b\\]7700;$word;knows;([^\u0007]*)\u0007") }
}
