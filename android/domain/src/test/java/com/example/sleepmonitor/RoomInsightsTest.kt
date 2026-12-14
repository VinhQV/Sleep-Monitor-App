package com.example.sleepmonitor

import com.example.sleepmonitor.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class RoomInsightsTest {
    private val now = ZonedDateTime.parse("2026-12-12T20:00:00+07:00")
    private val nights = demoMonth(now)
    private val report = NightReport(nights, demoRooms(nights), 480)

    @Test fun simulationsMatchAdviceAndNeverTreatAdcAsLux() {
        val advice = RoomScene.entries.map { scene ->
            val env = simulateRoom(now.toInstant().toEpochMilli(), scene)
            assertEquals(289, env.samples.size)
            assertTrue(env.samples.all { it.source == "demo" && it.lightAdc == null && it.light != null })
            assertTrue(env.samples.zipWithNext().all { (a,b) -> b.timestamp - a.timestamp == 300000L })
            roomAdvice(listOf(env.current!!).nightRoom(), env.samples.takeLast(25), Settings(), false)
        }
        assertFalse(advice[0].priority)
        assertTrue(advice[1].action.contains("Làm mát"))
        assertTrue(advice[2].action.contains("Giảm mức làm lạnh"))
        assertTrue(advice[2].action.contains("hút ẩm"))
        assertTrue(advice[1].action.contains("nguồn ẩm"))
        assertTrue(advice[3].action.contains("đèn"))
        val sample = NightRoom(25,24.0,56.0,3300.0,2700.0,null)
        assertFalse(roomAdvice(sample, emptyList(), Settings(lightMax = 1.0), true).priority)
        assertFalse(roomAdvice(sample.copy(temperature = null), emptyList(), Settings(), true).priority)
    }

    @Test fun neighbourhoodExcludesSelectedNightAndSparseOrUnrelatedData() {
        val target = nights.last { it.quality == 5 }
        val room = report.rooms.getValue(target.id)
        val peers = report.similarNights(room, target.date)!!
        assertEquals(5, peers.rows.size)
        assertTrue(peers.rows.none { it.date == target.date })
        assertTrue(peers.rating >= 4)
        assertNotNull(report.roomPattern())
        assertNull(report.similarNights(room.copy(humidity = null)))
        assertNull(report.similarNights(room.copy(temperature = 12.0)))
        assertNull(NightReport(nights.take(2), report.rooms, 480).similarNights(room))
        assertNull(NightReport(nights, report.rooms.mapValues { it.value.copy(count = 1) }, 480).similarNights(room))
    }

    @Test fun personalBaselineNeedsFiveOtherRatedNightsWithBothChannels() {
        val rated = nights.filter { it.quality >= 4 }.take(6)
        val rooms = rated.mapIndexed { i, row ->
            row.id to NightRoom(25, if (i == 5) 43.0 else 21.0 + i, 50.0 + i, null, null, null)
        }.toMap()
        val baseline = NightReport(rated, rooms, 480)
        assertEquals(RoomBaseline(6, 23.5, 52.5), baseline.roomBaseline())
        assertEquals(RoomBaseline(5, 23.0, 52.0), baseline.roomBaseline(rated.last().date))
        val partial = rooms + (rated[0].id to rooms.getValue(rated[0].id).copy(humidity = null))
        assertNull(NightReport(rated + rated[1], partial, 480).roomBaseline(rated.last().date))
        assertNull(NightReport(nights.filter { it.quality < 4 }, report.rooms, 480).roomBaseline())
    }

    @Test fun briefSpikesAndMissingReadingsDoNotInventAlerts() {
        val samples = List(10) { index -> SensorSample("s$index",index.toLong(),when(index) {
            0,1,2 -> 29.0
            3 -> null
            else -> 24.0
        },55.0,null,"demo",320.0) }
        val finding = roomAdvice(samples.nightRoom(), samples, Settings(), true)
        assertTrue(finding.priority)
        assertTrue(finding.evidence.contains("3/9"))
        assertFalse(roomAdvice(samples.nightRoom(),samples,Settings(temperatureMax=31.0),true).priority)
        assertFalse(roomAdvice(samples.last().let { listOf(it).nightRoom() },samples,Settings(),false).priority)
    }
}
