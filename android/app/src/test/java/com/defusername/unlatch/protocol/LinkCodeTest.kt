package com.defusername.unlatch.protocol

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkCodeTest {
    private val key = LinkCode.keyFrom("ABCD-EFGH-JKLM-NPQR")!!

    /** The same values are checked in mac/Tests, so both sides must agree. */
    @Test fun matchesTheMacHelper() {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
        assertEquals("d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848", LinkCode.hex(mac.doFinal(LinkCode.signedText("nonce-1", true))))
        assertEquals("67ccf96f7ee501a0c97df837349b8cabaffb53857db134f7b6afde1f79e83c57", LinkCode.hex(mac.doFinal(LinkCode.signedText("nonce-1", false))))
    }

    @Test fun ignoresCaseAndSeparators() = assertArrayEquals(key, LinkCode.keyFrom(" abcd efgh jklm npqr"))

    @Test fun readsOnlyItsOwnQrCodes() {
        assertEquals("ABCDEFGHJKLMNPQR", LinkCode.fromQr("unlatch:ABCDEFGHJKLMNPQR"))
        for (bad in listOf("ABCDEFGHJKLMNPQR", "https://example.com", "unlatch:", "unlatch:ABCD")) assertNull(LinkCode.fromQr(bad))
    }

    @Test fun refusesIncompleteOrWrongCodes() {
        for (bad in listOf("", "ABCD-EFGH", "ABCD-EFGH-JKLM-NPQ1", "ABCD-EFGH-JKLM-NPQRS")) assertNull(LinkCode.keyFrom(bad))
    }
}
