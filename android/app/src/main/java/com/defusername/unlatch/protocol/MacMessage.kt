package com.defusername.unlatch.protocol

/** One text line from the computer. Must match mac/Sources/UnlatchCore/Wire.swift and linux/unlatch_core.py. */
sealed interface MacMessage {
    data class State(val locked: Boolean) : MacMessage
    data class Reply(val nonce: String, val locked: Boolean, val signature: String) : MacMessage

    /** Not signed, so it may only ever lead to a look at GitHub. */
    data class AppVersion(val version: Version) : MacMessage

    /** Only from Linux, before a [Reply] with the same nonce: what to sign to unlock it. */
    data class Challenge(val nonce: String, val value: String) : MacMessage

    /** Only from Linux: this phone is linked now. */
    data class Linked(val nonce: String, val signature: String) : MacMessage

    /** Only from Linux: it did not link this phone, mostly because of a wrong or old code. Not signed. */
    data class Refused(val nonce: String) : MacMessage

    companion object {
        fun parse(line: String): MacMessage? {
            val parts = line.trim().split(' ')
            return when {
                parts.size == 2 && parts[0] == "STATE" -> lockWord(parts[1])?.let(::State)
                parts.size == 2 && parts[0] == "VERSION" -> Version.parse(parts[1])?.let(::AppVersion)
                parts.size == 4 && parts[0] == "REPLY" -> lockWord(parts[2])?.let { Reply(parts[1], it, parts[3]) }
                parts.size == 3 && parts[0] == "CHALLENGE" -> Challenge(parts[1], parts[2])
                parts.size == 3 && parts[0] == "LINKED" -> Linked(parts[1], parts[2])
                parts.size == 2 && parts[0] == "REFUSED" -> Refused(parts[1])
                else -> null
            }
        }

        fun check(nonce: String) = "CHECK $nonce"

        /** Asks Linux to link this phone. */
        fun link(nonce: String, public: String, signature: String) = "LINK $nonce $public $signature"

        fun unlock(nonce: String, signature: String) = "UNLOCK $nonce $signature"

        /** Tells the Mac app which version this is. Mac apps up to 1.1.0 ignore it. */
        fun version(version: Version) = "VERSION $version"

        private fun lockWord(word: String): Boolean? = when (word) {
            "LOCKED" -> true
            "UNLOCKED" -> false
            else -> null
        }
    }
}
