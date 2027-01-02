// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.goreecloud.terminal.Finger
import com.goreecloud.terminal.lines
import com.goreecloud.terminal.until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The whole app, used like a person uses it. */
@RunWith(AndroidJUnit4::class)
class LocalAppTest {
    private val tool = InstrumentationRegistry.getInstrumentation(); private val app get() = tool.targetContext.applicationContext as LocalApp
    @Test fun fromTheFirstStartToATool() {
        if (android.os.Build.VERSION.SDK_INT >= 33) tool.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val a = tool.startActivitySync(Intent(app, LocalActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            if (app.tabs.debian.state !is Debian.State.Ready) { Finger.waits("A computer inside your phone"); Finger.press("Open it") }
            Finger.waits("This phone", 240); val t = app.tabs.here!!; until({ "a prompt: ${t.session.lines()}" }, 30) { t.session.lines().any { it.startsWith("❯") } }
            t.session.type("echo hi > letter.txt; cat letter.txt\n"); until("it answers") { t.session.lines().any { it == "hi" } }; Finger.picture("local-app-session")
            Finger.press("Session options"); Finger.waits("Copy all text"); assertTrue("there is no page for the phone", !Finger.says("About This phone")); Finger.press("Find in this session"); Finger.write("Find in this session", "letter"); Finger.waits("of "); Finger.press("Stop finding")
            t.session.type("su\n"); Finger.waits("You are the boss"); Finger.picture("local-app-root"); Finger.press("Open as root"); Finger.waits("Root, inside Terminal"); val r = app.tabs.here!!; assertEquals(Debian.Who.ROOT, r.who)
            until({ "a prompt for root: ${r.session.lines()}" }, 30) { r.session.lines().any { it.startsWith("#") } }; r.session.type("apt install -y sl\n"); until({ "apt is done: ${r.session.results()} ${r.session.lines()}" }, 180) { r.session.results().any { "apt install" in it.first && it.second.isNotEmpty() } }; assertTrue("${r.session.results()}", r.session.results().last().second.startsWith("Done")); Finger.picture("local-app-apt")
            Finger.press("Open tabs and places"); Finger.waits("Places"); Finger.picture("local-app-sidebar"); Finger.press("Tools"); Finger.waits("Ready from the start"); Finger.write("Find a tool", "figlet"); Finger.waits("Add figlet", 120); Finger.press("Add figlet"); until("figlet is there", 180) { "figlet" in app.tabs.debian.installed() }; Finger.waits("Ready", 30); Finger.picture("local-app-tools"); Finger.press("Back"); Finger.waits("Root, inside Terminal")
        } finally { tool.runOnMainSync { app.tabs.closeAll() }; a.finish() }
    }
}
