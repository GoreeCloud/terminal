// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import android.content.Context
import com.goreecloud.terminal.engine.Program
import com.goreecloud.terminal.files.Sftp
import java.io.File

/** Where a connection goes. */
data class Computer(val host: String, val port: Int, val user: String) {
    init {
        // These become words in a settings file and on a command line, so only what a name can hold is let through.
        require(host.isNotEmpty() && host.length < 254 && host.matches(Regex("[A-Za-z0-9_:%][A-Za-z0-9._:%-]*"))) { "this is not the name or address of a computer" }
        require(user.isNotEmpty() && user.length < 65 && user.matches(Regex("[A-Za-z0-9_][A-Za-z0-9._@\\\\-]*"))) { "this is not a user name" }
        require(port in 1..65535) { "a port is a number from 1 to 65535" }
    }
}

/** Starts the OpenSSH client that is part of this app. */
class Ssh(context: Context) {
    // Android only runs programs that were installed with the app, and those are named like libraries.
    private val program = File(context.applicationInfo.nativeLibraryDir, "libssh_client.so")
    private val home = File(context.noBackupFilesDir, "ssh").apply { mkdirs() }
    /** Host keys that the person has accepted, in OpenSSH's own format. */
    val knownHosts = File(home, "known_hosts").apply { if (!exists()) createNewFile() }
    fun socket(name: String) = File(home, "agent-$name")
    /** Takes away what is left of sessions from before, when nothing is open yet. */
    fun tidy() { home.listFiles { f -> Regex("(agent|config)-[sft][0-9]+|(enter|once|said|look).*").matches(f.name) }?.forEach { it.delete() } }
    private val surroundings = mapOf("TERM" to "xterm-256color", "COLORTERM" to "truecolor", "LANG" to "C.UTF-8", "HOME" to home.path, "PATH" to "/system/bin", "SHELL" to "/system/bin/sh")

    fun version(): String = ProcessBuilder(program.path, "-V").redirectErrorStream(true).start().run { inputStream.bufferedReader().readText().trim().also { waitFor() } }

