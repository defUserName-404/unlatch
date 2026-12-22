package com.defusername.unlatch.core

import kotlinx.coroutines.flow.MutableStateFlow

/** What the user needs to know right now. Shown in the app and in the notification. */
enum class Status(val title: String, val detail: String) {
    OFF("Off", "Turn on Use Unlatch to unlock your Mac."),
    BLUETOOTH_OFF("Bluetooth is off", "Turn it on to unlock your Mac."),
    BLUETOOTH_STUCK("Bluetooth is stuck", "Turn Bluetooth off and on again."),
    UPDATING("Updating", "Unlatch will be back in a moment."),
    MAC_AWAY("Mac not connected", "It may be asleep, out of range, or have Bluetooth off."),
    HELPER_AWAY("Waiting for the Mac app", "Open Unlatch on your Mac."),
    PHONE_TOO_OLD("Update needed", "Your Mac has a newer Unlatch. This phone needs it too."),
    MAC_TOO_OLD("Update your Mac app", "This phone has a newer Unlatch than your Mac."),
    NOT_LINKED("Link code needed", "Scan or type the code shown by Unlatch on your Mac."),
    NO_PASSWORD("Password needed", "Save your Mac password to finish."),
    READY("Connected", "Your Mac is unlocked. Nothing to do."),
    LOCKED("Mac locked", "Tap, then touch the fingerprint sensor."),
    UNLOCKING("Unlocking…", "This takes a few seconds."),
    ;

    companion object {
        val current = MutableStateFlow(OFF)

        /** The connected Mac app's version. Null if not connected, or if it did not say. */
        val macVersion = MutableStateFlow<String?>(null)
    }
}
