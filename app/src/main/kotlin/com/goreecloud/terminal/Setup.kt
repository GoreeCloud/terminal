// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.ssh.Code
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.KeyAgent
import com.goreecloud.terminal.ssh.Look
import com.goreecloud.terminal.ssh.Order
import com.goreecloud.terminal.ssh.Talk
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Lets this phone into a computer that does not know it yet: with a password once, through a computer that knows both, or with a code. [then] always gets null if it worked, and otherwise the reason in words. */
class Setup(private val desk: Desk) {
    /** Something that only the person can answer. [who] asks it, in the words [text]. */
    class Ask internal constructor(val who: String, val text: String, val again: Boolean, private val answer: (CharArray?) -> Unit) { fun say(a: CharArray?) = answer(a) }
    /** The question that waits, if there is one. */
    var ask by mutableStateOf<Ask?>(null); private set

    private fun question(who: String, text: String, again: Boolean): CharArray? {
        val done = CountDownLatch(1); var a: CharArray? = null
        desk.show { ask = Ask(who, text, again) { a = it; ask = null; done.countDown() } }
        if (!done.await(3, TimeUnit.MINUTES)) desk.show { ask = null }
        return a
    }

    /** With the password of the person, one time. It is typed into ssh and wiped. It is not kept, and it stands in no log. */
    fun password(c: Saved, word: CharArray, then: (String?) -> Unit) = desk.work {
        var first = true; var wrong = false
        val r = try {
            val w = Talk.word(); val e = Talk(desk.ssh.enter(c.to, Order.letIn(desk.deviceKey().line(Desk.NAME), w)), w).run { q, again ->
                if (first && !CODE.containsMatchIn(q)) { first = false; word.copyOf() } else if (again || "assword" in q && !first) { wrong = true; null } else question(c.name, q, false)
            }
            when { e.has("in") -> null; e.has("no") -> "${c.name} let you in, but did not keep the key. Its folder .ssh may be read-only."; wrong || "Permission denied" in e.said -> "This password was not right."; else -> "It did not work: ${last(e.said)}" }
        } catch (e: Exception) { "It did not work." } finally { word.fill('\u0000') }
        desk.show { then(r) }
    }

    /** [via] knows both. It may need a password or a PIN for its own key, and then the person is asked. */
    fun through(via: Saved, c: Saved, then: (String?) -> Unit) = desk.work {
        val socket = desk.ssh.socket("t${serial.incrementAndGet()}"); var agent: KeyAgent? = null; var no = false
        val r = try {
            desk.near.ask(via.to.host); val k = desk.deviceKey(); agent = KeyAgent(k, socket) { s -> !k.asks || desk.approve.ask("Let this phone into ${c.name}", s) }
            val w = Talk.word(); val e = Talk(desk.ssh.connect(via.to, socket, WIDE, 24, Order.through(c.to, k.line(Desk.NAME), w)), w).run(patience = 100_000) { q, again -> question(via.name, q, again).also { if (it == null) no = true } }
            when {
                e.has("in") -> null; no -> "Nothing was changed."; e.has("no") -> "${c.name} did not keep the key. Its folder .ssh may be read-only."
                "Host key verification failed" in e.said || "host key is known" in e.said -> "${via.name} has never met ${c.name}, so it can’t help."
                "Permission denied" in e.said -> if (agent.saidNo) "You did not agree, so nothing was changed." else "${via.name} was not let into ${c.name} either."
                else -> "It did not work: ${last(e.said)}"
            }
        } catch (e: Exception) { "It did not work." } finally { agent?.close() }
        desk.show { then(r) }
    }

    /** What stood in a code. [asked] comes when the computer waits for a yes. [then] gets the computer if it worked. */
    fun pair(code: Code, asked: () -> Unit, then: (Saved?, String?) -> Unit) = desk.work {
        var c: Computer? = null; var said = ""
        try {
            code.places.firstOrNull { desk.near.blocks(it.host) }?.let { desk.near.ask(it.host) }
            // It may have several addresses, and not each of them leads there from here.
            val tries = code.places.map { p -> FutureTask { try { Socket().use { it.connect(InetSocketAddress(p.host, p.port), 5000) }; true } catch (e: IOException) { false } }.also { t -> thread(isDaemon = true) { t.run() } } }
            c = code.places.filterIndexed { i, _ -> tries[i].get() }.firstOrNull { p -> when (val l = desk.known.look(p, code.kind)) {
                is Look.New -> l.key.code == code.print && true.also { desk.known.accept(p, l.key) }
                is Look.Changed -> l.now?.code == code.print && true.also { desk.known.accept(p, l.now!!) }
                Look.Known -> desk.known.find(p)?.code == code.print
                is Look.Unreachable -> false
            } }
            if (c != null) said = desk.ssh.handOver(c, code.key(), "${desk.deviceKey().line("").trim()};${(Build.MANUFACTURER.replaceFirstChar(Char::uppercaseChar) + " " + Build.MODEL).filter { it in ' '..'~' && it != ';' }.take(40)}") { desk.show(asked) }
        } catch (e: Exception) { said = "" } finally { code.forget() }
        val to = c
        desk.show {
            if (to != null && said == "in") desk.keep(to, code.name) { then(it, null) }
            else then(null, when { to == null -> "${code.name} can’t be reached from here. Is this phone in the same network?"; said == "no" -> "${code.name} said no."; else -> "This code is used up or too old. Let ${code.name} show a new one." })
        }
    }
    private fun last(said: String) = said.lines().lastOrNull { it.isNotBlank() }?.trim()?.take(160) ?: "the connection ended."

    private companion object { val serial = AtomicInteger(); const val WIDE = 500; val CODE = Regex("code|token|factor|otp", RegexOption.IGNORE_CASE) }
}