    /**
     * Opens a session. An unknown or changed computer is refused, because the app asks about it before it comes here.
     * With [command], the server runs that instead of a shell.
     */
    fun connect(to: Computer, agent: File, cols: Int, rows: Int, command: String? = null): Program {
        val argv = mutableListOf(program.path, "-F", written(agent).path, "-p", to.port.toString(), "-l", to.user, "-tt", "--", to.host)
        if (command != null) argv += command
        return Program.start(argv, surroundings, cols, rows)
    }
    /**
     * What the server runs for a session. With tmux, the work goes on when the line breaks, and the same [name] leads back
     * to it. Which of the two it is comes back as a sign that only this app reads. [token] keeps other output from posing as it.
     * With [folder], it starts there. A path can hold any letter, so it travels as numbers that no shell reads as a command.
     */
    internal fun shell(name: String, token: String, keep: Boolean, folder: String? = null, others: Boolean = false): String {
        require(listOf(name, token).all { it.matches(Regex("[A-Za-z0-9-]+")) }) { "this name would be read as a command" }
        fun sign(w: String) = "printf \"\\033]7700;$token;$w\\007\""
        val plain = "${sign("plain")}; exec \"\${SHELL:-/bin/sh}\" -l"
        val go = folder?.let { f -> "cd \"$(printf \"" + f.toByteArray().joinToString("") { "\\%03o".format(it.toInt() and 255) } + "\")\"; " } ?: ""
        return "exec sh -c '" + (if (others) Order.others(token) else "") + go + (if (keep) "if command -v tmux >/dev/null 2>&1; then ${sign("kept")}; exec tmux -u new-session -A -s $name; fi; " else "") + plain + "'"
    }
    /** Runs [command] after a login with what the person types, and not with a key. The computer has to be known already, so no password goes to a stranger. */
    internal fun enter(to: Computer, command: String): Program {
        val f = File(home, "enter").apply { writeText(settings(null).replace("PreferredAuthentications publickey", "PreferredAuthentications password,keyboard-interactive\nPubkeyAuthentication no\nNumberOfPasswordPrompts 1").replace("PasswordAuthentication no", "PasswordAuthentication yes").replace("KbdInteractiveAuthentication no", "KbdInteractiveAuthentication yes")) }
        return Program.start(listOf(program.path, "-F", f.path, "-p", to.port.toString(), "-l", to.user, "-tt", "--", to.host, command), surroundings, WIDE, 24)
    }
    /** Hands [line] over with a key that works once, and gives back what the computer answered last. [asked] comes when a person has to agree there. */
    internal fun handOver(to: Computer, key: String, line: String, asked: () -> Unit): String {
        val once = File.createTempFile("once", null, home); val set = File.createTempFile("enter", null, home); val said = File.createTempFile("said", null, home)
        try {
            once.setReadable(false, false); once.setReadable(true, true); once.writeText(key)
            set.writeText(settings(null).replace("IdentityFile none", "IdentityFile ${quoted(once)}\nIdentitiesOnly yes"))
            val p = start(said, listOf("-F", set.path, "-T", "-p", to.port.toString(), "-l", to.user, "--", to.host, "add")); var last = ""
            try { p.outputStream.use { it.write("$line\n".toByteArray()) }; p.inputStream.bufferedReader().forEachLine { l -> last = l.trim(); if (last == "asked") asked() } } catch (e: java.io.IOException) { } finally { p.destroy() }
            return last
        } finally { once.delete(); set.delete(); said.delete() }
    }
    /** Opens the files of a computer. The same rules hold as for a session. */
    fun files(to: Computer, agent: File): Sftp =
        File.createTempFile("said", null, home).let { said -> Sftp(start(said, listOf("-F", written(agent).path, "-T", "-p", to.port.toString(), "-l", to.user, "-s", "--", to.host, "sftp")), said) }
    /**
     * Asks a computer for its host key, without signing in and without sending a user name that means anything.
     * What it says goes into [into]. The answer is what ssh complained about. At a lower level, ssh would not say that a
     * server no longer has the kind of key that is known, and that is a warning sign.
     */
    internal fun ask(to: Computer, into: File, types: String?): String {
        val o = mutableListOf("-F", "none", "-T", "-p", to.port.toString(), "-l", "terminal")
        for (s in listOf("UserKnownHostsFile=${quoted(into)}", "GlobalKnownHostsFile=none", "StrictHostKeyChecking=accept-new", "UpdateHostKeys=no", "HashKnownHosts=no", "VerifyHostKeyDNS=no",
            "PreferredAuthentications=none", "PubkeyAuthentication=no", "PasswordAuthentication=no", "KbdInteractiveAuthentication=no", "BatchMode=yes", "IdentityAgent=none", "IdentityFile=none",
            "ConnectTimeout=15", "LogLevel=INFO") + listOfNotNull(types?.let { "HostKeyAlgorithms=$it" })) { o += "-o"; o += s }
        val said = File.createTempFile("said", null, home)
        try {
            val p = start(said, o + listOf("--", to.host, "exit")); p.outputStream.close()
            if (!p.waitFor(25, java.util.concurrent.TimeUnit.SECONDS)) { p.destroyForcibly(); p.waitFor() }
            return said.readText().take(4000)
        } finally { said.delete() }
    }
    // What ssh complains about goes into a file, so that reading it never has to happen at the same time as waiting for ssh to end.
    private fun start(said: File, args: List<String>): Process = ProcessBuilder(listOf(program.path) + args).redirectError(said).apply { environment().clear(); environment().putAll(surroundings) }.start()
    // Each agent has settings of its own. Otherwise two sessions that start together could use each other's key.
    private fun written(agent: File) = File(home, agent.name.replaceFirst("agent-", "config-")).apply { writeText(settings(agent)) }
    internal fun settings(agent: File?) = """
        Host *
        StrictHostKeyChecking yes
        UserKnownHostsFile ${quoted(knownHosts)}
        GlobalKnownHostsFile none
        UpdateHostKeys no
        VerifyHostKeyDNS no
        IdentityAgent ${agent?.let(::quoted) ?: "none"}
        IdentityFile none
        PreferredAuthentications publickey
        PasswordAuthentication no
        KbdInteractiveAuthentication no
        ForwardAgent no
        ForwardX11 no
        PermitLocalCommand no
        ControlMaster no
        EscapeChar none
        ConnectTimeout 15
        ServerAliveInterval 15
        ServerAliveCountMax 4
        TCPKeepAlive yes
        LogLevel ERROR
    """.trimIndent() + "\n"
    private companion object { /** So that no question breaks in the middle. */ const val WIDE = 500 }
    private fun quoted(f: File): String { require('"' !in f.path && '\n' !in f.path); return "\"${f.path.replace("%", "%%")}\"" }
}
