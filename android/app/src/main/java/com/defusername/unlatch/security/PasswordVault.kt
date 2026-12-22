package com.defusername.unlatch.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.util.Base64
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Mac password, encrypted by a key that Android Keystore releases only for a few seconds after
 * a strong-biometric match. Unlocking the phone by fingerprint counts. Enrolling a new fingerprint
 * destroys the key.
 */
class PasswordVault(context: Context, computer: Computer) {
    sealed interface Result {
        class Open(val password: ByteArray) : Result
        data object Closed : Result
        data object Missing : Result
        data object Broken : Result
    }

    private val prefs = context.getSharedPreferences(computer.secret("vault"), Context.MODE_PRIVATE)
    private val aliases = listOf(computer.secret("mac-password"), computer.secret("mac-password-2"))

    fun hasPassword(): Boolean = prefs.contains(CIPHERTEXT)

    /** Call right after a fingerprint match. Throws, and keeps any older password, if it cannot be saved. */
    fun save(password: ByteArray) {
        val old = alias()
        val new = aliases.first { it != old } // The old password stays usable until the new one is stored.
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey(new)) }
        val encrypted = cipher.doFinal(password)
        val stored = prefs.edit()
            .putString(KEY, new).putString(IV, encode(cipher.iv)).putString(CIPHERTEXT, encode(encrypted))
            .commit()
        if (!stored) throw IOException("storage is full")
        keyStore().deleteEntry(old)
    }

    fun open(): Result {
        val iv = prefs.getString(IV, null) ?: return Result.Missing
        val encrypted = prefs.getString(CIPHERTEXT, null) ?: return Result.Missing
        return try {
            val key = keyStore().getKey(alias(), null) as? SecretKey ?: return broken()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, decode(iv)))
            Result.Open(cipher.doFinal(decode(encrypted)))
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
    }

    fun delete() {
        prefs.edit().clear().apply()
        keyStore().run { aliases.forEach(::deleteEntry) }
    }

    private fun failed(e: Exception): Result {
        EventLog.add(EventType.PROBLEM, "Could not open the saved password: ${e.javaClass.simpleName}")
        return Result.Closed
    }

    private fun broken(): Result {
        delete()
        return Result.Broken
    }

    private fun createKey(alias: String): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(OPEN_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run { init(spec); generateKey() }
    }

    private fun alias() = prefs.getString(KEY, null) ?: aliases[0] // Versions up to 1.0.1 stored no name.
    private fun keyStore() = KeyStore.getInstance(STORE).apply { load(null) }
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        const val OPEN_SECONDS = 15
        const val STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY = "key"
        const val IV = "iv"
        const val CIPHERTEXT = "ciphertext"
    }
}
