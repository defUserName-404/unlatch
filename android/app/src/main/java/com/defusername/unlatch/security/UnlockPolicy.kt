package com.defusername.unlatch.security

import com.defusername.unlatch.bluetooth.MacMessage

/**
 * Decides when the password may be typed. No Android code, so every rule is unit tested.
 *
 * One fingerprint allows one question to the Mac, and one "I am locked" answer to it allows typing
 * once. Nothing else ever does.
 */
class UnlockPolicy(private val newNonce: () -> String) {
    private var nonce: String? = null
    private var askedAt = 0L

    /** The user touched the sensor to unlock the Mac. Returns the question to ask it. */
    fun fingerprintGiven(now: Long): String = newNonce().also { nonce = it; askedAt = now }

    fun mayType(reply: MacMessage.Reply, now: Long): Boolean {
        if (nonce == null || reply.nonce != nonce) return false
        nonce = null
        return reply.locked && now - askedAt in 0..REPLY_WINDOW_MS
    }

    companion object {
        /** Long enough for the Mac to turn its screen on first. */
        const val REPLY_WINDOW_MS = 4_000L
    }
}
