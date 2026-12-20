package com.defusername.unlatch.core

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Bluetooth address of the one computer this phone will ever type to. */
    val computer: String? get() = prefs.getString("computer", null)
    val computerName: String? get() = prefs.getString("computerName", null)

    /** False after the user turns Unlatch off, so nothing starts it again behind their back. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    /** This phone wants a tap for every update, so do not try without one. */
    var updatesNeedTap: Boolean
        get() = prefs.getBoolean("updatesNeedTap", false)
        set(value) = prefs.edit().putBoolean("updatesNeedTap", value).apply()

    var updateCheckedAt: Long
        get() = prefs.getLong("updateCheckedAt", 0)
        set(value) = prefs.edit().putLong("updateCheckedAt", value).apply()

    /** The newest Mac app version this phone has already reacted to. */
    var macVersionSeen: String?
        get() = prefs.getString("macVersionSeen", null)
        set(value) = prefs.edit().putString("macVersionSeen", value).apply()

    fun chooseComputer(address: String, name: String) =
        prefs.edit().putString("computer", address).putString("computerName", name).apply()
}
