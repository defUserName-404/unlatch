package com.defusername.unlatch.bluetooth

/** One text line from the Mac helper. Must match mac/Sources/UnlatchCore/Wire.swift. */
sealed interface MacMessage {
    data class State(val locked: Boolean) : MacMessage
    data object Want : MacMessage
    data class Reply(val nonce: String, val locked: Boolean, val signature: String) : MacMessage

    companion object {
        fun parse(line: String): MacMessage? {
            val parts = line.trim().split(' ')
            return when {
                parts == listOf("WANT") -> Want
                parts.size == 2 && parts[0] == "STATE" -> lockWord(parts[1])?.let(::State)
                parts.size == 4 && parts[0] == "REPLY" -> lockWord(parts[2])?.let { Reply(parts[1], it, parts[3]) }
                else -> null
            }
        }

        private fun lockWord(word: String): Boolean? = when (word) {
            "LOCKED" -> true
            "UNLOCKED" -> false
            else -> null
        }
    }
}
