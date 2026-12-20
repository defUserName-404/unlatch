package com.defusername.unlatch.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

/** Android's answer to an update. Success never arrives here: by then this app has been replaced. */
class InstallResult : BroadcastReceiver() {
    @Suppress("DEPRECATION") // The typed getParcelableExtra needs Android 13.
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null && intent.getBooleanExtra(USER_IS_HERE, false)) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    // Nobody is looking at the app, so wait for a tap instead.
                    val id = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                    runCatching { context.packageManager.packageInstaller.abandonSession(id) }
                    Updater.needsTap(context)
                }
            }
            else -> Updater.failed(context, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown reason")
        }
    }

    companion object { const val USER_IS_HERE = "userIsHere" }
}
