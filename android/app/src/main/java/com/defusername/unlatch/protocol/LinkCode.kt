package com.defusername.unlatch.protocol

import java.security.Key
import java.security.MessageDigest
import javax.crypto.Mac

/**
 * What a link code is turned into. [reply] checks what the computer says from then on. [link] is used once, to link to
 * Linux. Neither can unlock anything.
 */
class LinkKeys(val reply: ByteArray, val link: ByteArray) {
    fun wipe() {
        reply.fill(0)
        link.fill(0)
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
        return LinkKeys(sha256("unlatch-key-v1|$code"), sha256("unlatch-link-key-v1|$code"))
    }

    private fun sha256(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    /** The code inside the computer's QR picture, or null for any other QR code. */
    fun fromQr(text: String): String? =
        text.takeIf { it.startsWith(QR_PREFIX) }?.removePrefix(QR_PREFIX)?.takeIf { keysFrom(it) != null }

    /** The signature that the computer puts under its answer. */
    fun sign(key: Key, nonce: String, locked: Boolean) =
        hmac(key, "unlatch-reply-v1|$nonce|${if (locked) "LOCKED" else "UNLOCKED"}")

    /** Shows a Linux computer that this phone has seen its code, and that [public] is the key of this phone. */
    fun signLink(key: Key, nonce: String, public: String) = hmac(key, "unlatch-link-v1|$nonce|$public")

    /** What the computer puts under its answer to that. */
    fun signLinked(key: Key, nonce: String, public: String) = hmac(key, "unlatch-linked-v1|$nonce|$public")

    /** What a Linux computer wants signed with the phone's own key to unlock, once. */
    fun unlockText(nonce: String, challenge: String) = "unlatch-unlock-v2|$nonce|$challenge"

    /** A P-256 key as Linux reads it: the point at the end of its usual form, [encoded]. */
    fun publicKey(encoded: ByteArray) = hex(encoded.copyOfRange(encoded.size - 65, encoded.size))

    private fun hmac(key: Key, text: String): String {
        return hex(Mac.getInstance(HMAC).apply { init(key) }.doFinal(text.toByteArray()))
    }

    fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
