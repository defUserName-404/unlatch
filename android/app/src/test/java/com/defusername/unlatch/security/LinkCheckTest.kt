package com.defusername.unlatch.security

import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.MacMessage
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkCheckTest {
    private var count = 0
    private val check = LinkCheck { "check-${++count}" }
    private fun keys(code: String = "ABCDEFGHJKLMNPQR") = LinkCode.keysFrom(code)!!

    /** Asks a Mac, and returns the nonce. */
    private fun ask() = check.question()!!.removePrefix("CHECK ")

    /** What the computer with [code] answers. */
    private fun reply(nonce: String, code: String = "ABCDEFGHJKLMNPQR", locked: Boolean = false) =
        MacMessage.Reply(nonce, locked, LinkCode.sign(SecretKeySpec(keys(code).reply, LinkCode.HMAC), nonce, locked))

    @Test fun theRightCodeIsProvenLockedOrNot() {
        for (locked in listOf(true, false)) {
            check.start(keys())
            assertArrayEquals(keys().reply, check.provenKeys(reply(ask(), locked = locked))?.reply)
        }
    }

    @Test fun anotherCodeIsNot() {
        check.start(keys("ABCDEFGHJKLMNPQS"))
        val reply = reply(ask())
        assertTrue(check.isAnswer(reply))
        assertNull(check.provenKeys(reply))
    }

    @Test fun onlyTheLatestQuestionCounts() {
        check.start(keys())
        val old = ask()
        ask()
        assertFalse(check.isAnswer(reply(old)))
        assertNull(check.provenKeys(reply(old)))
    }

    @Test fun stoppingWipesTheKeys() {
        val keys = keys()
        check.start(keys)
        val nonce = ask()
        check.stop()
        assertTrue((keys.reply + keys.link).all { it == 0.toByte() })
        assertNull(check.question())
        assertNull(check.provenKeys(reply(nonce)))
    }

    /** Checking a link code must never let the phone type. */
    @Test fun itsAnswersNeverAllowTyping() {
        var n = 0
        val policy = UnlockPolicy { "unlock-${++n}" }
        policy.fingerprintGiven("AA:BB:CC:DD:EE:01", 0)
        check.start(keys())
        val reply = reply(ask(), locked = true)
        assertFalse(policy.isAnswer("AA:BB:CC:DD:EE:01", reply))
        assertFalse(policy.mayType("AA:BB:CC:DD:EE:01", reply, 1))
    }

    private fun linked(nonce: String, code: String = "ABCDEFGHJKLMNPQR", public: String = "key") =
        MacMessage.Linked(nonce, LinkCode.signLinked(SecretKeySpec(keys(code).link, LinkCode.HMAC), nonce, public))

    @Test fun linuxIsGivenTheKeyOfThisPhone() {
        check.start(keys(), "key")
        val proof = LinkCode.signLink(SecretKeySpec(keys().link, LinkCode.HMAC), "check-1", "key")
        assertEquals("LINK check-1 key $proof", check.question())
        assertArrayEquals(keys().reply, check.provenKeys(linked("check-1"))?.reply)
    }

    @Test fun onlyTheRightAnswerFromLinuxCounts() {
        check.start(keys(), "key")
        check.question()
        assertNull("another code", check.provenKeys(linked("check-1", code = "ABCDEFGHJKLMNPQS")))
        assertNull("another key", check.provenKeys(linked("check-1", public = "other")))
        assertNull("another question", check.provenKeys(linked("check-0")))
        assertNull("the answer of a Mac", check.provenKeys(reply("check-1")))
        assertNull("the own question, sent back", check.provenKeys(MacMessage.Linked("check-1", check.question()!!.substringAfterLast(' '))))
    }

    @Test fun aMacCannotAnswerAsLinux() {
        check.start(keys())
        assertNull(check.provenKeys(linked(ask())))
    }
}
