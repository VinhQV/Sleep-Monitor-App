package com.example.sleepmonitor.alarm

import java.time.*
import java.util.Locale

fun timeLabel(minute: Int) = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)

fun remaining(until: Long, now: Long): String {
    val seconds = ((until - now + 999) / 1000).coerceAtLeast(0)
    return String.format(
        Locale.US,
        "%02d:%02d:%02d",
        seconds / 3600,
        seconds / 60 % 60,
        seconds % 60,
    )
}

// Bit 0 la thu Hai. Mat na bang 0 nghia la bao thuc mot lan.
fun nextTime(minute: Int, after: Long, mask: Int = 0, zone: ZoneId = ZoneId.systemDefault()): Long {
    val day = Instant.ofEpochMilli(after).atZone(zone).toLocalDate()
    for (offset in 0L..7L) {
        val date = day.plusDays(offset)
        if (mask != 0 && mask and (1 shl (date.dayOfWeek.value - 1)) == 0) continue
        val occurrence =
            date.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
        if (occurrence > after) return occurrence
    }
    error("Ngày lặp không hợp lệ")
}

data class WakeAlarm(
    val id: String,
    val minute: Int,
    val days: Int,
    val tone: String,
    val target: Int,
    val at: Long,
    val snoozed: Boolean = false,
) {
    fun afterRing(now: Long, snooze: Int): WakeAlarm {
        val next =
            when {
                snooze > 0 -> now + snooze * 60000L
                days == 0 -> 0L
                else -> nextTime(minute, maxOf(at, now), days)
            }
        return copy(at = next, snoozed = snooze > 0)
    }
}

data class MusicPlan(val start: Long = 0, val stop: Long = 0, val uri: String = "") {
    fun restore(now: Long): MusicPlan {
        if (stop in 1..now) return MusicPlan()
        if (start in 1..now) return copy(start = 0)
        return this
    }
}

// Khi ghi ngu, dung ngay muc am luong da chon. Van giam am o cuoi lich hen.
fun fadeLevel(now: Long, started: Long, end: Long, immediate: Boolean = false): Float {
    val fadeIn = if (immediate) 1f else (now - started) / 6000f
    val fadeOut = if (end > 0) (end - now) / 15000f else 1f
    return minOf(fadeIn, fadeOut).coerceIn(0f, 1f)
}
