// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** A key for SSH that Android makes and keeps. The private half can't be read by anyone, this app included. */
class DeviceKey private constructor(private val name: String, private val key: PrivateKey, private val public: ECPublicKey) {
    /** The public half, in the form that SSH sends it. */
    val blob: ByteArray = wire { text(TYPE); text("nistp256"); part(byteArrayOf(4) + fixed(public.w.affineX) + fixed(public.w.affineY)) }

    /** The line that belongs into authorized_keys on a server. */
    fun line(comment: String): String {
        require(comment.none { it < ' ' }) { "a comment is one line" }
        return "$TYPE ${Base64.getEncoder().encodeToString(blob)} $comment"
    }
    /** What protects it. Said plainly, because phones differ. */
    fun protection(): Protection {
        val info = KeyFactory.getInstance(key.algorithm, STORE).getKeySpec(key, KeyInfo::class.java)
        if (Build.VERSION.SDK_INT >= 31) return when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> Protection.OWN_CHIP
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT, KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> Protection.HARDWARE
            else -> Protection.SOFTWARE
        }
        @Suppress("DEPRECATION") return if (info.isInsideSecureHardware) Protection.HARDWARE else Protection.SOFTWARE
    }
    /** Whether Android wants a fingerprint or the screen lock for each use. The protected part of the phone enforces it, not this app. */
    val asks: Boolean = KeyFactory.getInstance(key.algorithm, STORE).getKeySpec(key, KeyInfo::class.java).isUserAuthenticationRequired
    /** Begins one use of the key. If it [asks], the person has to agree before [sign] can work with it. */
    internal fun begin(): Signature = Signature.getInstance("SHA256withECDSA").apply { initSign(key) }
    /** Signs in the form that SSH wants: two numbers, each as short as it can be. */
    internal fun sign(data: ByteArray, with: Signature = begin()): ByteArray {
        val der = with.run { update(data); sign() }
        val (r, s) = numbers(der)
        return wire { text(TYPE); part(wire { part(r.toByteArray()); part(s.toByteArray()) }) }
    }
    fun delete() = store().deleteEntry(name)

    enum class Protection { OWN_CHIP, HARDWARE, SOFTWARE }

    companion object {
        const val TYPE = "ecdsa-sha2-nistp256"
        private const val STORE = "AndroidKeyStore"
        private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

        fun find(name: String): DeviceKey? {
            val s = store()
            val k = s.getKey(name, null) as? PrivateKey ?: return null
            return DeviceKey(name, k, s.getCertificate(name).publicKey as ECPublicKey)
        }
        /** Makes a new key. With [ask], Android wants a fingerprint or the screen lock before each use. */
        fun make(name: String, ask: Boolean): DeviceKey {
            require(find(name) == null) { "there is a key named $name already" }
            fun spec(ownChip: Boolean) = KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(ask).setIsStrongBoxBacked(ownChip)
                // 0 seconds: each use is asked for on its own. Before Android 11, only a fingerprint can do that.
                .apply { if (ask && Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL) }.build()
            fun generate(ownChip: Boolean) = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).run { initialize(spec(ownChip)); generateKeyPair() }
            // A chip of its own is the best place. Most phones have none, and then the protected part of the processor is used.
            try { generate(true) } catch (e: android.security.keystore.StrongBoxUnavailableException) { generate(false) }
            return find(name) ?: error("Android did not keep the key")
        }
        private fun fixed(n: BigInteger): ByteArray { val b = n.toByteArray(); return ByteArray(32).also { o -> val len = minOf(32, b.size); b.copyInto(o, 32 - len, b.size - len) } }
        // Two whole numbers in ASN.1, as Android gives them: 30 len 02 len r 02 len s.
        private fun numbers(der: ByteArray): Pair<BigInteger, BigInteger> {
            require(der.size in 8..80 && der[0].toInt() == 0x30 && der[1].toInt() == der.size - 2) { "not a signature" }
            var at = 2
            fun next(): BigInteger { require(der[at].toInt() == 2) { "not a signature" }; val n = der[at + 1].toInt(); at += 2 + n; return BigInteger(der.copyOfRange(at - n, at)) }
            val r = next(); val s = next()
            require(at == der.size && r.signum() > 0 && s.signum() > 0) { "not a signature" }
            return r to s
        }
        internal fun wire(write: Wire.() -> Unit) = Wire().apply(write).bytes()
    }
    internal class Wire {
        private val b = ByteArrayOutputStream(); private val d = DataOutputStream(b)
        fun part(p: ByteArray) { d.writeInt(p.size); d.write(p) }
        fun text(t: String) = part(t.toByteArray())
        fun byte(n: Int) = d.writeByte(n)
        fun int(n: Int) = d.writeInt(n)
        fun bytes(): ByteArray = b.toByteArray()
    }
}
