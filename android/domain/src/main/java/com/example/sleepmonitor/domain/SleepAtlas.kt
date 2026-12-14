package com.example.sleepmonitor.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.*

enum class DayKind(val label: String) {
    UNSET("Chưa chọn"),
    SCHEDULED("Có lịch"),
    FREE("Tự do"),
}

data class AtlasNight(
    val date: LocalDate,
    val session: SleepSession,
    val startMinute: Int,
    val endMinute: Int,
    val midpoint: Int,
)

fun atlasNights(rows: List<SleepSession>, lastDate: LocalDate, zone: ZoneId): List<AtlasNight> {
    val first = lastDate.minusDays(13)
    fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
    fun minute(ms: Long) = local(ms).toLocalTime().toSecondOfDay() / 60
    return rows
        .mapNotNull { row ->
            val end = row.end ?: return@mapNotNull null
            val date = local(end).toLocalDate()
            if (row.deleted || date !in first..lastDate || row.durationMinutes !in 1L..1439L)
                return@mapNotNull null
            AtlasNight(
                date,
                row,
                minute(row.start),
                minute(end),
                minute(row.start + (end - row.start) / 2),
            )
        }
        .groupBy { it.date }
        .values
        .map { nights ->
            nights.maxWith(
                compareBy<AtlasNight> { it.session.end!! - it.session.start }
                    .thenBy { it.session.id }
            )
        }
        .sortedBy { it.date }
}

fun atlasClock(minutes: Int): String {
    val time = Math.floorMod(minutes, 1440)
    return String.format(Locale.ROOT, "%02d:%02d", time / 60, time % 60)
}

// Tinh trung binh tren vong tron de 23:55 va 00:05 cach nhau 10 phut.
fun typicalMidpoint(minutes: List<Int>): Int? {
    if (minutes.size < 2) return null
    val angles = minutes.map { it * 2 * PI / 1440 }
    val x = angles.sumOf { cos(it) }
    val y = angles.sumOf { sin(it) }
    if (hypot(x, y) / minutes.size < 0.3) return null
    return Math.floorMod((atan2(y, x) * 1440 / (2 * PI)).roundToInt(), 1440)
}

fun clockShift(from: Int, to: Int) = Math.floorMod(to - from + 720, 1440) - 720

// Lich lap lai tinh theo dong ho dia phuong.
fun plannedDuration(bed: Int, wake: Int) = Math.floorMod(wake - bed, 1440)

fun sampleAtlas(last: LocalDate, zone: ZoneId): List<SleepSession> =
    (0L..13L).mapNotNull { offset ->
        if (offset == 8L) return@mapNotNull null
        val day = last.minusDays(offset)
        val free = day.dayOfWeek.value >= 6
        val wake = day.atTime(if (free) 9 else 6, ((offset * 7) % 40).toInt()).atZone(zone)
        val bed = wake.minusMinutes((if (free) 475 else 412) + offset * 3 % 31)
        SleepSession(
            "atlas-example-$offset",
            bed.toInstant().toEpochMilli(),
            wake.toInstant().toEpochMilli(),
        )
    }
