package com.defusername.unlatch

import android.app.Activity
import android.os.Bundle
import android.os.CancellationSignal
import com.defusername.unlatch.security.Fingerprint

/** Opened by tapping the notification, for when the phone was already unlocked. */
class PromptActivity : Activity() {
    private val cancel = CancellationSignal()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Fingerprint.ask(this, "Unlock your Mac", cancel) { ok ->
            if (ok) UnlockService.start(this, UnlockService.ACTION_CONFIRMED)
            finish()
        }
    }

    override fun onDestroy() {
        cancel.cancel()
        super.onDestroy()
    }
}
