package com.defusername.unlatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComputerTest {
    private val mac = Computer(Computer.FIRST, Platform.MAC, "AA:BB:CC:DD:EE:01", "My Mac")
    private val linux = Computer("b2", Platform.LINUX, "AA:BB:CC:DD:EE:02", "Desktop", firstTry = true, appReady = true)

    @Test fun readsWhatItWrote() {
        val notChosenYet = Computer("c3", Platform.LINUX)
        for (list in listOf(emptyList(), listOf(mac), listOf(mac, linux, notChosenYet))) {
            assertEquals(list, Computer.read(Computer.write(list)))
        }
    }

    @Test fun aNameCannotBreakTheList() {
        val odd = mac.copy(name = "My\tMac\nAA")
        assertEquals(listOf(mac.copy(name = "My Mac AA"), linux), Computer.read(Computer.write(listOf(odd, linux))))
    }

    @Test fun leavesOutDamagedLines() {
        val text = "nonsense\n\tMAC\t\tfalse\tfalse\t\nx\tWINDOWS\t\tfalse\tfalse\t\n" + Computer.write(listOf(linux))
        assertEquals(listOf(linux), Computer.read(text))
        assertTrue(Computer.read("").isEmpty())
    }

    /** Changing these names would lose the link and the password on every phone that has the app. */
    @Test fun theFirstComputerKeepsTheOldNames() {
        assertEquals("helper-link", mac.secret("helper-link"))
        assertEquals("helper-link-b2", linux.secret("helper-link"))
    }
}
