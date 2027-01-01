// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import com.goreecloud.terminal.engine.Session
import com.goreecloud.terminal.ui.SessionScreen
import com.goreecloud.terminal.ui.TerminalView

/** Shows a session or a screen that a test has started. Nothing else can open it. */
class ProofActivity : ComponentActivity() {
    lateinit var view: TerminalView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); keepOutOfForms()
        val s = show; val p = page; if (s == null && p == null) return finish()
        // The session is always dark, so the clock and the signs beside it are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // A test can run while the phone lies locked on a desk. It only ever shows its own text.
        setShowWhenLocked(true); setTurnScreenOn(true)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE.takeIf { secure } ?: 0, WindowManager.LayoutParams.FLAG_SECURE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { if (p != null) p() else SessionScreen(name, "Engine test", s!!) { view = it } }
    }
    companion object { @Volatile var show: Session? = null; @Volatile var page: (@Composable () -> Unit)? = null; @Volatile var name = ""; @Volatile var secure = true }
}
