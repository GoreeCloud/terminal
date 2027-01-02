// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.engine.Frame
import com.goreecloud.terminal.engine.Keys
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.HostKey
import com.goreecloud.terminal.ssh.Line
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Base64

/** The whole app, used the way a person uses it, against the throwaway server. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    private val args = InstrumentationRegistry.getArguments(); private val tool = InstrumentationRegistry.getInstrumentation(); private val context = tool.targetContext
    private val desk get() = (context.applicationContext as App).desk
    private fun <T> main(w: () -> T): T { var r: T? = null; tool.runOnMainSync { r = w() }; @Suppress("UNCHECKED_CAST") return r as T }
    private fun shell(c: String): String = ParcelFileDescriptor.AutoCloseInputStream(tool.uiAutomation.executeShellCommand(c)).bufferedReader().readText()
    private fun run(text: String, answer: String) { val s = main { desk.open.last().line!!.session!! }; s.type(text); s.key(Keys.ENTER); until("$answer, there is ${s.lines(Frame())}") { s.lines(Frame()).any { it.trim() == answer } } }

    @Test fun fromTheFirstStartToAMendedFile() {
        assumeTrue(args.getString("host") != null); val host = args.getString("host")!!; val port = args.getString("port")!!; val user = args.getString("user")!!; val name = "terminal-proof-${System.nanoTime()}.yaml"
        Desk.KEY = "proof"; DeviceKey.find("proof") ?: DeviceKey.make("proof", ask = false)
        if (Build.VERSION.SDK_INT >= 33) tool.uiAutomation.grantRuntimePermission(context.packageName, "android.permission.POST_NOTIFICATIONS")
        val a = tool.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); tool.runOnMainSync { a.setShowWhenLocked(true) }
        try {
            // A computer that nobody has met. SetupTest must run after this test:
            // it vouches for another account on this same disposable SSH endpoint.
            val to = Computer(host, port.toInt(), user)
            val expectedKey = HostKey("ssh-ed25519", Base64.getDecoder().decode(args.getString("hostkey")!!))
            assertNull("the fresh test server has not been accepted", desk.known.find(to))
            assertTrue("the fresh test server has not been vouched for", !desk.known.vouched(to, expectedKey))
            Finger.waits("Which computer first?"); Finger.press("Add a computer"); Finger.write("Address", "ssh -p $port $user@$host"); Finger.press("Name, color and port"); Finger.writeVisible("What you call it", "Home Server"); Finger.press("Connect")
            Finger.waits("Is this really Home Server?"); assertTrue("the code of the server", Finger.nodes().any { it.text?.toString()?.replace(" ", "") == expectedKey.code })
            Finger.press("It matches"); until("the session, it is ${main { desk.open.map { it.state.javaClass.simpleName } }}", 40) { main { desk.open.lastOrNull()?.state is Line.State.Open } }
            // It knows one more computer and says so, once. SetupTest adds it.
            Finger.waits("It knows one more computer"); Finger.press("Open Home Server")
            run("echo hi\$((1+1))", "hi2"); Finger.waits("Connected"); assertTrue("Android knows that a session is open", "Keep" in shell("dumpsys activity services ${context.packageName}"))
            // tmux fills the screen, so only what is seen can be copied. It is marked as private, and it can be taken out of the clipboard again.
            val clip = context.getSystemService(android.content.ClipboardManager::class.java)
            fun clipped() = main { clip.primaryClip?.getItemAt(0)?.text?.toString() }
            val earlier = main { clip.primaryClip }
            Finger.press("Session options"); Finger.waits("A program fills the screen"); assertTrue(!Finger.says("Copy all text")); Finger.picture("app-menu"); Finger.press("Copy what you see"); Finger.waits("copied"); assertTrue("${clipped()}", "hi2" in clipped()!!)
            if (Build.VERSION.SDK_INT >= 33) assertTrue("the preview stays hidden", main { clip.primaryClipDescription!!.extras.getBoolean("android.content.extra.IS_SENSITIVE") })
            Finger.press("Clear it"); until("the clipboard is empty") { clipped() == null }
            // What is typed is found, in the screen of tmux too, and the newest place comes first.
            Finger.press("Session options"); Finger.press("Find in this session"); Finger.write("Find in this session", "HI2"); Finger.waits("1 of 1"); Finger.waits("Found in this session"); Finger.picture("app-find"); Finger.write("Find in this session", "nowhere at all"); Finger.waits("This is not in the session"); Finger.press("Stop finding")
            Finger.press("Session options"); Finger.press("Pick text by hand"); Finger.waits("1 line is picked"); Finger.press("All"); Finger.waits("lines are picked"); Finger.picture("app-pick"); Finger.press("Copy"); Finger.waits("are copied"); assertTrue("hi2" in clipped()!!)
            main { if (earlier != null) clip.setPrimaryClip(earlier) else clip.clearPrimaryClip() }
            // What stands on the app's icon only works with the word that this app put there.
            val c = main { desk.computers.single() }; assertNull(main { desk.fromShortcut(Intent().putExtra("computer", c.id)) }); assertNull(main { desk.fromShortcut(Intent().putExtra("computer", c.id).putExtra("way", "guess")) })
            val icon = context.getSystemService(android.content.pm.ShortcutManager::class.java); assertEquals(listOf<CharSequence?>("Home Server"), icon.dynamicShortcuts.map { it.shortLabel })
            // A new YAML file with a mistake.
            Finger.press("Session options"); Finger.waits("What do you need?"); Finger.press("About Home Server"); Finger.waits("While you work"); Finger.picture("app-computer"); Finger.press("Files"); Finger.waits("New file"); Finger.press("New file"); Finger.write("Name of the new file", name); Finger.press("Make it"); Finger.waits("nothing changed")
            fun write(t: String) { val n = Finger.nodes().first { it.className == "android.widget.EditText" && it.isEditable }; n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, android.os.Bundle().apply { putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, t) }); Thread.sleep(400) }
            write("app:\n  image: a:1\n   port: 80\n  name: x\n"); Finger.press("Save"); Finger.waits("one space too far in"); Finger.picture("app-mistake"); Finger.press("Fix it and save"); Finger.waits(", saved")
            run("clear; md5sum < $name", md5("app:\n  image: a:1\n  port: 80\n  name: x\n") + "  -")
            // Someone else changes another line meanwhile.
            run("sed -i s/a:1/a:2/ $name; echo done1", "done1"); write("app:\n  image: a:1\n  port: 80\n  name: y\n"); Finger.press("Save"); Finger.waits("This file has changed on Home Server"); assertTrue(Finger.says("There now, line 2") && Finger.says("image: a:2") && Finger.says("Yours, line 4") && Finger.says("name: y")); Finger.picture("app-clash"); Finger.press("Keep both changes"); Finger.waits(", saved")
            run("clear; md5sum < $name; rm $name", md5("app:\n  image: a:2\n  port: 80\n  name: y\n") + "  -")
            // Back to the session, and to the list. A tap on a computer goes there at once.
            repeat(3) { Finger.press("Back") }; Finger.waits("Connected"); Finger.press("Open sessions and computers"); Finger.waits("Open now"); Finger.sizes("the list"); Finger.picture("app-list"); assertEquals("its files are closed again", 1, main { desk.open.size })
            Finger.press("Close the list"); main { desk.open.last().line!!.session!!.run { type("exit"); key(Keys.ENTER) } }; until("the session ends") { main { desk.open.isEmpty() } }; Finger.waits("New session"); Finger.press("Home Server"); until("there again with one tap, it is ${main { desk.open.map { it.state.javaClass.simpleName + ((it.state as? Line.State.Failed)?.why ?: "") } }}", 40) { main { desk.open.lastOrNull()?.state is Line.State.Open } }
            // Closed and opened again at once, several times. Nothing of the one before may get in the way.
            repeat(3) { n -> main { desk.close(desk.open.last()); desk.connect(desk.computers.single()) }; until("again at once ($n), it is ${main { desk.open.map { it.state.javaClass.simpleName + ((it.state as? Line.State.Failed)?.why ?: "") } }}", 40) { main { desk.open.lastOrNull()?.state is Line.State.Open } } }; Thread.sleep(2000); run("echo still\$((1+1))", "still2")
        } catch (e: AssertionError) { Finger.picture("app-broken"); throw e }
        finally {
            // Release this disposable test's saved computer before SetupTest starts.
            main { desk.closeAll(); (context.applicationContext as App).nav.home(); desk.computers.toList().forEach(desk::forget) }
            until("the service ends", 15) { "ServiceRecord" !in shell("dumpsys activity services ${context.packageName}") }
            until("the test server is no longer known", 15) { desk.known.find(Computer(host, port.toInt(), user)) == null }
            a.finish(); tool.waitForIdleSync()
        }
    }
    /** An OpenSSH settings file from another computer. */
    @Test fun bringsComputers() {
        Desk.KEY = "proof"; main { desk }; until("the list") { main { desk.loaded } }; var r: Desk.Brought? = null
        val t = "Host vps-one\n  HostName vps.example\n  User sam\n  Port 2222\nHost nobody\n  HostName x.example\nHost again\n  HostName VPS.example\n  User sam\n  Port 2222\n"
        main { desk.bring(t) { r = it } }; until("it is read") { r != null }; assertEquals(1, r!!.added); assertEquals(1, r!!.there); assertEquals(listOf("nobody"), r!!.without)
        val c = main { desk.computers.find { it.name == "VPS One" } }; assertNotNull(c); assertEquals(2222, c!!.to.port); main { desk.forget(c) }; until("it is gone") { main { desk.computers.none { it.name == "VPS One" } } }
    }
    private fun md5(t: String) = java.security.MessageDigest.getInstance("MD5").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }
}
