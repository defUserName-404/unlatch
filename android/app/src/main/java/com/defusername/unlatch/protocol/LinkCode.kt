package com.defusername.unlatch.protocol

import java.security.Key
import java.security.MessageDigest
import javax.crypto.Mac

/**
 * What a link code is turned into. [reply] checks what the computer says. [unlock] signs what a Linux
 * computer obeys; it cannot be worked out from [reply], so that it can be kept behind the fingerprint.
 */
class LinkKeys(val reply: ByteArray, val unlock: ByteArray) {
    fun wipe() {
        reply.fill(0)
        unlock.fill(0)
    }
}

/** The code shown by the computer. Must match mac/Sources/UnlatchCore/LinkCode.swift and linux/unlatch_core.py. */
object LinkCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val QR_PREFIX = "unlatch:"
    const val HMAC = "HmacSHA256"
    const val LENGTH = 16 // 80 random bits

    /** Null when [typed] is not a complete code. Spaces, dashes and case do not matter. */
    fun keysFrom(typed: CharSequence): LinkKeys? {
        val code = typed.filter(Char::isLetterOrDigit).toString().uppercase()
        if (code.length != LENGTH || code.any { it !in ALPHABET }) return null
        return LinkKeys(sha256("unlatch-key-v1|$code"), sha256("unlatch-unlock-key-v1|$code"))
    }

    private fun sha256(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    /** The code inside the computer's QR picture, or null for any other QR code. */
    fun fromQr(text: String): String? =
        text.takeIf { it.startsWith(QR_PREFIX) }?.removePrefix(QR_PREFIX)?.takeIf { keysFrom(it) != null }

    /** The signature that the computer puts under its answer. */
    fun sign(key: Key, nonce: String, locked: Boolean) =
        hmac(key, "unlatch-reply-v1|$nonce|${if (locked) "LOCKED" else "UNLOCKED"}")

    /** The signature that makes a Linux computer unlock, once. */
    fun signUnlock(key: Key, nonce: String, challenge: String) = hmac(key, "unlatch-unlock-v1|$nonce|$challenge")

    private fun hmac(key: Key, text: String): String {
        val signature = Mac.getInstance(HMAC).apply { init(key) }.doFinal(text.toByteArray())
        return signature.joinToString("") { "%02x".format(it) }
    }
}
