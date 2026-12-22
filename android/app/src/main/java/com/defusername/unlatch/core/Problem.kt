package com.defusername.unlatch.core

import kotlinx.coroutines.flow.MutableStateFlow

/** Why the last unlock failed. Shown in the app until the next try, and as a notification. */
enum class Problem(val title: String, val detail: String, val fix: Fix) {
    NOT_UNLOCKED("Mac did not unlock", "If it keeps failing, save your password again.", Fix.TRY_AGAIN),
    NO_ANSWER("Your Mac did not answer", "The connection may have dropped.", Fix.TRY_AGAIN),
    CAPS_LOCK("Caps Lock is on", "Turn it off on your Mac.", Fix.TRY_AGAIN),
    EXPIRED("Fingerprint expired", "Your Mac took too long to answer.", Fix.TRY_AGAIN),
    LINK_CHANGED("Link your Mac again", "Its link code has changed.", Fix.LINK),
    NO_PASSWORD("No Mac password saved", "Save it to unlock your Mac.", Fix.PASSWORD),
    PASSWORD_LOST("Save your Mac password again", "The fingerprints on this phone changed.", Fix.PASSWORD),
    ;

    enum class Fix { TRY_AGAIN, LINK, PASSWORD }

    companion object {
        val current = MutableStateFlow<Problem?>(null)
    }
}
