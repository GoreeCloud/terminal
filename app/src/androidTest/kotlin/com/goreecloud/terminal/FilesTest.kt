// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.engine.Session
import com.goreecloud.terminal.files.Refused
import com.goreecloud.terminal.files.Sftp
import com.goreecloud.terminal.files.TextFile
import com.goreecloud.terminal.files.TextFile.Saved
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.KeyAgent
import com.goreecloud.terminal.ssh.Ssh
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** Opens, changes and saves files on a disposable server. */
@RunWith(AndroidJUnit4::class)
class FilesTest {
    private val args = InstrumentationRegistry.getArguments()
    private val ssh = Ssh(InstrumentationRegistry.getInstrumentation().targetContext)
    private val server get() = Computer(args.getString("host")!!, args.getString("port")!!.toInt(), args.getString("user")!!)
    private fun trust() = ssh.knownHosts.writeText("[${server.host}]:${server.port} ssh-ed25519 ${args.getString("hostkey")}\n")
    /** Runs something on the server and gives back what it printed. */
    private fun there(command: String): String = KeyAgent(DeviceKey.find("proof")!!, ssh.socket("r")).use { _ -> Session(ssh.connect(server, ssh.socket("r"), 200, 50, command), 200, 50).use { s -> until("the end", 30) { s.exit != null }; assertEquals(command, 0, s.exit); s.lines().joinToString("\n").trim() } }
    private fun files(work: (Sftp, String) -> Unit) {
        assumeTrue(args.getString("host") != null); trust()
        val dir = there("mktemp -d /tmp/gc-terminal-files.XXXXXX")
        try { KeyAgent(DeviceKey.find("proof")!!, ssh.socket("f")).use { ssh.files(server, ssh.socket("f")).use { work(it, dir) } } } finally { there("chmod -R u+w $dir; rm -rf $dir") }
    }
    private val yaml = "services:\n  drive:\n    image: drive:0.4.2\n    environment:\n      LANGUAGE: en\n"

