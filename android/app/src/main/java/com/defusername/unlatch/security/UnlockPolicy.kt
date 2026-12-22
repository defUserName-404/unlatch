package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.MacMessage

/**
 * Decides when the password may be typed, or a Linux computer told to unlock. No Android code, so every rule is unit tested.
 *
 * One fingerprint allows one question to the computer, and one "I am locked" answer to it allows
 * that once. Nothing else ever does.
 */
class UnlockPolicy(private val newNonce: () -> String) {
    private var nonce: String? = null
    private var askedAt = 0L

    /** The user touched the sensor to unlock the computer. Returns the question to ask it. */
    fun fingerprintGiven(now: Long): String = newNonce().also { nonce = it; askedAt = now }

    /** False for a late answer to an earlier question, which no longer matters. */
    fun isAnswer(reply: MacMessage.Reply) = nonce != null && reply.nonce == nonce

    fun mayType(reply: MacMessage.Reply, now: Long): Boolean {
        if (!isAnswer(reply)) return false
        nonce = null
        return reply.locked && now - askedAt in 0..REPLY_WINDOW_MS
    }

    companion object {
        /** Long enough for a Mac to turn its screen on first. */
        const val REPLY_WINDOW_MS = 4_000L
    }
}
