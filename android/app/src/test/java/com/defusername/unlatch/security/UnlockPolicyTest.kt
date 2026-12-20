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

    @Test fun neverTypesWithoutAFingerprint() = assertFalse(policy.mayType(Reply("n1", locked = true), 0))

    @Test fun typesOnceAfterAFingerprintAndALockedReply() {
        assertEquals("n1", policy.fingerprintGiven(1_000))
        assertTrue(policy.mayType(Reply("n1", locked = true), 3_000))
        assertFalse("same reply again", policy.mayType(Reply("n1", locked = true), 3_001))
    }

    @Test fun neverTypesWhenMacSaysUnlocked() {
        policy.fingerprintGiven(1_000)
        assertFalse(policy.mayType(Reply("n1", locked = false), 1_100))
    }

    @Test fun rejectsWrongAndLateReplies() {
        policy.fingerprintGiven(0)
        assertFalse(policy.mayType(Reply("other", true), 100))
        assertFalse(policy.mayType(Reply("n1", true), 4_001))
    }

    @Test fun aSecondFingerprintReplacesTheFirstQuestion() {
        policy.fingerprintGiven(0)
        policy.fingerprintGiven(10)
        assertFalse(policy.mayType(Reply("n1", true), 20))
        assertTrue(policy.mayType(Reply("n2", true), 30))
    }
}
