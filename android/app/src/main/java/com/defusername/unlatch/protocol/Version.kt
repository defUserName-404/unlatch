package com.defusername.unlatch.protocol

/** A version like 1.2.3. Must behave like mac/Sources/UnlatchCore/Version.swift. */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    val isDevelopment get() = this == Version(0, 0, 0)

    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)
    override fun toString() = "$major.$minor.$patch"

    companion object {
        /** Null for anything but three numbers. A suffix such as "-test" is dropped. */
        fun parse(text: String): Version? {
            val parts = text.trim().substringBefore('-').split('.').map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
            return if (parts.size == 3) Version(parts[0], parts[1], parts[2]) else null
        }
    }
}
