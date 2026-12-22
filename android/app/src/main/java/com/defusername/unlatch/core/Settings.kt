package com.defusername.unlatch.core

import android.content.Context

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val computers: List<Computer> get() = prefs.getString("computers", null)?.let(Computer::read) ?: listOfNotNull(onlyComputer())

    /** From versions that knew one computer. Read like this until the list is saved for the first time. */
    private fun onlyComputer(): Computer? {
        if (OLD.none(prefs::contains)) return null
        return Computer(
            Computer.FIRST, if (prefs.getBoolean("linux", false)) Platform.LINUX else Platform.MAC,
            prefs.getString("computer", null), prefs.getString("computerName", null),
            prefs.getBoolean("firstTry", false), prefs.getBoolean("macAppReady", false),
        )
    }

    /** Never empty: without any, it has the one that setup will fill in. */
    val computersOrNew: List<Computer> get() = computers.ifEmpty { listOf(Computer(Computer.FIRST)) }

    fun find(id: String) = computers.firstOrNull { it.id == id }

    /** Changes the saved [computer], or adds it if it is new. */
    fun change(computer: Computer, change: (Computer) -> Computer) = changeList { list ->
        if (list.any { it.id == computer.id }) list.map { if (it.id == computer.id) change(it) else it } else list + change(computer)
    }

    /** Its secrets are not in here, and have to be deleted too. */
    fun remove(id: String) = changeList { list -> list.filter { it.id != id } }

    /** The service and the screens both do this, on different threads. */
    private fun changeList(change: (List<Computer>) -> List<Computer>) = synchronized(LOCK) {
        val edit = prefs.edit().putString("computers", Computer.write(change(computers)))
        OLD.forEach(edit::remove)
        edit.apply()
    }

    /** The computer that was unlocked last, by its id. */
    val lastUnlocked: String? get() = prefs.getString("lastUnlocked", null)

    /** The Mac that this phone was a keyboard for last, by its id. */
    var keyboardMac: String?
        get() = prefs.getString("keyboardMac", null)
        set(value) = prefs.edit().putString("keyboardMac", value).apply()

    fun unlocked(id: String) {
        if (lastUnlocked != id) prefs.edit().putString("lastUnlocked", id).apply()
        find(id)?.takeIf { it.firstTry }?.let { change(it) { computer -> computer.copy(firstTry = false) } }
    }

    /** False after the user turns Unlatch off, so nothing starts it again behind their back. */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    /** This phone wants a tap for every update, so do not try without one. */
    var updatesNeedTap: Boolean
        get() = prefs.getBoolean("updatesNeedTap", false)
        set(value) = prefs.edit().putBoolean("updatesNeedTap", value).apply()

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

    private companion object {
        val LOCK = Any()

        /** Where versions that knew one computer kept it. */
        val OLD = listOf("computer", "computerName", "linux", "firstTry", "macAppReady")
    }
}
