package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.protocol.MacMessage
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec

/**
 * Asks the computer to prove that a new link code is its own, before the code is saved. No Android code, so
 * it is unit tested. Its questions are not those of [UnlockPolicy], so no answer to them allows typing.
 */
class LinkCheck(private val newNonce: () -> String) {
    private var keys: LinkKeys? = null
    private var nonce: String? = null

    /** Takes over [newKeys] and wipes them in [stop]. */
    fun start(newKeys: LinkKeys) {
        stop()
        keys = newKeys
    }

    /** What to ask the computer, or null if there is nothing to check. */
    fun question(): String? = keys?.let { newNonce().also { new -> nonce = new } }

    fun isAnswer(reply: MacMessage.Reply) = nonce != null && reply.nonce == nonce

    /** The keys if [reply] was signed with them, otherwise null. Copy or use them before [stop]. */
    fun provenKeys(reply: MacMessage.Reply): LinkKeys? {
        val keys = keys?.takeIf { isAnswer(reply) } ?: return null
        val expected = LinkCode.sign(SecretKeySpec(keys.reply, LinkCode.HMAC), reply.nonce, reply.locked)
        return keys.takeIf { MessageDigest.isEqual(expected.toByteArray(), reply.signature.toByteArray()) }
    }

    fun stop() {
        keys?.wipe()
        keys = null
        nonce = null
    }
}
