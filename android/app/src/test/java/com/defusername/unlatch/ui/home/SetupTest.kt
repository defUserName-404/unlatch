package com.defusername.unlatch.ui.home

import com.defusername.unlatch.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest {
    private fun open(setup: Setup) = (1..setup.total).filter(setup::canOpen)

    @Test fun oneStepAfterTheOther() {
        var setup = Setup()
        assertEquals(listOf(1), open(setup))
        setup = setup.copy(macApp = true)
        assertEquals(listOf(1, 2), open(setup))
        setup = setup.copy(bluetoothAllowed = true)
        assertEquals(listOf(1, 3), open(setup))
        setup = setup.copy(computer = "Mac")
        assertEquals(listOf(1, 3, 4), open(setup))
        setup = setup.copy(linked = true)
        assertEquals(listOf(1, 3, 4, 5), open(setup))
        assertTrue(setup.copy(passwordSaved = true).complete)
    }

    @Test fun linuxNeedsNoPassword() {
        val setup = Setup(Platform.LINUX, macApp = true, bluetoothAllowed = true, computer = "Linux")
        assertEquals(listOf(1, 3, 4), open(setup))
        assertTrue(setup.copy(linked = true).complete)
        assertFalse(setup.copy(platform = Platform.MAC, linked = true).complete)
    }

    /** Bluetooth was taken away in Android's settings after setup. */
    @Test fun bluetoothCanBeAllowedAgain() =
        assertEquals(listOf(1, 2), open(Setup(macApp = true, computer = "Mac", linked = true, passwordSaved = true)))

    /** Bluetooth was allowed for the first one. */
    @Test fun anotherComputerSkipsBluetooth() {
        val setup = Setup(Platform.LINUX, bluetoothAllowed = true, id = "b2")
        assertEquals(listOf(1), open(setup))
        assertEquals(listOf(1, 3), open(setup.copy(macApp = true)))
    }
}
