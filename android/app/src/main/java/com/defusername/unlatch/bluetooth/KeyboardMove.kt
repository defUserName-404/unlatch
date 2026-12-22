package com.defusername.unlatch.bluetooth

/**
 * Keeps order while the keyboard goes from one computer to another. Android connects it to a new one only
 * after the old one is really gone. No Android code, so it is unit tested. Computers are named by address.
 */
class KeyboardMove {
    private var leaving: String? = null
    private var quickTries = 0

    /** False until the last computer is gone. */
    val mayConnect get() = leaving == null

    /** Someone is waiting for the keyboard if [hurry], so the first failures are followed by another try at once. */
    fun begin(hurry: Boolean) {
        quickTries = if (hurry) QUICK_TRIES else 0
    }

    fun leave(address: String) {
        leaving = address
    }

    /** True if [address] is the one that had to go first, so now it is time to connect. */
    fun isGone(address: String): Boolean {
        if (leaving != address) return false
        leaving = null
        return true
    }

    /** Android never said that it is gone. Trying is better than waiting for good. */
    fun stopWaiting() {
        leaving = null
    }

    fun arrived() {
        leaving = null
        quickTries = 0
    }

    /** After a failure: true to try again at once, false to wait as usual. */
    fun tryQuickly(): Boolean = (quickTries > 0).also { if (it) quickTries-- }

    companion object {
        const val QUICK_TRIES = 3
    }
}
