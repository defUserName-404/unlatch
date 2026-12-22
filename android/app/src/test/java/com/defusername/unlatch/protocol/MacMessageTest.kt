package com.defusername.unlatch.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MacMessageTest {
    /** The same lines are written in mac/Tests/UnlatchCoreTests/WireTests.swift. */
    @Test fun readsEveryMessage() {
        assertEquals(MacMessage.State(true), MacMessage.parse("STATE LOCKED"))
        assertEquals(MacMessage.Reply("x", false, "sig"), MacMessage.parse("REPLY x UNLOCKED sig"))
        assertEquals(MacMessage.AppVersion(Version(1, 2, 3)), MacMessage.parse("VERSION 1.2.3"))
    }

    /** The same lines are used in linux/tests/test_core.py. */
    @Test fun talksToLinux() {
        assertEquals(MacMessage.Challenge("n", "c1"), MacMessage.parse("CHALLENGE n c1"))
        assertEquals(MacMessage.Linked("n", "sig"), MacMessage.parse("LINKED n sig"))
        assertEquals(MacMessage.Refused("n"), MacMessage.parse("REFUSED n"))
        assertEquals("CHECK n", MacMessage.check("n"))
        assertEquals("LINK n key sig", MacMessage.link("n", "key", "sig"))
        assertEquals("UNLOCK n sig", MacMessage.unlock("n", "sig"))
    }

    /** The same line is read in mac/Tests/UnlatchCoreTests/WireTests.swift. */
    @Test fun writesItsVersion() = assertEquals("VERSION 1.2.3", MacMessage.version(Version(1, 2, 3)))

    @Test fun refusesEverythingElse() {
        val bad = listOf(
            "", "WANT", "STATE", "STATE locked", "REPLY x LOCKED", "REPLY x LOCKED sig extra",
            "VERSION", "VERSION 1.2", "VERSION 1.2.3 extra", "CHALLENGE", "CHALLENGE n", "CHALLENGE n c extra",
            "LINKED", "LINKED n", "LINKED n sig extra", "REFUSED", "REFUSED n extra",
        )
        for (line in bad) assertNull(line, MacMessage.parse(line))
    }
}
