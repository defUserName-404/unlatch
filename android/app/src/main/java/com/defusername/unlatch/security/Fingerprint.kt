package com.defusername.unlatch.security

import android.app.Activity
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

object Fingerprint {
    fun ask(activity: Activity, title: String, cancel: CancellationSignal, onResult: (Boolean) -> Unit) {
        val executor = activity.mainExecutor
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .setNegativeButton("Cancel", executor) { _, _ -> onResult(false) }
            .build()
            .authenticate(cancel, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onResult(true)
                override fun onAuthenticationError(code: Int, message: CharSequence) = onResult(false)
            })
    }
}
