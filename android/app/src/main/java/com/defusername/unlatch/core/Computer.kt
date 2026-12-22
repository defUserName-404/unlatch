package com.defusername.unlatch.core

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
) {
    /**
     * Where a secret of this computer is kept. The first computer has the plain names, from when there was
     * only one: Android Keystore cannot rename a key, so any other name would lose the link and the password.
     */
    fun secret(name: String) = if (id == FIRST) name else "$name-$id"

    companion object {
        const val FIRST = "first"

        /** One line per computer, with tabs between the parts. The name comes last. */
        fun write(computers: List<Computer>) = computers.joinToString("\n") {
            listOf(it.id, it.platform.name, it.address.orEmpty(), it.firstTry, it.name.orEmpty().replace(CONTROL, " ")).joinToString("\t")
        }

        /** Leaves out what it cannot read. */
        fun read(text: String): List<Computer> = text.split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            val platform = Platform.entries.firstOrNull { it.name == parts.getOrNull(1) }
            if (parts.size != 5 || parts[0].isEmpty() || platform == null) null
            else Computer(parts[0], platform, parts[2].ifEmpty { null }, parts[4].ifEmpty { null }, parts[3] == "true")
        }

        private val CONTROL = Regex("\\p{Cntrl}")
    }
}
