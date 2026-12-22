package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.MacMessage
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec

/**
 * Asks the Mac to prove that a new link code is its own, before the code is saved. No Android code, so
 * it is unit tested. Its questions are not those of [UnlockPolicy], so no answer to them allows typing.
 */
class LinkCheck(private val newNonce: () -> String) {
    private var key: ByteArray? = null
    private var nonce: String? = null

    /** Takes over [newKey] and wipes it in [stop]. */
    fun start(newKey: ByteArray) {
        stop()
        key = newKey
    }

    /** What to ask the Mac, or null if there is nothing to check. */
    fun question(): String? = key?.let { newNonce().also { new -> nonce = new } }

    fun isAnswer(reply: MacMessage.Reply) = nonce != null && reply.nonce == nonce

    /** The key if [reply] was signed with it, otherwise null. Copy or use it before [stop]. */
    fun provenKey(reply: MacMessage.Reply): ByteArray? {
        val key = key?.takeIf { isAnswer(reply) } ?: return null
        val expected = LinkCode.sign(SecretKeySpec(key, LinkCode.HMAC), reply.nonce, reply.locked)
        return key.takeIf { MessageDigest.isEqual(expected.toByteArray(), reply.signature.toByteArray()) }
    }

    fun stop() {
        key?.fill(0)
        key = null
        nonce = null
    }
}
