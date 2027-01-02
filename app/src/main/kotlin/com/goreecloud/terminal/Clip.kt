// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.IOException
import kotlin.concurrent.thread

/** Takes text out of a session, for a person who asked for it. */
interface Clip {
    /** Puts what a program printed into the clipboard, marked as private. False if Android did not take it. */
    fun clip(text: String): Boolean
    /** Empties the clipboard. */
    fun unclip()
    /** Lets the person choose a place, and writes [text] there. [then] does not come if the person chose none. */
    fun save(name: String, text: String, then: (Boolean) -> Unit)
}

/** The window of an app that has sessions. [label] names it in the clipboard. */
abstract class ClipActivity(private val label: String) : ComponentActivity(), Clip {
    private val place = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val k = keeping; keeping = null
        if (uri != null && k != null) thread { val ok = try { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(k.first.toByteArray()) }; true } catch (e: IOException) { false } catch (e: RuntimeException) { false }; runOnUiThread { k.second(ok) } }
    }
    override fun save(name: String, text: String, then: (Boolean) -> Unit) { keeping = text to then; place.launch(name) }
    override fun clip(text: String): Boolean = try {
        val c = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= 33) c.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(c); true
    } catch (e: RuntimeException) { false } // more than Android moves from one app to another at once
    override fun unclip() = getSystemService(ClipboardManager::class.java).clearPrimaryClip()
    // What waits for a place, also when Android builds the window anew meanwhile. It is never written down.
    private companion object { var keeping: Pair<String, (Boolean) -> Unit>? = null }
}
