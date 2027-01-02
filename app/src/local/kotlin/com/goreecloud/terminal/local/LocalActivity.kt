// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.local

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import com.goreecloud.terminal.ClipActivity

/** The one window of GoreeCloud Terminal. */
class LocalActivity : ClipActivity("Terminal") {
    private val tabs get() = (application as LocalApp).tabs
    // Android answers only one question at a time.
    private val questions = ArrayDeque<String>(); private var asking: String? = null
    private val permit = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (asking == Tabs.NEAR) tabs.answered(); asking = null; next() }
    private fun question(p: String) { if (p != asking && p !in questions) questions += p; next() }
    private fun next() { if (asking == null) questions.removeFirstOrNull()?.let { asking = it; permit.launch(it) } }
    private val near: () -> Unit = { question(Tabs.NEAR) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the clock and the signs beside it are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // What is printed here is nobody's business in the list of recent apps. Before Android 13, only the whole window can be kept out of it.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false) else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { LocalPages(tabs, this) { notices() } }
    }
    override fun onResume() { super.onResume(); tabs.near = near }
    override fun onPause() { if (tabs.near === near) tabs.near = null; super.onPause() }
    /** The sign that says how many sessions are open. It is asked for once, after the first tab is there. */
    private fun notices() {
        val p = getPreferences(MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !p.getBoolean("notices", false)) { p.edit { putBoolean("notices", true) }; question(Manifest.permission.POST_NOTIFICATIONS) }
    }
}
