package com.defusername.unlatch.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import android.security.keystore.UserNotAuthenticatedException
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.protocol.MacMessage
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.KeyStore.SecretKeyEntry
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.ProviderException
import java.security.Signature
import java.security.UnrecoverableKeyException
import java.security.spec.ECGenParameterSpec
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Checks what the computer signed, and signs what a Linux computer obeys. The keys sit in Android Keystore and cannot be
 * read back. The one for unlocking Linux is made there, so it never exists anywhere else.
 */
class HelperAuth(private val computer: Computer) {
    sealed interface Result {
        class Signed(val signature: String) : Result
        data object Closed : Result
        data object Broken : Result
    }

    private val replyKey = computer.secret("helper-link")

    /** Two places, so that linking again can fail without losing the key in use. That is always the older one. */
    private val unlockKeys = listOf("helper-sign-a", "helper-sign-b").map(computer::secret)
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun unlockKey() = unlockKeys.filter(store::containsAlias).minByOrNull { store.getCreationDate(it) }

    fun isLinked(platform: Platform): Boolean = store.containsAlias(replyKey) && (platform == Platform.MAC || unlockKey() != null)

    /** False if this phone cannot keep the key. */
    fun link(keys: LinkKeys): Boolean = saving {
        store.setEntry(replyKey, SecretKeyEntry(SecretKeySpec(keys.reply, LinkCode.HMAC)), KeyProtection.Builder(KeyProperties.PURPOSE_SIGN).build())
    } != null

    /**
     * Makes a new key for unlocking Linux and returns its public half. Null if this phone cannot, which mostly means
     * that no fingerprint is enrolled. Until [keepNewKey], the key before it stays in use.
     */
    fun newKey(): String? = saving {
        dropNewKey()
        val current = unlockKey()
        if (current == null) store.deleteEntry(replyKey) // Left from a test version. With it, the new key would look linked.
        // As for the password: opens for a moment after a fingerprint, and a new fingerprint destroys it.
        val spec = KeyGenParameterSpec.Builder(unlockKeys.first { it != current }, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(OPEN_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply { initialize(spec) }
        LinkCode.publicKey(generator.generateKeyPair().public.encoded)
    }

    /** The computer has taken the new key, so the one before it is of no use. */
    fun keepNewKey(keys: LinkKeys): Boolean {
        val all = unlockKeys.filter(store::containsAlias)
        if (all.size > 1) unlockKey()?.let(store::deleteEntry)
        return link(keys)
    }

    /** The computer did not take it. */
    fun dropNewKey() {
        val current = unlockKey()
        // Without a link, a single key is a new one as well.
        unlockKeys.filter { it != current || !store.containsAlias(replyKey) }.forEach(store::deleteEntry)
    }

    fun unlink() = (unlockKeys + replyKey + computer.secret(OLD_KEY)).forEach(store::deleteEntry)

    fun isGenuine(reply: MacMessage.Reply): Boolean {
        val key = store.getKey(replyKey, null) as? SecretKey ?: return false
        val expected = LinkCode.sign(key, reply.nonce, reply.locked)
        return MessageDigest.isEqual(expected.toByteArray(), reply.signature.toByteArray())
    }

    /** Works only right after a fingerprint. */
    fun signUnlock(challenge: MacMessage.Challenge): Result = try {
        val key = unlockKey()?.let { store.getKey(it, null) } as? PrivateKey
        if (key == null) {
            broken()
        } else {
            val text = LinkCode.unlockText(challenge.nonce, challenge.value)
            val signature = Signature.getInstance("SHA256withECDSA").apply { initSign(key); update(text.toByteArray()) }.sign()
            Result.Signed(LinkCode.hex(signature))
        }
    } catch (_: UserNotAuthenticatedException) {
        Result.Closed
    } catch (_: KeyPermanentlyInvalidatedException) {
        broken()
    } catch (_: UnrecoverableKeyException) {
        broken() // Some Android versions report an invalidated key this way.
    } catch (e: GeneralSecurityException) {
        failed(e)
    } catch (e: ProviderException) {
        failed(e)
    }

    private fun <T> saving(save: () -> T): T? = try {
        save()
    } catch (e: GeneralSecurityException) {
        notStored(e)
    } catch (e: ProviderException) {
        notStored(e)
    } catch (e: IllegalStateException) {
        notStored(e)
    }

    private fun notStored(e: Exception): Nothing? {
        EventLog.add(EventType.PROBLEM, "Could not save the link: ${e.javaClass.simpleName}")
        return null
    }

    private fun failed(e: Exception): Result {
        EventLog.add(EventType.PROBLEM, "Could not use the link: ${e.javaClass.simpleName}")
        return Result.Closed
    }

    private fun broken(): Result {
        unlink()
        return Result.Broken
    }

    private companion object {
        const val OPEN_SECONDS = 15

        /** From test versions, where it was made from the link code. */
        const val OLD_KEY = "helper-unlock"
    }
}
