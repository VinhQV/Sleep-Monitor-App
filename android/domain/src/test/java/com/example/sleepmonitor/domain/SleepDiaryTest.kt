package com.example.sleepmonitor.domain

import org.junit.Assert.*
import org.junit.Test

class SleepDiaryTest {
    private val rows = mutableMapOf<String, SleepSession>()
    private val now = 1_800_000_000_000L
    private val repository =
        object : SleepRepository {
            override fun getSleepSessions() = rows.values.toList()

            override fun saveSleepSession(s: SleepSession) {
                rows[s.id] = s
            }

            override fun synchronize() = Unit
        }
    private val diary = SleepDiary(repository) { now }

    @Test
    fun doubleTapCannotCreateTwoActiveSessions() {
        diary.start()
        assertThrows(IllegalStateException::class.java) { diary.start() }
        val row = rows.values.single()
        assertNull(row.end)
        assertEquals(row.id, diary.wake())
        assertEquals(now + 1_000L, rows[row.id]!!.end)
        assertNull(diary.wake())
    }

    @Test
    fun ratingPreservesTimesAndCountAndTrimsNotes() {
        diary.start()
        val id = diary.wake()!!
        diary.rate(id, 4, "a".repeat(2_100), true, 0)
        val result = rows.getValue(id)
        assertEquals(now, result.start)
        assertEquals(now + 1_000L, result.end)
        assertEquals(4, result.quality)
        assertEquals(2_000, result.notes.length)
        assertEquals(0, result.awakenings)
        assertTrue(result.interrupted)
    }

    @Test
    fun editingOlderRecordKeepsIdentityAndVersion() {
        rows["old"] = SleepSession("old", now - 60_000L, now, version = 7)
        val id = diary.saveManual("old", now - 120_000L, now, 5, "ok", false, null)
        assertEquals("old", id)
        val result = rows.values.single()
        assertEquals(7, result.version)
        assertNull(result.awakenings)
        assertEquals(2L, result.durationMinutes)
        diary.delete(id)
        assertTrue(rows.getValue(id).deleted)
        assertTrue(completed(rows.values.toList()).isEmpty())
    }

    @Test
    fun manualTimeLimitsAreInclusive() {
        val maximum = 48 * 3_600_000L
        fun save(start: Long, end: Long) = diary.saveManual(null, start, end, 0, "", false, null)
        assertThrows(IllegalArgumentException::class.java) { save(now, now) }
        assertThrows(IllegalArgumentException::class.java) { save(now, now - 1L) }
        assertThrows(IllegalArgumentException::class.java) { save(now - maximum - 1L, now) }
        assertThrows(IllegalArgumentException::class.java) { save(now, now + 60_001L) }
        assertTrue(rows.isEmpty())
        save(now - maximum, now)
        save(now, now + 60_000L)
        assertEquals(2, rows.size)
    }

    @Test
    fun deletedSessionCannotBlockNewSleep() {
        diary.start()
        diary.delete(rows.keys.single())
        diary.start()
        assertEquals(1, rows.values.count { !it.deleted && it.end == null })
    }
}
