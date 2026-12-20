package com.defusername.unlatch.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MacMessageTest {
    /** The same lines are written in mac/Tests/UnlatchCoreTests/WireTests.swift. */
    @Test fun readsEveryMessage() {
        assertEquals(MacMessage.State(true), MacMessage.parse("STATE LOCKED"))
        assertEquals(MacMessage.Reply("x", false, "sig"), MacMessage.parse("REPLY x UNLOCKED sig"))
    }

    @Test fun refusesEverythingElse() {
        val bad = listOf(
            "", "WANT", "STATE", "STATE locked", "REPLY x LOCKED", "REPLY x LOCKED sig extra",
        )
        for (line in bad) assertNull(line, MacMessage.parse(line))
    }
}
