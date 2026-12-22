package com.defusername.unlatch.core

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val computers: List<Computer> get() = prefs.getString("computers", null)?.let(Computer::read) ?: listOfNotNull(onlyComputer())

    /** From versions that knew one computer. Read like this until the list is saved for the first time. */
    private fun onlyComputer(): Computer? {
        if (!prefs.contains("computer") && !prefs.contains("linux")) return null
        return Computer(
            Computer.FIRST, if (prefs.getBoolean("linux", false)) Platform.LINUX else Platform.MAC,
            prefs.getString("computer", null), prefs.getString("computerName", null), prefs.getBoolean("firstTry", false),
        )
    }

    /** The one computer in use, or the one that setup will fill in. */
    val current: Computer get() = computers.firstOrNull() ?: Computer(Computer.FIRST)

    private fun changeCurrent(change: (Computer) -> Computer) =
        changeList { listOf(change(it.firstOrNull() ?: Computer(Computer.FIRST))) + it.drop(1) }

    /** The service and the screens both do this, on different threads. */
    private fun changeList(change: (List<Computer>) -> List<Computer>) = synchronized(LOCK) {
        prefs.edit().putString("computers", Computer.write(change(computers)))
            .remove("computer").remove("computerName").remove("linux").remove("firstTry").apply()
    }

    /** The computer that was unlocked last, by its id. */
    val lastUnlocked: String? get() = prefs.getString("lastUnlocked", null)

    fun unlocked(id: String) {
        if (lastUnlocked != id) prefs.edit().putString("lastUnlocked", id).apply()
        if (computers.any { it.id == id && it.firstTry }) {
            changeList { list -> list.map { if (it.id == id) it.copy(firstTry = false) else it } }
        }
    }

    /** Bluetooth address of the one computer this phone will ever type to. */
    val computer: String? get() = current.address
    val computerName: String? get() = current.name
    val platform: Platform get() = current.platform

    /** Another kind of computer is another computer, so the chosen one is forgotten. */
    fun choosePlatform(platform: Platform) = changeCurrent { it.copy(platform = platform, address = null, name = null) }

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
        get() = current.firstTry
        set(value) = changeCurrent { it.copy(firstTry = value) }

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

    fun chooseComputer(address: String, name: String) = changeCurrent { it.copy(address = address, name = name) }

    private companion object {
        val LOCK = Any()
    }
}
