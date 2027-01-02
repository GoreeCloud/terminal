// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import com.goreecloud.terminal.engine.Program
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * What a server is told while a phone is set up. Everything runs in plain sh, whatever shell the person uses there, and
 * only ever touches ~/.ssh/authorized_keys. No single quote may appear in here, because the whole order stands between two.
 */
internal object Order {
    private val KEY = Regex("(ecdsa-sha2-nistp256|ssh-ed25519) [A-Za-z0-9+/=]+ [A-Za-z0-9@._-]+")
    private fun sign(word: String, what: String) = "printf \"\\033]7700;$word;$what\\007\""
    private fun sh(order: String) = "sh -c '$order'".also { require('\'' !in order) }

    /** Adds [key] to the keys that may come in, once. A last line without an end is ended first, or both keys would be lost. */
    private fun put(key: String): String {
        require(key.matches(KEY)) { "this is not a public key" }
        return "umask 077; d=~/.ssh; f=\"\$d/authorized_keys\"; mkdir -p \"\$d\" && touch \"\$f\" && chmod 600 \"\$f\" && { grep -qxF \"$key\" \"\$f\" || { [ -z \"\$(tail -c 1 \"\$f\")\" ] || echo >> \"\$f\"; echo \"$key\" >> \"\$f\"; }; } && { command -v restorecon >/dev/null 2>&1 && restorecon -R \"\$d\" 2>/dev/null; grep -qxF \"$key\" \"\$f\"; }"
    }
    /** For a person who runs it by hand. It can be run twice without harm. */
    fun copy(key: String) = sh(put(key))
    /** The same, and it says with a sign how it went. [word] keeps other output from posing as that sign. */
    fun letIn(key: String, word: String) = "exec " + sh("if ${put(key)}; then ${sign(word, "in")}; exit 0; else ${sign(word, "no")}; exit 1; fi")

    // Every name in the settings of ssh there, and what ssh itself makes of it.
    private const val NAMES = "l=\$(cat ~/.ssh/config ~/.ssh/config.d/* 2>/dev/null | tr \"\\t=,\\r\" \"    \" | while read -r k r; do case \$k in ([Hh][Oo][Ss][Tt]) echo \"\$r\";; esac; done); set -f; n=0; "
    private const val EACH = "case \$a in (*[!A-Za-z0-9._-]*|-*) continue;; esac; n=\$((n+1)); [ \$n -le 30 ] || break; h=; u=; p=; j=; while read -r k v; do case \$k in (hostname) h=\$v;; (user) u=\$v;; (port) p=\$v;; (proxyjump|proxycommand) [ \"\$v\" = none ] || j=1;; esac; done <<X\n\$(ssh -G -- \"\$a\" 2>/dev/null </dev/null)\nX\n"
    /** Which other computers a server knows, and how it recognizes them. What can only be reached through a third one is left out. It goes before another order. */
    fun others(word: String) = NAMES + "for a in \$l; do " + EACH + "[ -n \"\$h\" ] && [ -n \"\$u\" ] && [ -z \"\$j\" ] && [ \"\$u\" != git ] || continue; w=\$h; [ \"\$p\" = 22 ] || w=\"[\$h]:\$p\"; " +
        "k=\$({ ssh-keygen -F \"\$w\"; ssh-keygen -F \"\$w\" -f /etc/ssh/ssh_known_hosts; } 2>/dev/null | grep -E \"ssh-ed25519|ecdsa-sha2\" | cut -c 1-600 | tr \"\\n\" \",\"); " +
        "printf \"\\033]7700;$word;knows;%s;%s;%s;%s;%s\\007\" \"\$a\" \"\$u\" \"\$h\" \"\$p\" \"\$k\"; done; set +f; "

