package com.example.sleepmonitor.domain

import java.time.*
import kotlin.math.roundToInt
import kotlin.math.sin

// Tao lai du lieu mau theo ngay de nhat ky, so do va bieu do khop nhau.
private data class DemoNight(
    val minutes: Int,
    val rating: Int,
    val awakenings: Int,
    val temperature: Double,
    val humidity: Int,
    val lightAdc: Int,
)

// Moi ngay thuc day co cung du lieu mau trong nhat ky, phat lai va bieu do.
private val profiles =
    listOf(
        DemoNight(456, 4, 1, 25.3, 61, 142),
        DemoNight(386, 2, 3, 28.5, 69, 316),
        DemoNight(495, 5, 0, 24.8, 58, 84),
        DemoNight(420, 3, 1, 26.4, 63, 164),
        DemoNight(479, 4, 0, 25.1, 56, 121),
        DemoNight(515, 5, 0, 24.6, 57, 76),
        DemoNight(438, 3, 2, 26.8, 65, 198),
        DemoNight(361, 2, 3, 27.9, 71, 273),
        DemoNight(472, 4, 1, 25.7, 62, 138),
        DemoNight(482, 5, 0, 24.5, 55, 91),
        DemoNight(410, 3, 2, 26.0, 64, 240),
        DemoNight(445, 4, 1, 26.9, 59, 150),
        DemoNight(349, 1, 4, 29.1, 73, 390),
        DemoNight(498, 5, 0, 25.0, 56, 103),
        DemoNight(463, 4, 1, 24.9, 61, 118),
    )

private fun profile(day: LocalDate) =
    profiles[Math.floorMod(day.toEpochDay(), profiles.size.toLong()).toInt()]

fun demoMonth(now: ZonedDateTime): List<SleepSession> {
    val today = now.toLocalDate()
    fun wakeTime(day: LocalDate): ZonedDateTime {
        val weekend = day.dayOfWeek.value >= 6
        val variation = Math.floorMod(day.toEpochDay() * 19, 47L)
        return day.atTime(if (weekend) 7 else 6, 5).atZone(now.zone).plusMinutes(variation)
    }
    val last = if (wakeTime(today).isAfter(now)) today.minusDays(1) else today
    return (29L downTo 0L).map { offset ->
        val day = last.minusDays(offset)
        val night = profile(day)
        val minutes = night.minutes + Math.floorMod(day.toEpochDay() * 13, 21L) - 10
        val end = wakeTime(day).toInstant().toEpochMilli()
        SleepSession(
            "demo-night-$day",
            end - minutes * 60000,
            end,
            night.rating,
            interrupted = night.awakenings > 0,
            awakenings = night.awakenings,
        )
    }
}

fun demoSample(time: Long): SensorSample {
    // Buoi toi va sang hom sau thuoc cung mot dem mau.
    val local = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    val night = profile(local.toLocalDate().plusDays(if (local.hour >= 12) 1 else 0))
    val daylight = if (local.hour in 8..17) 1250 else 0
    val adc = (night.lightAdc + daylight + sin(time / 2100000.0) * 36).roundToInt()
    return SensorSample(
        "demo-$time",
        time,
        night.temperature + sin(time / 3400000.0) * .65,
        night.humidity + sin(time / 2600000.0) * 3,
        null,
        "demo",
        adc.toDouble(),
        (adc * 3300.0 / 4095).roundToInt().toDouble(),
    )
}
