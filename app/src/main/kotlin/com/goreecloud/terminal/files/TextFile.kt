// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.files

import com.goreecloud.terminal.core.Merge
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.SecureRandom

/** A text file on another computer that is open for editing. [text] always has plain line ends. What the file had comes back when it is saved. */
class TextFile private constructor(private var sftp: Sftp, val path: String, val writable: Boolean, private var original: ByteArray, private val shape: Shape) {
    val name = path.substringAfterLast('/')
    /** The text as it was opened or last saved. */
    var text = shape.read(original); private set

    private class Shape(val mark: Boolean, val windows: Boolean) {
        fun read(b: ByteArray): String = strict(b).removePrefix(MARK).let { if (windows) it.replace("\r\n", "\n") else it }
        fun write(t: String): ByteArray = ((if (mark) MARK else "") + if (windows) t.replace("\n", "\r\n") else t).toByteArray()
    }
    /** The connection was made anew, so it goes on over [to]. */
    internal fun moved(to: Sftp) { sftp = to }
    sealed interface Saved {
        data object Done : Saved
        /** Someone else has changed the file since it was opened. Nothing was written. [both] joins the two, if they are in different places. */
        class Clash(val theirs: String, val both: String?, val mineAt: Int, val theirsAt: Int) : Saved
        /** It was written, but reading it back showed something else. The whole text lies in [copy]. */
        class Broken(val copy: String?) : Saved
    }
    /** Saves [new]. Nothing is overwritten that this app has not seen. With [over], what is there now may be [over] instead of what was opened. */
    fun save(new: String, over: String? = null): Saved {
        val data = shape.write(new)
        val there = sftp.read(path, LIMIT)
        if (!there.contentEquals(original)) {
            val theirs = shape.read(there)
            if (theirs != over) return Merge.read(text, new, theirs).use { m -> Saved.Clash(theirs, if (m.clash()) null else m.text(), m.mine().toInt(), m.theirs().toInt()) }
        }
        // First a whole copy beside it, that only this person may read. If the signal is lost now, nothing is lost.
        val copy = path.substringBeforeLast('/') + "/." + name.take(180) + ".terminal-" + random()
        val beside = try { sftp.create(copy, data, 384); true } catch (e: Refused) { false } // 0600. Some people may change a file but not its folder.
        sftp.fill(path, data, copy.takeIf { beside })
        if (!sftp.read(path, LIMIT + 1).contentEquals(data)) return Saved.Broken(copy.takeIf { beside })
        if (beside) sftp.remove(copy)
        original = data; text = new
        return Saved.Done
    }

    class NotText : java.io.IOException("this is not a text file")
    class NotFile : java.io.IOException("this is not a file")
    companion object {
        /** More than this is no longer comfortable on a phone. */
        const val LIMIT = 2_000_000
        private const val MARK = "\uFEFF"
        fun open(sftp: Sftp, path: String): TextFile {
            val real = sftp.real(path) // A link stays a link: its target is edited.
            val a = sftp.look(real)
            if (!a.file) throw NotFile()
            if (a.size > LIMIT) throw Sftp.TooLarge()
            val b = sftp.read(real, LIMIT); val t = strict(b)
            val ends = t.count { it == '\n' }
            return TextFile(sftp, real, sftp.writable(real), b, Shape(t.startsWith(MARK), ends > 0 && Regex("\r\n").findAll(t).count() == ends))
        }
        /** Makes an empty file and opens it. */
        fun create(sftp: Sftp, path: String): TextFile { sftp.create(path, ByteArray(0), null); return open(sftp, path) }
        private fun strict(b: ByteArray): String {
            val t = try { Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString() } catch (e: CharacterCodingException) { throw NotText() }
            if ('\u0000' in t) throw NotText()
            return t
        }
        private fun random() = ByteArray(6).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
    }
}
