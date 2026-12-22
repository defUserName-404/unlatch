package com.defusername.unlatch.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardMoveTest {
    private val move = KeyboardMove()

    @Test fun connectsAtOnceIfThereIsNothingToLeave() = assertTrue(move.mayConnect)

    @Test fun waitsUntilTheOldComputerIsGone() {
        move.leave(A)
        assertFalse(move.mayConnect)
        assertFalse("another one went away", move.isGone(B))
        assertFalse(move.mayConnect)
        assertTrue(move.isGone(A))
        assertTrue(move.mayConnect)
        assertFalse("only once", move.isGone(A))
    }

    @Test fun doesNotWaitForGood() {
        move.leave(A)
        move.stopWaiting()
        assertTrue(move.mayConnect)
        assertFalse("too late to matter", move.isGone(A))
    }

    /** The user picks B, and then A again before A was gone. */
    @Test fun thereAndBack() {
        move.leave(A)
        move.arrived() // A connected again.
        assertTrue(move.mayConnect)
        move.leave(A)
        assertTrue(move.isGone(A))
    }

    @Test fun hurriesOnlyAFewTimes() {
        assertFalse(move.tryQuickly())
        move.begin(hurry = true)
        assertEquals(KeyboardMove.QUICK_TRIES, generateSequence { move.tryQuickly() }.takeWhile { it }.count())
        move.begin(hurry = true)
        move.arrived()
        assertFalse("a later loss of connection is not urgent", move.tryQuickly())
        move.begin(hurry = true)
        move.begin(hurry = false)
        assertFalse(move.tryQuickly())
    }

    private companion object {
        const val A = "AA:BB:CC:DD:EE:01"
        const val B = "AA:BB:CC:DD:EE:02"
    }
}
