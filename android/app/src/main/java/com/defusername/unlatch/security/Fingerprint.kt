package com.defusername.unlatch.security

import android.app.Activity
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal

object Fingerprint {
    /** The [other] button takes the place of Cancel. Going back still cancels. Only the first answer counts. */
    fun ask(
        activity: Activity, title: String, cancel: CancellationSignal, other: Pair<String, () -> Unit>? = null, onResult: (Boolean) -> Unit,
    ) {
        val executor = activity.mainExecutor
        var answered = false
        fun once(answer: () -> Unit) {
            if (answered) return
            answered = true
            answer()
        }
        BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .setNegativeButton(other?.first ?: "Cancel", executor) { _, _ -> once { other?.second?.invoke() ?: onResult(false) } }
            .build()
            .authenticate(cancel, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = once { onResult(true) }
                override fun onAuthenticationError(code: Int, message: CharSequence) = once { onResult(false) }
            })
    }
}
