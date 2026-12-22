package com.defusername.unlatch.ui.home

import com.defusername.unlatch.core.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest {
    @Test fun oneStepAfterTheOther() {
        var setup = Setup()
        assertEquals(SetupStep.KIND, setup.next)
        setup = setup.copy(macApp = true)
        assertEquals(SetupStep.CONNECT, setup.next)
        setup = setup.copy(bluetoothAllowed = true, computer = "Mac")
        assertEquals(SetupStep.LINK, setup.next)
        setup = setup.copy(linked = true)
        assertEquals(SetupStep.PASSWORD, setup.next)
        assertFalse(setup.complete)
        assertTrue(setup.copy(passwordSaved = true).complete)
    }

    @Test fun linuxNeedsNoPassword() {
        assertTrue(Setup(Platform.LINUX, macApp = true, bluetoothAllowed = true, computer = "Linux", linked = true).complete)
        assertEquals(5, Setup.steps(Platform.MAC).size)
        assertEquals(SetupStep.LINK, Setup.steps(Platform.LINUX).last())
    }

    /** Bluetooth was taken away in Android's settings. */
    @Test fun setupThatIsNotDoneAsksForBluetoothAgain() =
        assertEquals(SetupStep.CONNECT, Setup(macApp = true, computer = "Mac").next)

    @Test fun setupThatIsDoneStaysDoneWithoutBluetooth() =
        assertTrue(Setup(macApp = true, computer = "Mac", linked = true, passwordSaved = true).complete)

    /** For example after the fingerprints on the phone changed. */
    @Test fun whatWasLostComesNext() {
        val setup = Setup(macApp = true, bluetoothAllowed = true, computer = "Mac", linked = true, passwordSaved = true)
        assertEquals(SetupStep.LINK, setup.copy(linked = false).next)
        assertEquals(SetupStep.PASSWORD, setup.copy(passwordSaved = false).next)
    }
}
