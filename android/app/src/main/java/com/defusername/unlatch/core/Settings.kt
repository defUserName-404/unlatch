package com.defusername.unlatch.core

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Bluetooth address of the one computer this phone will ever type to. */
    val computer: String? get() = prefs.getString("computer", null)
    val computerName: String? get() = prefs.getString("computerName", null)

    /** Before Linux was supported, it was always a Mac. */
    val platform: Platform get() = if (prefs.getBoolean("linux", false)) Platform.LINUX else Platform.MAC

    /** Another kind of computer is another computer, so the chosen one is forgotten. */
    fun choosePlatform(platform: Platform) =
        prefs.edit().putBoolean("linux", platform == Platform.LINUX).remove("computer").remove("computerName").apply()

    /** False after the user turns Unlatch off, so nothing starts it again behind their back. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    /** This phone wants a tap for every update, so do not try without one. */
    var updatesNeedTap: Boolean
        get() = prefs.getBoolean("updatesNeedTap", false)
        set(value) = prefs.edit().putBoolean("updatesNeedTap", value).apply()

    /** The user said that the computer's app is installed. Being linked also proves it. */
    var macAppReady: Boolean
        get() = prefs.getBoolean("macAppReady", false)
        set(value) = prefs.edit().putBoolean("macAppReady", value).apply()

    /** True from the end of setup until the first unlock works. */
    var firstTry: Boolean
        get() = prefs.getBoolean("firstTry", false)
        set(value) = prefs.edit().putBoolean("firstTry", value).apply()

    var tileAdded: Boolean
        get() = prefs.getBoolean("tileAdded", false)
        set(value) = prefs.edit().putBoolean("tileAdded", value).apply()

    /** The home screen offers the tile only once. */
    var tileOffered: Boolean
        get() = prefs.getBoolean("tileOffered", false)
        set(value) = prefs.edit().putBoolean("tileOffered", value).apply()

    var updateCheckedAt: Long
        get() = prefs.getLong("updateCheckedAt", 0)
        set(value) = prefs.edit().putLong("updateCheckedAt", value).apply()

    /** The newest version on the computer that this phone has already reacted to. */
    var macVersionSeen: String?
        get() = prefs.getString("macVersionSeen", null)
        set(value) = prefs.edit().putString("macVersionSeen", value).apply()

    fun chooseComputer(address: String, name: String) =
        prefs.edit().putString("computer", address).putString("computerName", name).apply()
}
