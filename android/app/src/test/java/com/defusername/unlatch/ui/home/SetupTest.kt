package com.defusername.unlatch.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest {
    private fun open(setup: Setup) = (1..Setup.STEPS).filter(setup::canOpen)

    @Test fun oneStepAfterTheOther() {
        assertEquals(listOf(1), open(Setup()))
        assertEquals(listOf(2), open(Setup(bluetoothAllowed = true)))
        assertEquals(listOf(2, 3), open(Setup(bluetoothAllowed = true, computer = "Mac")))
        assertEquals(listOf(2, 3, 4), open(Setup(bluetoothAllowed = true, computer = "Mac", linked = true)))
    }

    /** Bluetooth was taken away in Android's settings after setup. */
    @Test fun theFirstStepCanBeRepeated() =
        assertEquals(listOf(1), open(Setup(computer = "Mac", linked = true, passwordSaved = true)))

    @Test fun complete() = assertTrue(Setup(true, "Mac", true, true).complete)
}
