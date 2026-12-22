package com.defusername.unlatch.protocol

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkCodeTest {
    private val keys = LinkCode.keysFrom("ABCD-EFGH-JKLM-NPQR")!!

    /** The same values are checked in mac/Tests and linux/tests, so all sides must agree. */
    @Test fun matchesTheComputer() {
        val key = SecretKeySpec(keys.reply, LinkCode.HMAC)
        assertEquals("d69c0b98143bdcecb66de7c37524b958997e57870fcfc3398d6c883b55141848", LinkCode.sign(key, "nonce-1", true))
        assertEquals("67ccf96f7ee501a0c97df837349b8cabaffb53857db134f7b6afde1f79e83c57", LinkCode.sign(key, "nonce-1", false))
    }

    /** The same values are checked in linux/tests. The key and signature are not Android's, but have the same form. */
    @Test fun matchesLinux() {
        val link = SecretKeySpec(keys.link, LinkCode.HMAC)
        assertEquals("0255632cb10f3ff4125ea1643c91b7050e49d955c4e5840d9f5f719fe386b57c", LinkCode.signLink(link, "nonce-1", PUBLIC))
        assertEquals("469432d16289c0dcf34d71efc5aee948e30d770107959d3ba66fd2bd2ab16fb0", LinkCode.signLinked(link, "nonce-1", PUBLIC))

        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes(P256_HEADER + PUBLIC)))
        assertEquals(PUBLIC, LinkCode.publicKey(key.encoded))
        val signature = Signature.getInstance("SHA256withECDSA").apply { initVerify(key) }
        signature.update(LinkCode.unlockText("nonce-1", "challenge-1").toByteArray())
        assertTrue(signature.verify(bytes(SIGNED)))
    }

    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun ignoresCaseAndSeparators() {
        val same = LinkCode.keysFrom(" abcd efgh jklm npqr")!!
        assertArrayEquals(keys.reply, same.reply)
        assertArrayEquals(keys.link, same.link)
    }

    @Test fun readsOnlyItsOwnQrCodes() {
        assertEquals("ABCDEFGHJKLMNPQR", LinkCode.fromQr("unlatch:ABCDEFGHJKLMNPQR"))
        for (bad in listOf("ABCDEFGHJKLMNPQR", "https://example.com", "unlatch:", "unlatch:ABCD")) assertNull(LinkCode.fromQr(bad))
    }

    @Test fun refusesIncompleteOrWrongCodes() {
        for (bad in listOf("", "ABCD-EFGH", "ABCD-EFGH-JKLM-NPQ1", "ABCD-EFGH-JKLM-NPQRS")) assertNull(LinkCode.keysFrom(bad))
    }

    private companion object {
        /** What comes before the point in the usual form of a P-256 key. */
        const val P256_HEADER = "3059301306072a8648ce3d020106082a8648ce3d030107034200"
        const val PUBLIC = "0460fed4ba255a9d31c961eb74c6356d68c049b8923b61fa6ce669622e60f29fb6" +
            "7903fe1008b8bc99a41ae9e95628bc64f2f1b20c2d7e9f5177a3c294d4462299"
        const val SIGNED = "3045022100aa5b0c15cd95897fa80eef7ba6d582c7ed143fed15f00283625a02f847e7911c" +
            "02207bf2537563cf103c22aec5466e338c82996c2bf3108319fb5bf7f01594af9829"
    }
}
