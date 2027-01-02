// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import java.security.Signature
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Asks for the fingerprint or the screen lock, with Android's own window. One question at a time. */
class Approve(private val context: Context) {
    /** The screen that the person looks at. Without one, nothing can be asked. */
    @Volatile var front: Activity? = null
    val possible get() = front != null

    /** True if the person agreed. From then on, [use] can sign once. Not for the main thread. */
    @Synchronized fun ask(what: String, use: Signature): Boolean {
        val a = front ?: return false
        val done = CountDownLatch(1); var yes = false; val stop = CancellationSignal()
        a.runOnUiThread {
            try {
                val b = BiometricPrompt.Builder(a).setTitle(what).setConfirmationRequired(false)
                if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                else b.setNegativeButton("Cancel", context.mainExecutor) { _, _ -> done.countDown() }
                b.build().authenticate(BiometricPrompt.CryptoObject(use), stop, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { yes = true; done.countDown() }
                    override fun onAuthenticationError(code: Int, text: CharSequence) { done.countDown() }
                })
            } catch (e: RuntimeException) { done.countDown() }
        }
        // A server waits two minutes at most for a login.
        if (!done.await(90, TimeUnit.SECONDS)) stop.cancel()
        return yes
    }
}
