package com.defusername.unlatch.ui.home

import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.core.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTextTest {
    private val mac = Setup(macApp = true, bluetoothAllowed = true, computer = "Mac", linked = true, passwordSaved = true)
    private val linux = mac.copy(platform = Platform.LINUX, computer = "Linux", passwordSaved = false, id = "b2")
    private val versions = Versions("1.4.0", "1.4.0", UpdateState(UpdateState.Step.IDLE), true)
    private fun text(setup: Setup, status: Status, problem: Problem? = null, looking: Looking = Looking.NO) =
        cardText(setup, ComputerState(status, problem), versions, looking)

    /** Nothing may leave the user with a card that says something is wrong and offers no way on. */
    @Test fun everyStateHasAWayOn() {
        val nothingToDo = setOf(Status.UNLOCKING, Status.READY, Status.UPDATING, Status.MAC_TOO_OLD) // The last one is done on the computer.
        for (setup in listOf(mac, linux)) for (status in Status.entries) {
            val text = text(setup, status)
            assertTrue("$status", text.title.isNotBlank() && text.detail.isNotBlank())
            assertEquals("$status", status in nothingToDo, text.tap == null)
        }
    }

    @Test fun everyProblemSaysWhatToDo() {
        for (problem in Problem.entries) {
            val text = text(mac, Status.LOCKED, problem)
            assertEquals(problem.title, text.title)
            assertTrue("$problem", text.button != null)
            val tap = when (problem.fix) {
                Problem.Fix.TRY_AGAIN -> CardTap.UNLOCK
                Problem.Fix.LINK -> CardTap.LINK
                Problem.Fix.PASSWORD -> CardTap.PASSWORD
            }
            assertEquals(tap, text.tap)
        }
    }

    @Test fun onlyALockedComputerCanBeUnlocked() {
        for (status in Status.entries) assertEquals("$status", status == Status.LOCKED, text(mac, status).tap == CardTap.UNLOCK)
        assertEquals(CardTap.TURN_ON, text(mac.copy(enabled = false), Status.LOCKED).tap)
        assertEquals(CardTap.ALLOW_BLUETOOTH, text(mac.copy(bluetoothAllowed = false), Status.LOCKED).tap)
        assertEquals(CardTap.SET_UP, text(mac.copy(linked = false), Status.LOCKED).tap)
    }

    @Test fun thePadlockIsOpenOnlyWhenTheComputerSaysSo() {
        for (status in Status.entries) assertEquals("$status", status == Status.READY, isUnlocked(mac, ComputerState(status)))
        assertFalse(isUnlocked(mac.copy(enabled = false), ComputerState(Status.READY)))
        assertFalse(isUnlocked(mac.copy(passwordSaved = false), ComputerState(Status.READY)))
    }

    @Test fun aTryToConnectEndsWithAnAnswer() {
        assertNull(text(mac, Status.MAC_AWAY, looking = Looking.NOW).tap)
        assertEquals(Status.MAC_AWAY.detail, text(mac, Status.MAC_AWAY, looking = Looking.FAILED).detail)
        assertEquals(Status.LINUX_AWAY.detail, text(linux, Status.LINUX_AWAY, looking = Looking.FAILED).detail)
    }

    @Test fun theCardShowsWhatTheUserPicked() {
        val states = mapOf("first" to ComputerState(Status.READY), "b2" to ComputerState(Status.LOCKED))
        val both = listOf(mac, linux)
        assertEquals("the locked one matters more", linux, onCard(both, states, null, null))
        assertEquals(mac, onCard(both, states, null, "first"))
        assertEquals("it was removed", linux, onCard(both, states, null, "gone"))
        val half = Setup(id = "c3")
        assertEquals("set up comes before half done", mac, onCard(listOf(half, mac), emptyMap(), null, null))
        assertEquals(half, onCard(listOf(half), emptyMap(), null, null))
        assertNull(onCard(emptyList(), emptyMap(), null, null))
    }
}
