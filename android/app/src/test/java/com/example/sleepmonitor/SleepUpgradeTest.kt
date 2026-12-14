package com.example.sleepmonitor

import com.example.sleepmonitor.alarm.*
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class SleepUpgradeTest {
    private val zone = ZoneId.systemDefault()
    private val monday = LocalDate.of(2026, 9, 7)
    private fun time(day: LocalDate, h: Int) = day.atTime(h,0).atZone(zone).toInstant().toEpochMilli()

    @Test fun recurringAlarmAndSnoozeSurviveMidnight() {
        val start = time(monday, 23)
        assertEquals(time(monday.plusDays(1), 7),nextTime(420,start,2,zone))
        assertEquals(time(monday.plusDays(7), 7),nextTime(420,start,1,zone))
        val row = WakeAlarm("one", 420, 0, "", 0, start)
        assertEquals(0L, row.afterRing(start,0).at)
        for (snooze in listOf(5,10,15)) assertEquals(start+snooze*60000L,row.afterRing(start,snooze).at)
    }

    @Test fun bootRestoresFutureEventsAndDiscardsExpiredTimers() {
        val timer = MusicPlan(1000,4000,"song")
        assertEquals(timer,timer.restore(500))
        assertEquals(timer.copy(start=0),timer.restore(2000))
        assertEquals(MusicPlan(),timer.restore(4000))
        assertEquals(.5f,fadeLevel(3000,0,30000),.001f)
        assertEquals(.5f,fadeLevel(22500,0,30000),.001f)
    }

    @Test fun sleepMusicStartsAtSelectedLevelAndRespectsStopTimer() {
        assertEquals(1f, fadeLevel(1000, 1000, 0, immediate = true), .001f)
        assertEquals(.5f, fadeLevel(1000, 1000, 8500, immediate = true), .001f)
        assertEquals(0f, fadeLevel(8500, 1000, 8500, immediate = true), .001f)
    }

    @Test fun reportIgnoresGapsAndCombinesSessionsByWakeDate() {
        val overnight = SleepSession("a",time(monday.minusDays(1),23),time(monday,6),5)
        val nap = SleepSession("b",time(monday,12),time(monday,13))
        val third = SleepSession("c",time(monday.plusDays(2),0),time(monday.plusDays(2),6),2)
        val week = SleepWindow(monday,monday.plusDays(6))
        val report = NightReport(week.filter(listOf(overnight,nap,third,nap.copy(deleted=true),third.copy(end=null))),emptyMap(),480)
        assertEquals(2,report.totals.size)
        assertEquals(420L,report.mean)
        assertEquals(1,report.goalDays)
        assertEquals(3.5,report.score!!,.01)
        assertEquals(3,report.advice(Settings()).size)
        assertTrue(report.measures.isEmpty())
    }

    @Test fun demoMonthCoversThirtyCompletedNightsWithRoomHistory() {
        val day = LocalDate.of(2026, 12, 12)
        val morning = day.atTime(3, 0).atZone(zone)
        val afternoon = day.atTime(15, 0).atZone(zone)
        val beforeWake = demoMonth(morning)
        val rows = demoMonth(afternoon)
        assertEquals(day.minusDays(1), beforeWake.last().date)
        assertTrue(beforeWake.all { it.end!! <= morning.toInstant().toEpochMilli() })
        assertEquals(beforeWake.drop(1), rows.dropLast(1))
        assertEquals((29L downTo 0L).map { day.minusDays(it) }, rows.map { it.date })
        assertEquals(30, rows.map { it.id }.toSet().size)
        assertTrue(rows.all { it.end!! in (it.start + 1)..afternoon.toInstant().toEpochMilli() })
        assertEquals((1..5).toSet(), rows.map { it.quality }.toSet())

        val mock = MockIoTRepository()
        val rooms = rows.associate { row ->
            val samples = mock.getSensorHistory(row.start, row.end!!).samples
            assertEquals(25, samples.size)
            assertTrue(samples.all { it.source == "demo" && it.timestamp in row.start..row.end!! })
            row.id to NightRoom(samples.size, samples.map { it.temperature!! }.average(),
                samples.map { it.humidity!! }.average(), samples.map { it.lightAdc!! }.average(),
                samples.map { it.lightMillivolts!! }.average(), null)
        }
        val report = NightReport(rows, rooms, 480)
        assertEquals(30, report.totals.size)
        assertEquals(4, report.comparisons().size)
        assertTrue(rooms.values.map { it.temperature }.distinct().size > 1)
    }

    @Test fun calendarHandlesLeapYearAndPriorMonth() {
        val date = LocalDate.of(2024,3,31)
        val custom = SleepWindow(date.minusDays(9),date)
        assertEquals(29,reportPeriod(2,date,date,custom).previous(2).until.dayOfMonth)
        assertEquals(custom,reportPeriod(4,date,date,custom))
        assertEquals(1,reportPeriod(3,date,date,custom).from.dayOfYear)
        assertEquals(date.minusDays(10),custom.previous(4).until)
    }
}
