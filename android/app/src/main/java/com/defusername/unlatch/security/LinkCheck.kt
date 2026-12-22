package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.protocol.MacMessage
import java.security.MessageDigest
import javax.crypto.spec.SecretKeySpec

/**
 * Asks the computer to prove that a new link code is its own, before anything is saved. Linux is also given the public
 * key of this phone. No Android code, so it is unit tested. Its questions are not those of [UnlockPolicy], so no answer
 * to them allows typing.
 */
class LinkCheck(private val newNonce: () -> String) {
    private var keys: LinkKeys? = null
    private var public: String? = null
    private var nonce: String? = null

    /** Takes over [newKeys] and wipes them in [stop]. [publicKey] is only for Linux. */
    fun start(newKeys: LinkKeys, publicKey: String? = null) {
        stop()
        keys = newKeys
        public = publicKey
    }

    /** What to send to the computer, or null if there is nothing to check. */
    fun question(): String? {
        val keys = keys ?: return null
        val new = newNonce().also { nonce = it }
        val public = public ?: return MacMessage.check(new)
        return MacMessage.link(new, public, LinkCode.signLink(hmac(keys.link), new, public))
    }

    fun isAnswer(reply: MacMessage.Reply) = isMine(reply.nonce) && public == null

    /** The keys if a Mac signed [reply] with them, otherwise null. Copy or use them before [stop]. */
    fun provenKeys(reply: MacMessage.Reply): LinkKeys? = keys?.takeIf {
        isAnswer(reply) && same(LinkCode.sign(hmac(it.reply), reply.nonce, reply.locked), reply.signature)
    }

    /** The same for Linux, which has then linked this phone. */
    fun provenKeys(linked: MacMessage.Linked): LinkKeys? = keys?.takeIf {
        val public = public
        public != null && isMine(linked.nonce) && same(LinkCode.signLinked(hmac(it.link), linked.nonce, public), linked.signature)
    }

    fun isMine(answered: String) = nonce != null && answered == nonce

    fun stop() {
        keys?.wipe()
        keys = null
        public = null
        nonce = null
    }

    private fun hmac(key: ByteArray) = SecretKeySpec(key, LinkCode.HMAC)

    private fun same(expected: String, signature: String) = MessageDigest.isEqual(expected.toByteArray(), signature.toByteArray())
}
