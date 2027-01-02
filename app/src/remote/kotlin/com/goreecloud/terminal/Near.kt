// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** From Android 17 on, an app is kept out of the network around the phone until the person agrees. Android says nothing about it, the way just stays silent. This knows when that matters, and asks. */
class Near(private val context: Context) {
    /** Opens Android's own question. It is there while the app is on the screen. */
    @Volatile var front: (() -> Unit)? = null
    @Volatile private var waits: CountDownLatch? = null
    val allowed get() = Build.VERSION.SDK_INT < 37 || context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    /** Whether Android stands in the way to [host]. It may look the name up, so it is not for the main thread. */
    fun blocks(host: String): Boolean {
        if (allowed) return false
        val all = try { InetAddress.getAllByName(host.trim('[', ']')) } catch (e: UnknownHostException) { return host.trimEnd('.').endsWith(".local", true) }
        return all.any { around(it) && !tunnel(it) }
    }
    /** What goes through a private network (VPN) does not count as the network around the phone. */
    private fun tunnel(a: InetAddress): Boolean {
        val net = context.getSystemService(ConnectivityManager::class.java); val n = net.activeNetwork ?: return false
        return net.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true && net.getLinkProperties(n)?.routes?.any { it.matches(a) } == true
    }
    /** Asks if it matters for [host], and waits for the answer. Whatever the answer is, the person can still try to connect. Not for the main thread. */
    @Synchronized fun ask(host: String) {
        if (!blocks(host)) return
        // Someone who comes from the app's icon is here a moment before the screen is.
        var tries = 0; while (front == null && tries++ < 50) Thread.sleep(100)
        val f = front ?: return
        val done = CountDownLatch(1); waits = done; Handler(Looper.getMainLooper()).post(f); done.await(2, TimeUnit.MINUTES); waits = null
    }
    /** The question is off the screen again. */
    fun answered() { waits?.countDown() }

    companion object {
        /** Addresses that only mean something close by. */
        fun around(a: InetAddress): Boolean {
            if (a.isLinkLocalAddress || a.isSiteLocalAddress) return true
            val b = a.address; val first = b[0].toInt() and 255
            // Addresses that providers and private networks share, and the private ones of the newer kind.
            return if (a is Inet4Address) first == 100 && b[1].toInt() and 192 == 64 else first and 254 == 252
        }
    }
}
