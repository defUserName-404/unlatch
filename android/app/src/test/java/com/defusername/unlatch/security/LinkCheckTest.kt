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
    private fun key(code: String = "ABCDEFGHJKLMNPQR") = LinkCode.keyFrom(code)!!

    /** What the Mac with [code] answers. */
    private fun reply(nonce: String, code: String = "ABCDEFGHJKLMNPQR", locked: Boolean = false) =
        MacMessage.Reply(nonce, locked, LinkCode.sign(SecretKeySpec(key(code), LinkCode.HMAC), nonce, locked))

    @Test fun theRightCodeIsProvenLockedOrNot() {
        for (locked in listOf(true, false)) {
            check.start(key())
            assertArrayEquals(key(), check.provenKey(reply(check.question()!!, locked = locked)))
        }
    }

    @Test fun anotherCodeIsNot() {
        check.start(key("ABCDEFGHJKLMNPQS"))
        val reply = reply(check.question()!!)
        assertTrue(check.isAnswer(reply))
        assertNull(check.provenKey(reply))
    }

    @Test fun onlyTheLatestQuestionCounts() {
        check.start(key())
        val old = check.question()!!
        check.question()
        assertFalse(check.isAnswer(reply(old)))
        assertNull(check.provenKey(reply(old)))
    }

    @Test fun stoppingWipesTheKey() {
        val key = key()
        check.start(key)
        val nonce = check.question()!!
        check.stop()
        assertTrue(key.all { it == 0.toByte() })
        assertNull(check.question())
        assertNull(check.provenKey(reply(nonce)))
    }

    /** Checking a link code must never let the phone type. */
    @Test fun itsAnswersNeverAllowTyping() {
        var n = 0
        val policy = UnlockPolicy { "unlock-${++n}" }
        policy.fingerprintGiven(0)
        check.start(key())
        val reply = reply(check.question()!!, locked = true)
        assertFalse(policy.isAnswer(reply))
        assertFalse(policy.mayType(reply, 1))
    }
}
