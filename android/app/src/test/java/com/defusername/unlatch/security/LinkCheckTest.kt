package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.MacMessage
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkCheckTest {
    private var count = 0
    private val check = LinkCheck { "check-${++count}" }
    private fun keys(code: String = "ABCDEFGHJKLMNPQR") = LinkCode.keysFrom(code)!!

    /** What the computer with [code] answers. */
    private fun reply(nonce: String, code: String = "ABCDEFGHJKLMNPQR", locked: Boolean = false) =
        MacMessage.Reply(nonce, locked, LinkCode.sign(SecretKeySpec(keys(code).reply, LinkCode.HMAC), nonce, locked))

    @Test fun theRightCodeIsProvenLockedOrNot() {
        for (locked in listOf(true, false)) {
            check.start(keys())
            assertArrayEquals(keys().reply, check.provenKeys(reply(check.question()!!, locked = locked))?.reply)
        }
    }

    @Test fun anotherCodeIsNot() {
        check.start(keys("ABCDEFGHJKLMNPQS"))
        val reply = reply(check.question()!!)
        assertTrue(check.isAnswer(reply))
        assertNull(check.provenKeys(reply))
    }

    @Test fun onlyTheLatestQuestionCounts() {
        check.start(keys())
        val old = check.question()!!
        check.question()
        assertFalse(check.isAnswer(reply(old)))
        assertNull(check.provenKeys(reply(old)))
    }

    @Test fun stoppingWipesTheKeys() {
        val keys = keys()
        check.start(keys)
        val nonce = check.question()!!
        check.stop()
        assertTrue((keys.reply + keys.unlock).all { it == 0.toByte() })
        assertNull(check.question())
        assertNull(check.provenKeys(reply(nonce)))
    }

    /** Checking a link code must never let the phone type. */
    @Test fun itsAnswersNeverAllowTyping() {
        var n = 0
        val policy = UnlockPolicy { "unlock-${++n}" }
        policy.fingerprintGiven("AA:BB:CC:DD:EE:01", 0)
        check.start(keys())
        val reply = reply(check.question()!!, locked = true)
        assertFalse(policy.isAnswer("AA:BB:CC:DD:EE:01", reply))
        assertFalse(policy.mayType("AA:BB:CC:DD:EE:01", reply, 1))
    }
}
