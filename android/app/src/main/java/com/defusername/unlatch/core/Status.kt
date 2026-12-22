package com.defusername.unlatch.core

import kotlinx.coroutines.flow.MutableStateFlow

/** What the user needs to know right now. Shown in the app and in the notification. */
enum class Status(val title: String, val detail: String) {
    OFF("Off", "Turn on Use Unlatch to unlock your computer."),
    BLUETOOTH_OFF("Bluetooth is off", "Turn it on to unlock your computer."),
    BLUETOOTH_STUCK("Bluetooth is stuck", "Turn Bluetooth off and on again."),
    UPDATING("Updating", "Unlatch will be back in a moment."),
    MAC_AWAY("Computer not connected", "It may be asleep, out of range, or have Bluetooth off."),
    LINUX_AWAY("Computer not connected", "It may be asleep, out of range, or not running Unlatch."),
    HELPER_AWAY("Waiting for your computer", "Open Unlatch on it."),
    PHONE_TOO_OLD("Update needed", "Your computer has a newer Unlatch. This phone needs it too."),
    MAC_TOO_OLD("Update your computer", "This phone has a newer Unlatch than your computer."),
    NOT_LINKED("Link code needed", "Scan or type the code shown by Unlatch on your computer."),
    NO_PASSWORD("Password needed", "Save your Mac password to finish."),
    READY("Connected", "Your computer is unlocked. Nothing to do."),
    LOCKED("Computer locked", "Tap, then touch the fingerprint sensor."),
    UNLOCKING("Unlocking…", "This takes a few seconds."),
    ;

    companion object {
        val current = MutableStateFlow(OFF)

        /** In all others, the status says something more useful than the last failure does. */
        val KEEPS_PROBLEM = setOf(LOCKED, NO_PASSWORD, NOT_LINKED)

        /** The version of Unlatch on the connected computer. Null if not connected, or if it did not say. */
        val macVersion = MutableStateFlow<String?>(null)
    }
}
