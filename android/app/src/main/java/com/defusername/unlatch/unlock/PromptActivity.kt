package com.defusername.unlatch.unlock

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.widget.Toast
import com.defusername.unlatch.MainActivity
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.security.Fingerprint

/**
 * Tap, touch the sensor, and the computer unlocks. Shown over whatever app is open, from the notification,
 * the Quick Settings tile or the app itself. If the computer cannot be unlocked now, opens the app instead.
 */
class PromptActivity : Activity() {
    private val cancel = CancellationSignal()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (Status.current.value) {
            Status.LOCKED -> Fingerprint.ask(this, "Unlock your computer", cancel) { ok ->
                if (ok) UnlockService.start(this, UnlockService.ACTION_UNLOCK)
                finish()
            }
            Status.READY -> {
                Toast.makeText(this, "Your computer is already unlocked", Toast.LENGTH_SHORT).show()
                finish()
            }
            else -> {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
        }
    }

    override fun onDestroy() {
        cancel.cancel()
        super.onDestroy()
    }
}
