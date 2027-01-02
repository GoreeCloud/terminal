// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.ui.ink

/** The computers on the app's icon, each in its own color. A person can also pull one onto the home screen. */
internal object Shortcuts {
    fun set(c: Context, all: List<Saved>, way: String) {
        val m = c.getSystemService(ShortcutManager::class.java) ?: return
        val made = all.map { s -> ShortcutInfo.Builder(c, "computer-${s.id}").setShortLabel(s.name).setIcon(Icon.createWithAdaptiveBitmap(picture(s)))
            .setIntent(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("computer", s.id).putExtra("way", way)).build() }
        try {
            m.dynamicShortcuts = made.take(minOf(4, m.maxShortcutCountPerActivity))
            // One that was pulled onto the home screen gets the new name, or says that its computer is gone.
            m.updateShortcuts(made); val gone = m.pinnedShortcuts.map { it.id }.filter { id -> made.none { it.id == id } }
            if (gone.isNotEmpty()) m.disableShortcuts(gone, "This computer is no longer in Terminal Remote")
        } catch (e: RuntimeException) { /* Android limits how often this may change. The next change brings it up to date. */ }
    }
    private fun picture(s: Saved): Bitmap {
        val n = 216; val b = createBitmap(n, n); val c = Canvas(b); c.drawColor(s.color.ink().toArgb())
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF16171B.toInt(); textSize = 84f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText(s.name.take(1).uppercase(), n / 2f, n / 2f - (p.ascent() + p.descent()) / 2, p); return b
    }
}
