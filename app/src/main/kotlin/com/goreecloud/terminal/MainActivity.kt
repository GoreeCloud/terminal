// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.edit
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

/** The one window of the app. */
class MainActivity : ComponentActivity(), Asks {
    private val desk get() = (application as App).desk
    private val nav get() = (application as App).nav
    private val scope = MainScope()
    // Android answers only one question at a time, and drops a second one without a word.
    private val questions = ArrayDeque<Pair<String, () -> Unit>>(); private var asking: Pair<String, () -> Unit>? = null
    private val permit = registerForActivityResult(ActivityResultContracts.RequestPermission()) { val a = asking; asking = null; if (questions.none { it.first == NEAR }) desk.near.answered(); a?.second?.invoke(); next() }
    private fun question(p: String, then: () -> Unit = {}) { questions += p to then; next() }
    private fun next() { if (asking == null) questions.removeFirstOrNull()?.let { asking = it; permit.launch(it.first) } }
    /** Asks for [p], and goes on with [then] only after a yes. After two times "no", Android does not ask any more. Then only its settings can change it. */
    private fun need(p: String, then: () -> Unit) {
        if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) return then()
        val before = shouldShowRequestPermissionRationale(p)
        question(p) { if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) then() else if (!before && !shouldShowRequestPermissionRationale(p)) startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))) }
    }
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) desk.work { bring(uri) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is always dark, so the clock and the signs beside it are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // What a server prints is nobody's business in the list of recent apps. Before Android 13, only the whole window can be kept out of it.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false) else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { Pages(desk, nav, this) }
        if (savedInstanceState == null) take(intent)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }
    /** A computer that was chosen on the app's icon. */
    private fun take(i: Intent?) {
        if (i == null || !i.hasExtra("computer")) return
        scope.launch { snapshotFlow { desk.loaded }.first { it }; desk.fromShortcut(i)?.let { notices(); nav.to(desk.connect(it)) } }
    }
    override fun onResume() { super.onResume(); desk.approve.front = this; desk.near.front = nearby; desk.awake() }
    override fun onPause() { if (desk.approve.front === this) desk.approve.front = null; if (desk.near.front === nearby) desk.near.front = null; super.onPause() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    override fun notices() { if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !asked) { asked = true; question(Manifest.permission.POST_NOTIFICATIONS) } }
    private val nearby: () -> Unit = { question(NEAR) }
    override fun near(then: () -> Unit) = if (desk.near.allowed) then() else need(NEAR, then)
    override fun camera(then: () -> Unit) = need(Manifest.permission.CAMERA, then)
    private var asked: Boolean
        get() = getPreferences(MODE_PRIVATE).getBoolean("notices", false)
        set(v) { getPreferences(MODE_PRIVATE).edit { putBoolean("notices", v) } }
    override fun pickSettings() = pick.launch(arrayOf("*/*"))
    private fun bring(uri: android.net.Uri) {
        val text = try { contentResolver.openInputStream(uri)?.use { s -> val b = ByteArray(1_000_001); var n = 0; while (n < b.size) { val r = s.read(b, n, b.size - n); if (r < 0) break; n += r }; if (n > 1_000_000) null else String(b, 0, n) } } catch (e: IOException) { null } catch (e: SecurityException) { null }
        if (text == null) return desk.show { nav.brought = "This file could not be read." }
        desk.bring(text) { r ->
            val left = if (r.without.isEmpty()) "" else " Without a user name or a clear address, and so left out: ${r.without.take(5).joinToString()}."
            nav.brought = if (r.added == 0) (if (r.there > 0) "Its computers are here already." else "There is no computer in this file that can be taken over.") + left else null
            // Someone who was just adding a computer has them now.
            if (r.added > 0) nav.home() else if (nav.pages.isNotEmpty()) android.widget.Toast.makeText(this, nav.brought, android.widget.Toast.LENGTH_LONG).show()
            if (r.added > 0 && left.isNotEmpty()) android.widget.Toast.makeText(this, left.trim(), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    private val place = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val k = nav.keeping; nav.keeping = null
        if (uri != null && k != null) desk.work { val ok = try { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(k.first.toByteArray()) }; true } catch (e: IOException) { false } catch (e: RuntimeException) { false }; desk.show { k.second(ok) } }
    }
    override fun save(name: String, text: String, then: (Boolean) -> Unit) { nav.keeping = text to then; place.launch(name) }
    override fun clip(text: String): Boolean = try {
        val c = ClipData.newPlainText("Terminal Remote", text)
        if (Build.VERSION.SDK_INT >= 33) c.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(c); true
    } catch (e: RuntimeException) { false } // more than Android moves from one app to another at once
    override fun unclip() = getSystemService(ClipboardManager::class.java).clearPrimaryClip()
    override fun copy(text: String) = getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Terminal Remote", text))
    private companion object { const val NEAR = "android.permission.ACCESS_LOCAL_NETWORK" }
}
