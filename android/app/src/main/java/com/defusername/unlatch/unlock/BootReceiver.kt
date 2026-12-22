package com.defusername.unlatch.unlock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.defusername.unlatch.bluetooth.bluetoothAllowed
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.PasswordVault

/** Starts again after a phone restart or an update, only if setup was finished and Unlatch was left on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val settings = Settings(context)
        if (settings.enabled && context.bluetoothAllowed() && settings.computers.any { isSetUp(context, it) }) {
            UnlockService.start(context)
        }
    }

    /** Linux has no password on this phone, only the link. */
    private fun isSetUp(context: Context, computer: Computer) = computer.address != null && when (computer.platform) {
        Platform.MAC -> PasswordVault(context, computer).hasPassword()
        Platform.LINUX -> HelperAuth(computer).isLinked(Platform.LINUX)
    }
}
