package com.example.sleepmonitor

import com.example.sleepmonitor.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class SleepAtlasTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val last = LocalDate.of(2026, 11, 27)
    private fun session(id: String, end: LocalDateTime, minutes: Long): SleepSession {
        val stop = end.atZone(zone).toInstant().toEpochMilli()
        return SleepSession(id, stop - minutes * 60000, stop)
    }

    @Test fun primarySessionUsesWakeDateAndIgnoresInvalidAndMissingNights() {
        val overnight = session("night", last.atTime(7,0), 480)
        val rows = listOf(overnight, session("nap", last.atTime(15,0), 90),
            session("previous", last.minusDays(14).atTime(7,0), 420),
            session("long", last.atTime(8,0), 1440),
            overnight.copy(id="deleted", deleted=true), overnight.copy(id="active", end=null))
        val night = atlasNights(rows, last, zone).single()
        assertEquals("night", night.session.id)
        assertEquals(last, night.date)
        assertEquals(180, night.midpoint)
    }

    @Test fun circularComparisonHandlesMidnightAndGroupsWithNoRepresentativeHour() {
        assertEquals(0, typicalMidpoint(listOf(1435,5)))
        assertNull(typicalMidpoint(listOf(110)))
        assertNull(typicalMidpoint(listOf(0,720)))
        assertEquals(20, clockShift(1430,10))
        assertEquals(-20, clockShift(10,1430))
        assertEquals(480, plannedDuration(23*60,7*60))
        assertEquals(0, plannedDuration(15,15))
    }

    @Test fun elapsedMidpointUsesActualInstantsAcrossDaylightSaving() {
        val ny = ZoneId.of("America/New_York")
        val start = LocalDateTime.parse("2026-03-07T23:00").atZone(ny).toInstant().toEpochMilli()
        val end = LocalDateTime.parse("2026-03-08T07:00").atZone(ny).toInstant().toEpochMilli()
        val night = atlasNights(listOf(SleepSession("dst", start, end)), LocalDate.parse("2026-03-08"), ny).single()
        assertEquals(420L, night.session.durationMinutes)
        assertEquals(210, night.midpoint)
    }
}
