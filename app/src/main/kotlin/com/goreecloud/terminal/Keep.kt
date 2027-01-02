// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder

/** An app that has sessions. */
interface Holds { val sessions: Int; fun closeAll() }

/** Tells Android that sessions are open, so that they go on while another app is on the screen or the phone is dark. */
class Keep : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val desk = application as Holds
        if (intent?.action == CLOSE) desk.closeAll()
        val n = note(this, maxOf(1, desk.sessions))
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n)
        // Nothing can be brought back after Android has ended the app, so it does not start again by itself.
        if (desk.sessions == 0) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        return START_NOT_STICKY
    }
    companion object {
        private const val ID = 1; private const val CLOSE = "close"
        fun start(c: Context) { c.startForegroundService(Intent(c, Keep::class.java)) }
        // It stops itself when nothing is open. Stopping it from here could come before it has begun, and Android ends an app for that.
        fun stop(c: Context) { try { c.startService(Intent(c, Keep::class.java)) } catch (e: IllegalStateException) { c.stopService(Intent(c, Keep::class.java)) } }
        fun show(c: Context, open: Int) { if (open > 0) c.getSystemService(NotificationManager::class.java).notify(ID, note(c, open)) }
        // It says how many and not where, because anyone can see it.
        private fun note(c: Context, open: Int): Notification {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("open", "Open sessions", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
            val go = PendingIntent.getActivity(c, 0, c.packageManager.getLaunchIntentForPackage(c.packageName)!!, PendingIntent.FLAG_IMMUTABLE)
            val end = PendingIntent.getService(c, 1, Intent(c, Keep::class.java).setAction(CLOSE), PendingIntent.FLAG_IMMUTABLE)
            return Notification.Builder(c, "open").setSmallIcon(R.drawable.launcher_monochrome).setColor(0xFFFFB454.toInt()).setContentTitle(if (open == 1) "1 session is open" else "$open sessions are open")
                .setContentIntent(go).setOngoing(true).setShowWhen(false).addAction(Notification.Action.Builder(null as Icon?, if (open == 1) "Close it" else "Close all", end).build()).build()
        }
    }
}
