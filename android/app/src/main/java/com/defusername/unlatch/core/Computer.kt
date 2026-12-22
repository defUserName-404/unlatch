package com.defusername.unlatch.core

import java.util.UUID

/** A computer that this phone unlocks, or is being set up to. */
data class Computer(
    val id: String,
    /** Before Linux was supported, it was always a Mac. */
    val platform: Platform = Platform.MAC,
    /** Its Bluetooth address, once chosen. */
    val address: String? = null,
    val name: String? = null,
    /** True from the end of setup until the first unlock works. */
    val firstTry: Boolean = false,
    /** The user said that its app is installed. Being linked also proves it. */
    val appReady: Boolean = false,
) {
    /**
     * Where a secret of this computer is kept. The first computer has the plain names, from when there was
     * only one: Android Keystore cannot rename a key, so any other name would lose the link and the password.
     */
    fun secret(name: String) = if (id == FIRST) name else "$name-$id"

    companion object {
        const val FIRST = "first"

        /**
         * Which Mac this phone is a keyboard for, as it can be that for only one at a time: the [last] one it was
         * used for, or else the first that is ready for it. During setup, a Mac that is not chosen yet.
         */
        fun keyboardOwner(computers: List<Computer>, last: String?): Computer? {
            val macs = computers.filter { it.platform == Platform.MAC }
            val chosen = macs.filter { it.address != null }
            return chosen.firstOrNull { it.id == last } ?: chosen.firstOrNull() ?: macs.firstOrNull()
        }

        fun newId() = UUID.randomUUID().toString().take(8)

        /** One line per computer, with tabs between the parts. The name comes last. */
        fun write(computers: List<Computer>) = computers.joinToString("\n") {
            listOf(it.id, it.platform.name, it.address.orEmpty(), it.firstTry, it.appReady, it.name.orEmpty().replace(CONTROL, " ")).joinToString("\t")
        }

        /** Leaves out what it cannot read. */
        fun read(text: String): List<Computer> = text.split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            val platform = Platform.entries.firstOrNull { it.name == parts.getOrNull(1) }
            if (parts.size != 6 || parts[0].isEmpty() || platform == null) null
            else Computer(parts[0], platform, parts[2].ifEmpty { null }, parts[5].ifEmpty { null }, parts[3] == "true", parts[4] == "true")
        }

        private val CONTROL = Regex("\\p{Cntrl}")
    }
}
