package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.MacMessage

/**
 * Decides when the password may be typed, or a Linux computer told to unlock. No Android code, so every rule is unit tested.
 *
 * One fingerprint allows one question to one computer, and one "I am locked" answer from it allows
 * that once. Nothing else ever does. All computers share one policy, so a new question ends the last one.
 */
class UnlockPolicy(private val newNonce: () -> String) {
    private var nonce: String? = null
    private var asked: String? = null
    private var askedAt = 0L

    /** The user touched the sensor to unlock the computer at [address]. Returns the question to ask it. */
    fun fingerprintGiven(address: String, now: Long): String = newNonce().also { nonce = it; asked = address; askedAt = now }

    /** False for a late answer to an earlier question, which no longer matters, or one from another computer. */
    fun isAnswer(from: String, reply: MacMessage.Reply) = nonce != null && reply.nonce == nonce && from == asked

    /** Whether what is typed now reaches the computer that was asked, and not another one. */
    fun isRightKeyboard(connectedTo: String?) = connectedTo != null && connectedTo == asked

    fun mayType(from: String, reply: MacMessage.Reply, now: Long): Boolean {
        if (!isAnswer(from, reply)) return false
        nonce = null
        return reply.locked && now - askedAt in 0..REPLY_WINDOW_MS
    }

    companion object {
        /** Long enough for a Mac to turn its screen on first. */
        const val REPLY_WINDOW_MS = 4_000L
    }
}
