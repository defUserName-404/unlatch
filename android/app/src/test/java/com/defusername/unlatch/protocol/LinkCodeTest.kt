package com.defusername.unlatch.protocol

import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkCodeTest {
    private val keys = LinkCode.keysFrom("ABCD-EFGH-JKLM-NPQR")!!

    /** The same values are checked in mac/Tests and linux/tests, so all sides must agree. */
    @Test fun matchesTheComputer() {
        val key = SecretKeySpec(keys.reply, LinkCode.HMAC)
        assertEquals("d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848", LinkCode.sign(key, "nonce-1", true))
        assertEquals("67ccf96f7ee501a0c97df837349b8cabaffb53857db134f7b6afde1f79e83c57", LinkCode.sign(key, "nonce-1", false))
    }

    /** The same value is checked in linux/tests. */
    @Test fun signsWhatLinuxObeys() = assertEquals(
        "414afde68a28179546e314f43fb65cc1f439076a79ec3ff2e2315b10f0dadbd5",
        LinkCode.signUnlock(SecretKeySpec(keys.unlock, LinkCode.HMAC), "nonce-1", "challenge-1"),
    )

    @Test fun ignoresCaseAndSeparators() {
        val same = LinkCode.keysFrom(" abcd efgh jklm npqr")!!
        assertArrayEquals(keys.reply, same.reply)
        assertArrayEquals(keys.unlock, same.unlock)
    }

    @Test fun readsOnlyItsOwnQrCodes() {
        assertEquals("ABCDEFGHJKLMNPQR", LinkCode.fromQr("unlatch:ABCDEFGHJKLMNPQR"))
        for (bad in listOf("ABCDEFGHJKLMNPQR", "https://example.com", "unlatch:", "unlatch:ABCD")) assertNull(LinkCode.fromQr(bad))
    }

    @Test fun refusesIncompleteOrWrongCodes() {
        for (bad in listOf("", "ABCD-EFGH", "ABCD-EFGH-JKLM-NPQ1", "ABCD-EFGH-JKLM-NPQRS")) assertNull(LinkCode.keysFrom(bad))
    }
}
