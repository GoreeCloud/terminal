// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.goreecloud.terminal.engine.Session
import com.goreecloud.terminal.ssh.Computer
import com.goreecloud.terminal.ssh.DeviceKey
import com.goreecloud.terminal.ssh.KeyAgent
import com.goreecloud.terminal.ssh.Ssh
import kotlin.concurrent.thread

/**
 * Holds one session for a while and says how it went. The server prints a line every five seconds. A long gap means that
 * Android let the app sleep. The end of the session means that it did not survive. ci/proof.sh starts it on a real phone.
 */
class HoldService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = NotificationChannel("test", "Engine test", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val note = Notification.Builder(this, channel.id).setSmallIcon(R.drawable.launcher_monochrome).setContentTitle("Engine test").setContentText("Holds a session open").setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, note)
        val key = DeviceKey.find("proof")
        if (intent == null || key == null) { say("no key or no order"); stopSelf(); return START_NOT_STICKY }
        val to = Computer(intent.getStringExtra("host")!!, intent.getStringExtra("port")!!.toInt(), intent.getStringExtra("user")!!)
        val minutes = intent.getStringExtra("minutes")!!.toInt()
        thread(name = "hold") { hold(key, to, minutes); stopSelf() }
        return START_NOT_STICKY
    }
    private fun hold(key: DeviceKey, to: Computer, minutes: Int) {
        val ssh = Ssh(this); val power = getSystemService(PowerManager::class.java)
        KeyAgent(key, ssh.socket("h")).use {
            Session(ssh.connect(to, ssh.socket("h"), 80, 24, "while sleep 5; do echo tick; done"), 80, 24).use { s ->
                // elapsedRealtime goes on while the phone sleeps, uptimeMillis does not. The difference is sleep.
                val began = SystemClock.elapsedRealtime(); val awake = SystemClock.uptimeMillis()
                var seen = 0L; var last = began; var gap = 0L; var dozed = false; var dark = 0; var looks = 0; var next = began + 60_000
                while (s.exit == null) {
                    val now = SystemClock.elapsedRealtime()
                    if (s.received != seen) { seen = s.received; last = now }
                    gap = maxOf(gap, now - last)
                    dozed = dozed || power.isDeviceIdleMode; looks++; if (!power.isInteractive) dark++
                    if (now >= next) { say("${(now - began) / 60_000} min, longest gap ${gap / 1000} s, asleep ${(now - began - (SystemClock.uptimeMillis() - awake)) / 1000} s, doze $dozed"); next += 60_000 }
                    if (now - began >= minutes * 60_000L) break
                    Thread.sleep(1000)
                }
                say("result=${if (s.exit == null) "survived" else "ended with ${s.exit}"} after ${(SystemClock.elapsedRealtime() - began) / 60_000} min, longest gap ${gap / 1000} s, screen off ${dark * 100 / looks} of 100, doze $dozed")
            }
        }
    }
    private fun say(what: String) { Log.i("GCHOLD", what) }
}
