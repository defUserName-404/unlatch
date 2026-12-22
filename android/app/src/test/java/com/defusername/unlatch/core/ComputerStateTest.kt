package com.defusername.unlatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComputerStateTest {
    private fun state(status: Status, hasKeyboard: Boolean = false) = ComputerState(status, hasKeyboard = hasKeyboard)
    private fun summary(vararg statuses: Status) = ComputerState.summary(statuses.map(::state))

    @Test fun everyStatusHasAPlace() = assertEquals(Status.entries.toSet(), Status.MOST_USEFUL_FIRST.toSet())

    @Test fun showsTheMostUsefulStatus() {
        assertEquals(Status.OFF, summary())
        for (status in Status.entries) assertEquals(status, summary(status))
        assertEquals(Status.LOCKED, summary(Status.READY, Status.LOCKED, Status.MAC_AWAY))
        assertEquals(Status.NOT_LINKED, summary(Status.READY, Status.NOT_LINKED))
        assertEquals(Status.READY, summary(Status.LINUX_AWAY, Status.READY))
    }

    @Test fun nothingToUnlock() {
        assertNull(ComputerState.toUnlock(emptyMap(), "a"))
        assertNull(ComputerState.toUnlock(mapOf("a" to state(Status.READY, hasKeyboard = true)), "a"))
    }

    @Test fun theOnlyLockedOne() {
        val states = mapOf("mac" to state(Status.READY, hasKeyboard = true), "linux" to state(Status.LOCKED))
        assertEquals("linux", ComputerState.toUnlock(states, "mac"))
    }

    @Test fun theKeyboardComesFirstAndThenTheLastOne() {
        val locked = mapOf("a" to state(Status.LOCKED), "b" to state(Status.LOCKED), "mac" to state(Status.LOCKED, hasKeyboard = true))
        assertEquals("mac", ComputerState.toUnlock(locked, "b"))
        assertEquals("b", ComputerState.toUnlock(locked - "mac", "b"))
        assertEquals("a", ComputerState.toUnlock(locked - "mac", "removed"))
        assertEquals("a", ComputerState.toUnlock(locked - "mac", null))
    }

    /** A second tap must not go on to the next computer. */
    @Test fun oneAtATime() =
        assertNull(ComputerState.toUnlock(mapOf("a" to state(Status.UNLOCKING), "b" to state(Status.LOCKED)), "b"))

    @Test fun saysWhichOneIsLocked() {
        val mac = Computer("mac", name = "My Mac")
        val linux = Computer("linux", Platform.LINUX, name = "Desk")
        val locked = mapOf("mac" to state(Status.LOCKED), "linux" to state(Status.READY))
        assertEquals("Computer locked", ComputerState.title(listOf(mac), locked - "linux"))
        assertEquals("My Mac is locked", ComputerState.title(listOf(mac, linux), locked))
        assertEquals("2 computers locked", ComputerState.title(listOf(mac, linux), locked + ("linux" to state(Status.LOCKED))))
        assertEquals("Connected", ComputerState.title(listOf(mac, linux), locked + ("mac" to state(Status.READY))))
    }

    @Test fun showsTheRightOneFirst() {
        assertNull(ComputerState.front(emptyMap(), "a"))
        assertEquals("b", ComputerState.front(mapOf("a" to state(Status.READY), "b" to state(Status.LOCKED)), "a"))
        assertEquals("a", ComputerState.front(mapOf("a" to state(Status.UNLOCKING), "b" to state(Status.LOCKED)), "b"))
        assertEquals("b", ComputerState.front(mapOf("a" to state(Status.LINUX_AWAY), "b" to state(Status.READY)), "a"))
        assertEquals("b", ComputerState.front(mapOf("a" to state(Status.READY), "b" to state(Status.READY, hasKeyboard = true)), "a"))
    }
}
