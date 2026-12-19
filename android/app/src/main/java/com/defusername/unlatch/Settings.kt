package com.defusername.unlatch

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

    fun chooseComputer(address: String, name: String) =
        prefs.edit().putString("computer", address).putString("computerName", name).apply()
}
