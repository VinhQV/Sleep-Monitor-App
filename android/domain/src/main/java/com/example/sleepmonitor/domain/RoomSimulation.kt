package com.example.sleepmonitor.domain

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RoomScene(val label: String) {
    NORMAL("Dễ chịu"),
    HOT("Nóng ẩm"),
    COLD("Lạnh khô"),
    LAMP("Đèn sáng"),
}

// Du lieu mo phong dung lux. Du lieu XIAO giu don vi ADC goc.
fun simulateRoom(now: Long, scene: RoomScene): Environment {
    val rows =
        (288 downTo 0).map { steps ->
            val timestamp = now - steps * 300000L
            val phase = timestamp / 2400000.0
            val base = demoSample(timestamp)
            val ramp = ((24 - steps) / 18.0).coerceIn(0.0, 1.0)
            val (targetT, targetH) =
                when (scene) {
                    RoomScene.HOT -> 29.4 to 75.0
                    RoomScene.COLD -> 16.6 to 33.0
                    else -> 24.9 to 57.0
                }
            val temp = base.temperature!! * (1 - ramp) + (targetT + .22 * sin(phase)) * ramp
            val humidity = base.humidity!! * (1 - ramp) + (targetH + 1.2 * cos(phase)) * ramp
            val hour =
                java.time.Instant.ofEpochMilli(timestamp)
                    .atZone(java.time.ZoneId.systemDefault())
                    .hour
            val light =
                when {
                    steps <= 12 && scene == RoomScene.LAMP -> 286.0 + 15 * sin(phase)
                    steps <= 24 -> 7.0 + 2 * sin(phase)
                    hour in 7..17 -> 225.0 + 130 * sin(phase)
                    else -> 16.0 + 8 * cos(phase)
                }
            SensorSample(
                "sample-$scene-$timestamp",
                timestamp,
                temp,
                humidity,
                light.roundToInt().toDouble(),
                "demo",
            )
        }
    return Environment(
        rows.last(),
        rows,
        status = DeviceStatus(online = true, lastSeen = now, source = "demo"),
    )
}

fun List<SensorSample>.nightRoom() =
    NightRoom(
        size,
        mapNotNull { it.temperature }.meanOrNull(),
        mapNotNull { it.humidity }.meanOrNull(),
        mapNotNull { it.lightAdc }.meanOrNull(),
        mapNotNull { it.lightMillivolts }.meanOrNull(),
        mapNotNull { it.light }.meanOrNull(),
    )

fun demoRooms(sessions: List<SleepSession>): Map<String, NightRoom> {
    return completed(sessions).associate { row ->
        row.id to demoHistory(row.start, row.end!!).samples.nightRoom()
    }
}

// Dung cung 25 moc do cho bieu do, bao cao va chi tiet cua mot dem mau.
fun demoHistory(start: Long, end: Long): Environment {
    val rows = (0..24).map { demoSample(start + (end - start) * it / 24) }
    return Environment(
        rows.last(),
        rows,
        listOf(
            SleepEvent(
                "demo-event",
                start + (end - start) / 2,
                "light_change",
                "Giảm sáng theo lịch ngủ",
                "demo",
            )
        ),
    )
}
