package com.example.sleepmonitor.domain

import org.junit.Assert.*
import org.junit.Test

class CardReadingTest {
    @Test
    fun startHoldAndRemoveCard() {
        val start = cardReading(true, "session", null)
        assertEquals("session", start.sessionId)
        assertEquals(start, cardReading(true, "session", start.sessionId))
        assertNull(cardReading(false, null, start.sessionId).sessionId)
        assertNull(cardReading(true, null, null).sessionId)
    }

    @Test
    fun staleSignalCannotStartOrInterruptMusic() {
        assertNull(cardReading(null, "new", null).sessionId)
        assertEquals("old", cardReading(null, null, "old").sessionId)
        assertEquals("old", cardReading(null, "new", "old").sessionId)
    }
}
