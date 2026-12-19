package com.defusername.unlatch.security

import com.defusername.unlatch.bluetooth.MacMessage
/**
 * Decides when the password may be typed. No Android code, so every rule is unit tested.
 *
 * 1. Someone pressed a key on the locked Mac within [WANT_WINDOW_MS].
 * 2. The Mac confirms it is locked, answering a fresh random question, immediately before typing.
 * 3. One attempt only, until the Mac reports that it was unlocked.
 */
class UnlockPolicy(private val newNonce: () -> String) {
    private var wantedAt: Long? = null
    private var wantWindow = WANT_WINDOW_MS
    private var nonce: String? = null
    private var askedAt = 0L

    var attempted = false
        private set

    fun macWants(now: Long) {
        wantedAt = now
        wantWindow = WANT_WINDOW_MS
    }

    /** The user tapped the notification and gave a fingerprint: allow for the time that took. */
    fun confirmedOnPhone() {
        wantWindow = CONFIRMED_WINDOW_MS
    }

    fun macUnlocked() {
        wantedAt = null
        nonce = null
        attempted = false
    }

    /** Returns the question to ask the Mac, or null when typing is not allowed now. */
    fun beginCheck(now: Long): String? {
        if (attempted || !wanted(now)) return null
        if (nonce != null && now - askedAt < REPLY_WINDOW_MS) return null
        return newNonce().also { nonce = it; askedAt = now }
    }

    fun acceptReply(reply: MacMessage.Reply, now: Long): Boolean {
        if (nonce == null || reply.nonce != nonce) return false
        nonce = null
        return reply.locked && !attempted && now - askedAt <= REPLY_WINDOW_MS && wanted(now)
    }

    fun typed() {
        attempted = true
        wantedAt = null
    }

    private fun wanted(now: Long) = wantedAt?.let { now - it in 0..wantWindow } ?: false

    companion object {
        const val WANT_WINDOW_MS = 15_000L
        const val CONFIRMED_WINDOW_MS = 60_000L
        const val REPLY_WINDOW_MS = 1_500L
    }
}
