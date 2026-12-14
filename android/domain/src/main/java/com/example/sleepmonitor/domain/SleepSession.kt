package com.example.sleepmonitor.domain

import java.time.*

/** end = null khi dang ngu. Phien qua nua dem duoc tinh vao ngay thuc day. */
data class SleepSession(
    val id: String,
    val start: Long,
    val end: Long? = null,
    val quality: Int = 0,
    val notes: String = "",
    val interrupted: Boolean = false,
    val version: Int = 0,
    val deleted: Boolean = false,
    val dirty: Boolean = false,
    val awakenings: Int? = null,
) {
    val durationMillis: Long
        get() = ((end ?: System.currentTimeMillis()) - start).coerceAtLeast(0)

    val durationMinutes: Long
        get() = durationMillis / 60_000

    val date: LocalDate
        get() = Instant.ofEpochMilli(end ?: start).atZone(ZoneId.systemDefault()).toLocalDate()
}

val qualities = listOf("Chưa đánh giá", "Rất kém", "Kém", "Trung bình", "Tốt", "Rất tốt")