    @Test fun editsAFile() = files { f, d ->
        there("printf '%s' '$yaml' > $d/compose.yaml; chmod 640 $d/compose.yaml; ln $d/compose.yaml $d/hard; ln -s compose.yaml $d/soft")
        val before = there("stat -c '%i %a %u %g' $d/compose.yaml")
        val t = TextFile.open(f, "$d/soft"); assertEquals("a link leads to its file", "compose.yaml", t.name); assertEquals(yaml, t.text); assertTrue(t.writable)
        val new = yaml.replace("0.4.2", "0.4.3") + "      MAX: 4096 # \u00fc \ud83d\ude80\n"
        assertEquals(Saved.Done, t.save(new)); assertEquals(new, t.text)
        assertEquals("the same file with the same rights and owner", before, there("stat -c '%i %a %u %g' $d/compose.yaml")); assertEquals("/", there("cmp $d/compose.yaml $d/hard && test -L $d/soft && echo /"))
        assertEquals("shorter: nothing of the old end is left", Saved.Done, t.save("a: 1\n")); assertArrayEquals("a: 1\n".toByteArray(), f.read("$d/compose.yaml", 99))
        assertEquals("empty", Saved.Done, t.save("")); assertEquals(0, f.look("$d/compose.yaml").size)
        assertEquals("no copy is left behind", listOf("compose.yaml", "hard", "soft"), f.list(d).map { it.name })
    }
    @Test fun nothingIsOverwritten() = files { f, d ->
        f.create("$d/a.yaml", yaml.toByteArray(), 384)
        val t = TextFile.open(f, "$d/a.yaml"); there("sed -i 's/0.4.2/0.4.3/' $d/a.yaml")
        val mine = yaml.replace(": en", ": de"); val c = t.save(mine) as Saved.Clash
        assertEquals("nothing was written", yaml.replace("0.4.2", "0.4.3"), String(f.read("$d/a.yaml", 999))); assertEquals(yaml.replace("0.4.2", "0.4.3").replace(": en", ": de"), c.both); assertEquals(5, c.mineAt); assertEquals(3, c.theirsAt)
        there("sed -i '1i # again' $d/a.yaml") // It changes once more while the person decides.
        assertTrue("an older answer does not count", t.save(c.both!!, over = c.theirs) is Saved.Clash)
        val again = t.save(mine) as Saved.Clash; assertEquals(Saved.Done, t.save(again.both!!, over = again.theirs)); assertEquals("de:0.4.3:# again", there("echo $(grep -o 'de$' $d/a.yaml):$(grep -o '0.4.3' $d/a.yaml):$(head -1 $d/a.yaml)"))
        there("sed -i 's/de$/fr/' $d/a.yaml"); assertNull("the same place", (t.save(t.text.replace("de\n", "it\n")) as Saved.Clash).both)
        there("rm $d/a.yaml"); try { t.save("x"); fail("the file is gone") } catch (e: Refused) { assertTrue(e.missing) }
    }
    @Test fun keepsTheFormOfAFile() = files { f, d ->
        fun form(name: String, bytes: ByteArray, shown: String, new: String, want: ByteArray) { f.create("$d/$name", bytes, null); val t = TextFile.open(f, "$d/$name"); assertEquals(shown, t.text); assertEquals(Saved.Done, t.save(new)); assertArrayEquals(name, want, f.read("$d/$name", 9999)) }
        form("windows.yaml", "a: 1\r\nb: 2\r\n".toByteArray(), "a: 1\nb: 2\n", "a: 1\nc: 3\nb: 2\n", "a: 1\r\nc: 3\r\nb: 2\r\n".toByteArray())
        form("marked.json", "\uFEFF{}".toByteArray(), "{}", "[]", "\uFEFF[]".toByteArray())
        form("mixed.txt", "a\r\nb\n".toByteArray(), "a\r\nb\n", "a\r\nb\nc", "a\r\nb\nc".toByteArray()); form("no end", "a".toByteArray(), "a", "b", "b".toByteArray())
        form(".env", "A='x y'\n".toByteArray(), "A='x y'\n", "A='\"\$(x)`'\n", "A='\"\$(x)`'\n".toByteArray())
        val big = "line of a large file\n".repeat(60_000); f.create("$d/big", big.toByteArray(), null); val t = TextFile.open(f, "$d/big"); val from = System.nanoTime(); assertEquals(Saved.Done, t.save(big + "end")); report("saved ${big.length / 1000} KB in ${(System.nanoTime() - from) / 1_000_000} ms")
    }
    @Test fun whatIsRefused() = files { f, d ->
        fun no(what: String, kind: Class<out IOException>) { try { TextFile.open(f, "$d/$what"); fail(what) } catch (e: IOException) { assertEquals(what, kind, e.javaClass) } }
        f.create("$d/picture", byteArrayOf(-119, 80, 78, 71, 0, 1), null); f.create("$d/latin", byteArrayOf(103, 114, -4, 110), null); f.create("$d/zero", "a\u0000b".toByteArray(), null)
        there("head -c 2000001 /dev/zero | tr '\\0' x > $d/large; mkdir $d/folder; mkfifo $d/pipe; echo a > $d/locked; chmod 400 $d/locked; echo a > $d/closed; chmod 000 $d/closed")
        no("picture", TextFile.NotText::class.java); no("latin", TextFile.NotText::class.java); no("zero", TextFile.NotText::class.java); no("large", Sftp.TooLarge::class.java); no("folder", TextFile.NotFile::class.java); no("pipe", TextFile.NotFile::class.java); no("nothing", Refused::class.java); no("closed", Refused::class.java)
        val t = TextFile.open(f, "$d/locked"); assertFalse("only for reading", t.writable); try { t.save("b"); fail("a locked file was changed") } catch (e: Refused) { assertTrue(e.forbidden) }; assertEquals("a\n", String(f.read("$d/locked", 9)))
        try { f.create("$d/locked", ByteArray(0), null); fail("a new file took the place of an old one") } catch (_: Refused) {}
    }
    @Test fun aFolderThatIsLocked() = files { f, d ->
        there("mkdir $d/x; echo a > $d/x/a.txt; chmod 500 $d/x"); val t = TextFile.open(f, "$d/x/a.txt"); assertEquals(Saved.Done, t.save("b\n")); assertEquals("b", there("cat $d/x/a.txt"))
    }
    @Test fun lists() = files { f, d ->
        there("cd $d; mkdir data Zoo; touch -- b.yaml A.yaml '.env' 'with space' 'quote\"' '-rf'; touch -- \"\$(printf 'bad\\377')\"; mkdir many; cd many; seq 1 3000 | xargs touch")
        val l = f.list(d); assertEquals(listOf("data", "many", "Zoo", "-rf", ".env", "A.yaml", "b.yaml", "quote\"", "with space"), l.map { it.name }); assertTrue(l[0].folder); assertFalse(l[4].folder)
        assertEquals(3000, f.list("$d/many").size); assertEquals("/", f.real("/")); assertTrue(f.real(".").startsWith("/"))
        TextFile.open(f, "$d/-rf").let { assertEquals(Saved.Done, it.save("x")) }; assertEquals("new.yaml", TextFile.create(f, "$d/new.yaml").name)
        try { f.list("$d/nothing"); fail("a folder that is not there") } catch (e: Refused) { assertTrue(e.missing) }
    }
    @Test fun anUnknownComputerShowsNoFiles() { assumeTrue(args.getString("host") != null); ssh.knownHosts.writeText(""); KeyAgent(DeviceKey.find("proof")!!, ssh.socket("f")).use { a -> try { ssh.files(server, ssh.socket("f")); fail("it was let in") } catch (e: IOException) { assertTrue(e.message, "verification failed" in e.message!!) }; assertEquals(0, a.used) } }
}
