package com.defusername.unlatch.bluetooth

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyboardTest {
    private fun keys(c: Char) = Keyboard.reportFor(c)!!.let { it[0].toInt() to it[2].toInt() }

    @Test fun everyPrintableAsciiCharacterHasItsOwnKey() {
        val all = (' '..'~').map(::keys)
        assertEquals(95, all.toSet().size)
    }

    @Test fun knownKeys() {
        assertEquals(0 to 0x04, keys('a'))
        assertEquals(2 to 0x1D, keys('Z'))
        assertEquals(0 to 0x27, keys('0'))
        assertEquals(2 to 0x1F, keys('@'))
        assertEquals(0 to 0x33, keys(';'))
        assertEquals(2 to 0x34, keys('"'))
        assertEquals(0 to 0x35, keys('`'))
        assertEquals(2 to 0x38, keys('?'))
    }

    @Test fun refusesOtherCharacters() {
        for (c in "é€\n\t") assertNull(Keyboard.reportFor(c))
    }

    /** typePassword wipes each report, so reports must never be shared. */
    @Test fun reportsAreFreshCopies() {
        Keyboard.reportFor('a')!!.fill(0)
        assertEquals(0 to 0x04, keys('a'))
        assertArrayEquals(ByteArray(8), Keyboard.RELEASE)
    }
}
