package com.defusername.unlatch.core

/** What the user needs to know right now. Shown in the app and in the notification. */
enum class Status(val title: String, val detail: String, val type: EventType) {
    OFF("Off", "Turn on Use Unlatch to unlock your computer.", EventType.APP),
    BLUETOOTH_OFF("Bluetooth is off", "Turn it on to unlock your computer.", EventType.CONNECTION),
    BLUETOOTH_STUCK("Bluetooth is stuck", "Turn Bluetooth off and on again.", EventType.PROBLEM),
    UPDATING("Updating", "Unlatch will be back in a moment.", EventType.APP),
    MAC_AWAY("Computer not connected", "It may be asleep, out of range, or have Bluetooth off.", EventType.CONNECTION),
    LINUX_AWAY("Computer not connected", "It may be asleep, out of range, or not running Unlatch.", EventType.CONNECTION),
    HELPER_AWAY("Waiting for your computer", "Open Unlatch on it.", EventType.CONNECTION),
    PHONE_TOO_OLD("Update needed", "Your computer has a newer Unlatch. This phone needs it too.", EventType.PROBLEM),
    MAC_TOO_OLD("Update your computer", "This phone has a newer Unlatch than your computer.", EventType.PROBLEM),
    NOT_LINKED("Link code needed", "Scan or type the code shown by Unlatch on your computer.", EventType.APP),
    NO_PASSWORD("Password needed", "Save your Mac password to finish.", EventType.APP),
    READY("Connected", "Your computer is unlocked. Nothing to do.", EventType.CONNECTION),
    LOCKED("Computer locked", "Tap, then touch the fingerprint sensor.", EventType.UNLOCK),
    UNLOCKING("Unlocking…", "This takes a few seconds.", EventType.UNLOCK),
    ;

    companion object {
        /** In all others, the status says something more useful than the last failure does. */
        val KEEPS_PROBLEM = setOf(LOCKED, NO_PASSWORD, NOT_LINKED)

        /** With several computers: what the user can act on comes before what is fine, and that before what is away. */
        val MOST_USEFUL_FIRST = listOf(
            UPDATING, UNLOCKING, LOCKED, BLUETOOTH_STUCK, PHONE_TOO_OLD, MAC_TOO_OLD, NOT_LINKED, NO_PASSWORD,
            READY, HELPER_AWAY, MAC_AWAY, LINUX_AWAY, BLUETOOTH_OFF, OFF,
        )

        fun away(platform: Platform) = if (platform == Platform.MAC) MAC_AWAY else LINUX_AWAY
    }
}
