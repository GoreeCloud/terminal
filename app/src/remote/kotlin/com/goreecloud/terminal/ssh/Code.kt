// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ssh

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.Base64

/** What stands in the code that "gc-terminal add" shows on a computer (server/gc-terminal). [seed] belongs to a key that works once, and only to hand over the key of this phone. */
class Code private constructor(val name: String, val places: List<Computer>, val kind: String, val print: String, private val public: ByteArray, private val seed: ByteArray) {
    /** The key that works once, as OpenSSH keeps one in a file (PROTOCOL.key), without a password. */
    internal fun key(): String {
        fun bytes(w: DataOutputStream.() -> Unit) = ByteArrayOutputStream().also { DataOutputStream(it).w() }.toByteArray()
        fun DataOutputStream.text(b: ByteArray) { writeInt(b.size); write(b) }
        val type = "ssh-ed25519".toByteArray(); val none = "none".toByteArray()
        val inner = bytes { writeInt(7700); writeInt(7700); text(type); text(public); text(seed + public); text(ByteArray(0)); var i = 1; while (size() % 8 != 0) writeByte(i++) }
        val all = bytes { write("openssh-key-v1\u0000".toByteArray()); text(none); text(none); text(ByteArray(0)); writeInt(1); text(bytes { text(type); text(public) }); text(inner) }
        val kind = "OPENSSH PRIVATE" + " KEY"
        return "-----BEGIN $kind-----\n" + Base64.getMimeEncoder(70, byteArrayOf(10)).encodeToString(all) + "\n-----END $kind-----\n"
    }
    fun forget() = seed.fill(0)

    companion object {
        /** Null if this is another kind of code, or a broken one. Nothing in it is trusted before it has the right form. */
        fun read(text: String): Code? {
            val w = text.split(';'); if (w.size != 9 || w[0] != "gct1" || text.length > 600) return null
            return try {
                val b = Base64.getUrlDecoder(); val public = b.decode(w[7]); val seed = b.decode(w[8]); val places = w[4].split(',').map { Computer(it, w[2].toInt(), w[1]) }
                if (public.size != 32 || seed.size != 32 || places.size > 4 || !w[3].matches(Regex("[A-Za-z0-9 ._()'-]{1,40}")) || !w[5].matches(Regex("ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp(256|384|521)")) || !w[6].matches(Regex("[A-Za-z0-9+/]{43}"))) null
                else Code(w[3].trim().ifEmpty { "Computer" }, places, w[5], w[6], public, seed)
            } catch (e: IllegalArgumentException) { null }
        }
        /** Looks for a code in the bright part of a camera picture. */
        fun see(light: ByteArray, stride: Int, wide: Int, high: Int): String? = try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(light, stride, high, 0, 0, wide, high, false))), mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))).text
        } catch (e: ReaderException) { null }
    }
}
