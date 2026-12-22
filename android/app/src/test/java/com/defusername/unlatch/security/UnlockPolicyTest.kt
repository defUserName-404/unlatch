package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.MacMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockPolicyTest {
    private fun Reply(nonce: String, locked: Boolean) = MacMessage.Reply(nonce, locked, "sig")
    private var n = 0
    private val policy = UnlockPolicy { "n${++n}" }

    @Test fun neverTypesWithoutAFingerprint() = assertFalse(policy.mayType(A, Reply("n1", locked = true), 0))

    @Test fun typesOnceAfterAFingerprintAndALockedReply() {
        assertEquals("n1", policy.fingerprintGiven(A, 1_000))
        assertTrue(policy.mayType(A, Reply("n1", locked = true), 3_000))
        assertFalse("same reply again", policy.mayType(A, Reply("n1", locked = true), 3_001))
    }

    @Test fun neverTypesWhenMacSaysUnlocked() {
        policy.fingerprintGiven(A, 1_000)
        assertFalse(policy.mayType(A, Reply("n1", locked = false), 1_100))
    }

    @Test fun rejectsWrongAndLateReplies() {
        policy.fingerprintGiven(A, 0)
        assertFalse(policy.mayType(A, Reply("other", true), 100))
        assertFalse(policy.mayType(A, Reply("n1", true), 4_001))
    }

    @Test fun aSecondFingerprintReplacesTheFirstQuestion() {
        policy.fingerprintGiven(A, 0)
        policy.fingerprintGiven(A, 10)
        assertFalse(policy.mayType(A, Reply("n1", true), 20))
        assertTrue(policy.mayType(A, Reply("n2", true), 30))
    }

    @Test fun anotherComputerCannotAnswer() {
        policy.fingerprintGiven(A, 0)
        assertFalse(policy.mayType(B, Reply("n1", true), 10))
        assertTrue("and does not use up the question", policy.mayType(A, Reply("n1", true), 20))
    }

    @Test fun askingAnotherComputerEndsTheFirstQuestion() {
        policy.fingerprintGiven(A, 0)
        policy.fingerprintGiven(B, 10)
        assertFalse(policy.mayType(A, Reply("n1", true), 20))
        assertFalse(policy.mayType(A, Reply("n2", true), 20))
        assertTrue(policy.mayType(B, Reply("n2", true), 30))
    }

    /** Otherwise the password of one Mac would be typed into another. */
    @Test fun neverTypesIntoAnotherComputer() {
        assertFalse(policy.isRightKeyboard(null))
        policy.fingerprintGiven(B, 0)
        assertTrue(policy.mayType(B, Reply("n1", true), 10))
        assertFalse(policy.isRightKeyboard(A))
        assertFalse(policy.isRightKeyboard(null))
        assertTrue(policy.isRightKeyboard(B))
    }

    private companion object {
        const val A = "AA:BB:CC:DD:EE:01"
        const val B = "AA:BB:CC:DD:EE:02"
    }
}
