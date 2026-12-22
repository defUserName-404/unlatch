package com.defusername.unlatch.protocol

import java.security.Key
import java.security.MessageDigest
import javax.crypto.Mac

/** The code shown by the Mac helper. Must match mac/Sources/UnlatchCore/LinkCode.swift. */
object LinkCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val QR_PREFIX = "unlatch:"
    const val HMAC = "HmacSHA256"
    const val LENGTH = 16 // 80 random bits

    /** Null when [typed] is not a complete code. Spaces, dashes and case do not matter. */
    fun keyFrom(typed: CharSequence): ByteArray? {
        val code = typed.filter(Char::isLetterOrDigit).toString().uppercase()
        if (code.length != LENGTH || code.any { it !in ALPHABET }) return null
        return MessageDigest.getInstance("SHA-256").digest("unlatch-key-v1|$code".toByteArray())
    }

    /** The code inside the Mac's QR picture, or null for any other QR code. */
    fun fromQr(text: String): String? =
        text.takeIf { it.startsWith(QR_PREFIX) }?.removePrefix(QR_PREFIX)?.takeIf { keyFrom(it) != null }

    /** The signature that the Mac puts under its answer. */
    fun sign(key: Key, nonce: String, locked: Boolean): String {
        val text = "unlatch-reply-v1|$nonce|${if (locked) "LOCKED" else "UNLOCKED"}"
        val signature = Mac.getInstance(HMAC).apply { init(key) }.doFinal(text.toByteArray())
        return signature.joinToString("") { "%02x".format(it) }
    }
}
