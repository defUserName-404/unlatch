package com.defusername.unlatch.ui.home

import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.Platform

/** The pages of setting up a computer, in this order. */
enum class SetupStep { KIND, INSTALL, CONNECT, LINK, PASSWORD }

/** How far one computer is set up, and what else the home screen needs to know. */
data class Setup(
    val platform: Platform = Platform.MAC,
    val macApp: Boolean = false,
    val bluetoothAllowed: Boolean = false,
    val computer: String? = null,
    val linked: Boolean = false,
    val passwordSaved: Boolean = false,
    val enabled: Boolean = true,
    /** Setup is done, but no unlock has worked yet. */
    val firstTry: Boolean = false,
    /** Of the computer. */
    val id: String = Computer.FIRST,
) {
    val name get() = computer ?: "New ${platform.label}"

    /** The first step still to do. An earlier one can become undone again, for example if the fingerprints change. */
    val next: SetupStep?
        get() = when {
            !macApp -> SetupStep.KIND
            computer == null -> SetupStep.CONNECT
            linked && (passwordSaved || platform == Platform.LINUX) -> null
            !bluetoothAllowed -> SetupStep.CONNECT // Nothing after it works without.
            !linked -> SetupStep.LINK
            else -> SetupStep.PASSWORD
        }

    /** Android can still take Bluetooth away from it, in its settings. */
    val complete get() = next == null

    companion object {
        /** Linux needs no password. */
        fun steps(platform: Platform) = if (platform == Platform.MAC) SetupStep.entries else SetupStep.entries - SetupStep.PASSWORD
    }
}
