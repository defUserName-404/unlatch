package com.defusername.unlatch.security

import com.defusername.unlatch.bluetooth.MacMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockPolicyTest {
    private fun Reply(nonce: String, locked: Boolean) = MacMessage.Reply(nonce, locked, "sig")
    private var n = 0
    private val policy = UnlockPolicy { "n${++n}" }

    @Test fun neverAsksWithoutAKeypressOnTheMac() = assertNull(policy.beginCheck(1_000))

    @Test fun typesAfterKeypressAndLockedReply() {
        policy.macWants(1_000)
        assertEquals("n1", policy.beginCheck(5_000))
        assertTrue(policy.acceptReply(Reply("n1", locked = true), 5_100))
    }

    @Test fun neverTypesWhenMacSaysUnlocked() {
        policy.macWants(1_000)
        policy.beginCheck(1_000)
        assertFalse(policy.acceptReply(Reply("n1", locked = false), 1_100))
    }

    @Test fun keypressExpires() {
        policy.macWants(1_000)
        assertNotNull(policy.beginCheck(16_000))
        policy.acceptReply(Reply("n1", false), 16_000)
        assertNull(policy.beginCheck(16_001))
    }

    @Test fun rejectsWrongLateOrReusedReplies() {
        policy.macWants(0)
        policy.beginCheck(0)
        assertFalse(policy.acceptReply(Reply("other", true), 100))
        assertFalse(policy.acceptReply(Reply("n1", true), 1_501))
        policy.beginCheck(2_000)
        assertTrue(policy.acceptReply(Reply("n2", true), 2_100))
        assertFalse(policy.acceptReply(Reply("n2", true), 2_200))
    }

    @Test fun oneAttemptUntilMacUnlocks() {
        policy.macWants(0)
        policy.typed()
        policy.macWants(100)
        policy.confirmedOnPhone()
        assertNull(policy.beginCheck(200))
        policy.macUnlocked()
        policy.macWants(300)
        assertNotNull(policy.beginCheck(400))
    }

    @Test fun confirmingOnPhoneAllowsAMinuteButStillNeedsAKeypress() {
        policy.confirmedOnPhone()
        assertNull(policy.beginCheck(0))
        policy.macWants(0)
        policy.confirmedOnPhone()
        assertNotNull(policy.beginCheck(60_000))
        policy.acceptReply(Reply("n1", false), 60_000)
        assertNull(policy.beginCheck(60_001))
    }

    @Test fun unlockingCancelsAPendingQuestion() {
        policy.macWants(0)
        policy.beginCheck(0)
        policy.macUnlocked()
        assertFalse(policy.acceptReply(Reply("n1", true), 10))
    }

    @Test fun parsesOnlyExactMessages() {
        assertEquals(MacMessage.Want, MacMessage.parse("WANT"))
        assertEquals(MacMessage.State(true), MacMessage.parse("STATE LOCKED"))
        assertEquals(Reply("x", false), MacMessage.parse("REPLY x UNLOCKED sig"))
        for (bad in listOf("", "want", "STATE", "STATE locked", "REPLY x LOCKED", "REPLY x LOCKED sig extra")) {
            assertNull(bad, MacMessage.parse(bad))
        }
    }
}
