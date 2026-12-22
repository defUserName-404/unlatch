package com.defusername.unlatch.security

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
import java.security.KeyStore
import java.security.MessageDigest
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Checks what the computer signed, and signs what a Linux computer obeys. The keys sit in Android
 * Keystore and cannot be read back.
 */
class HelperAuth(computer: Computer) {
    sealed interface Result {
        class Signed(val signature: String) : Result
        data object Closed : Result
        data object Broken : Result
    }

    private val replyKey = computer.secret("helper-link")
    private val unlockKey = computer.secret("helper-unlock")
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun isLinked(platform: Platform): Boolean =
        store.containsAlias(replyKey) && (platform == Platform.MAC || store.containsAlias(unlockKey))

    /** False if this phone cannot keep the key, which for Linux needs a fingerprint to be enrolled. */
    fun link(keys: LinkKeys, platform: Platform): Boolean = try {
        unlink()
        if (platform == Platform.LINUX) {
            // As for the password: opens for a moment after a fingerprint, and a new fingerprint destroys it.
            val protection = KeyProtection.Builder(KeyProperties.PURPOSE_SIGN)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(OPEN_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .setInvalidatedByBiometricEnrollment(true)
                .build()
            store.setEntry(unlockKey, entry(keys.unlock), protection)
        }
        store.setEntry(replyKey, entry(keys.reply), KeyProtection.Builder(KeyProperties.PURPOSE_SIGN).build())
        true
    } catch (e: GeneralSecurityException) {
        notStored(e)
    } catch (e: ProviderException) {
        notStored(e)
    } catch (e: IllegalStateException) {
        notStored(e)
    }

    fun unlink() = listOf(replyKey, unlockKey).forEach(store::deleteEntry)

    fun isGenuine(reply: MacMessage.Reply): Boolean {
        val key = store.getKey(replyKey, null) as? SecretKey ?: return false
        val expected = LinkCode.sign(key, reply.nonce, reply.locked)
        return MessageDigest.isEqual(expected.toByteArray(), reply.signature.toByteArray())
    }

    /** Works only right after a fingerprint. */
    fun signUnlock(challenge: MacMessage.Challenge): Result = try {
        val key = store.getKey(unlockKey, null) as? SecretKey
        if (key == null) broken() else Result.Signed(LinkCode.signUnlock(key, challenge.nonce, challenge.value))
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

    private fun entry(key: ByteArray) = KeyStore.SecretKeyEntry(SecretKeySpec(key, LinkCode.HMAC))

    private fun notStored(e: Exception): Boolean {
        EventLog.add(EventType.PROBLEM, "Could not save the link code: ${e.javaClass.simpleName}")
        unlink()
        return false
    }

    private fun failed(e: Exception): Result {
        EventLog.add(EventType.PROBLEM, "Could not use the link code: ${e.javaClass.simpleName}")
        return Result.Closed
    }

    private fun broken(): Result {
        unlink()
        return Result.Broken
    }

    private companion object {
        const val OPEN_SECONDS = 15
    }
}
