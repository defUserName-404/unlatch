package com.defusername.unlatch.security

import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.MacMessage
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/** Checks that a reply was signed by the Mac helper. The key sits in Android Keystore and cannot be read back. */
class HelperAuth {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun isLinked(): Boolean = store.containsAlias(ALIAS)

    fun link(key: ByteArray) = store.setEntry(
        ALIAS,
        KeyStore.SecretKeyEntry(SecretKeySpec(key, HMAC)),
        KeyProtection.Builder(KeyProperties.PURPOSE_SIGN).build(),
    )

    fun isGenuine(reply: MacMessage.Reply): Boolean {
        val key = store.getKey(ALIAS, null) as? SecretKey ?: return false
        val expected = Mac.getInstance(HMAC).run {
            init(key)
            doFinal(LinkCode.signedText(reply.nonce, reply.locked))
        }
        return MessageDigest.isEqual(LinkCode.hex(expected).toByteArray(), reply.signature.toByteArray())
    }

    private companion object {
        const val ALIAS = "helper-link"
        const val HMAC = "HmacSHA256"
    }
}
