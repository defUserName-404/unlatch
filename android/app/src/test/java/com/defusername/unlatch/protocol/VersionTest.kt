package com.defusername.unlatch.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    private fun v(text: String) = Version.parse(text)!!

    @Test fun comparesNumbersNotText() {
        assertTrue(v("1.9.0") < v("1.10.0"))
        assertTrue(v("1.0.9") < v("1.1.0\n"))
        assertEquals(v("1.2.3"), v("1.2.3-test"))
        assertTrue(v("0.0.0").isDevelopment)
    }

    /** The same pairs are checked in mac/Tests/UnlatchCoreTests/VersionTests.swift. */
    @Test fun onlyANewFirstNumberBreaksTheTwoApps() {
        assertTrue(v("1.0.0").worksWith(v("1.99.99")))
        assertFalse(v("1.9.0").worksWith(v("2.0.0")))
        assertFalse(v("2.0.0").worksWith(v("1.9.0")))
        assertTrue(v("0.0.0").worksWith(v("2.0.0")))
        assertTrue(v("2.0.0").worksWith(v("0.0.0")))
    }

    @Test fun refusesEverythingElse() {
        for (bad in listOf("", "1.2", "1.2.3.4", "v1.2.3", "1.x.3", "<html>")) assertNull(bad, Version.parse(bad))
    }
}