    /** A server that is let into [to] lets this phone in there too. It uses the name that it has for [to], because that one knows the right key. */
    fun through(to: Computer, key: String, word: String): String {
        // The inner order travels as numbers, so that no shell on the way reads it.
        val inner = letIn(key, word).toByteArray().joinToString("") { "\\%03o".format(it.toInt() and 255) }
        return "exec " + sh(NAMES + "t=; for a in \$l; do " + EACH + "[ \"\$h\" = \"${to.host}\" ] && [ \"\$u\" = \"${to.user}\" ] && [ \"\$p\" = ${to.port} ] && t=\"\$t \$a\"; done; i=\"\$(printf \"$inner\")\"; n=0; for a in \${t:--}; do n=\$((n+1)); [ \$n -le 3 ] || break; " +
            "if [ \"\$a\" = - ]; then set -- -l \"${to.user}\" -p ${to.port} -- \"${to.host}\"; else set -- -- \"\$a\"; fi; ssh -tt -o StrictHostKeyChecking=yes -o NumberOfPasswordPrompts=3 -o ConnectTimeout=15 \"\$@\" \"\$i\" && exit 0; done; exit 1")
    }
}

/** A program that may ask a person for something, such as a password. It reads what is printed, and knows a question by the silence after it. */
internal class Talk(private val program: Program, word: String) {
    /** [signs] are the words after ours, without the word itself. [said] is everything else, without colors. */
    class End(val signs: List<List<String>>, val said: String) { fun has(s: String) = signs.any { it[0] == s } }
    private val sign = Regex("\u001b\\]7700;$word;([^\u0007]*)\u0007")
    private val pieces = LinkedBlockingQueue<ByteArray>()

    /** [answer] gets a question, and whether it was just asked before. Null ends it. The answer is wiped after it was typed. Not for the main thread. */
    fun run(patience: Long = 40_000, answer: (question: String, again: Boolean) -> CharArray?): End {
        thread(name = "talk", isDaemon = true) { val b = ByteArray(8192); while (true) { val n = program.read(b); if (n < 0) break; pieces += b.copyOf(n) }; program.await(); pieces += OVER }
        val all = StringBuilder(); var seen = 0; var last = System.nanoTime(); var before = ""
        while (true) {
            val b = pieces.poll(QUIET, TimeUnit.MILLISECONDS)
            if (b === OVER) break
            if (b != null) { all.append(String(b, Charsets.ISO_8859_1)); last = System.nanoTime(); if (all.length > MUCH) { program.hangup(true); break }; continue }
            val q = question(all.substring(seen))
            if (q != null) {
                val a = answer(q, q == before)
                if (a == null) { program.hangup(true); break }
                before = q; seen = all.length
                val t = Charsets.UTF_8.encode(java.nio.CharBuffer.wrap(a)); val typed = ByteArray(t.remaining() + 1); t.get(typed, 0, typed.size - 1); typed[typed.size - 1] = '\n'.code.toByte()
                program.write(typed); typed.fill(0); if (t.hasArray()) t.array().fill(0); a.fill('\u0000'); last = System.nanoTime()
            } else if ((System.nanoTime() - last) / 1_000_000 > patience) { program.hangup(true); break }
        }
        return End(sign.findAll(all).map { it.groupValues[1].split(';') }.toList(), plain(all.toString()).takeLast(4000))
    }
    private fun question(rest: String): String? = plain(rest).substringAfterLast('\n').substringAfterLast('\r').trim().takeIf { it.length in 2..300 && (it.endsWith(':') || it.endsWith('?')) }

    companion object {
        private val OVER = ByteArray(0); private const val QUIET = 350L; private const val MUCH = 300_000
        private val DRESS = Regex("\u001b\\][^\u0007\u001b]*(\u0007|\u001b\\\\)|\u001b\\[[0-?]*[ -/]*[@-~]|\u001b[()][A-Z0-9]|\u001b[=>78]|[\u0000-\u0008\u000b\u000c\u000e-\u001a\u001c-\u001f\u007f]")
        /** Text as a person reads it. A server must not be able to paint over the app with it. */
        fun plain(raw: String): String = String(raw.replace(DRESS, "").toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
        fun word(): String = ByteArray(12).also(java.security.SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
