package com.defusername.unlatch.core

import org.junit.Assert.assertEquals
import org.junit.Test

class EventLogTest {
    @Test
    fun everyTypeSurvivesBeingSaved() = EventType.entries.forEach {
        val event = EventLog.Event("22 Dec 09:14:05", "Connected to Desk\tMac", it)
        assertEquals(event, EventLog.read(EventLog.write(event)))
    }

    @Test
    fun eventsFromOlderVersionsKeepTheirTextAndHaveNoType() {
        val line = "21 Dec 08:55:20\tStarted"
        val event = EventLog.read(line)
        assertEquals(EventLog.Event("21 Dec 08:55:20", "Started", null), event)
        assertEquals(line, EventLog.write(event))
    }

    @Test
    fun aTypeNameInsideAnOlderTextIsNotAType() {
        assertEquals(EventLog.Event("t", "APP stopped", null), EventLog.read("t\tAPP stopped"))
    }
}
