package com.example.sleepmonitor.domain

import java.time.*
import java.time.format.DateTimeFormatter

// Moi moc thoi gian luu bang mili giay. Khi hien thi, doi sang mui gio cua dien thoai.
fun durationText(minutes: Long) = "${minutes/60}h ${minutes%60}m"

fun elapsedText(millis: Long): String =
    when {
        millis <= 0 -> "0 giây"
        millis < 1_000 -> "< 1 giây"
        millis < 60_000 -> "${millis / 1_000} giây"
        else -> durationText(millis / 60_000)
    }

fun clockText(timestamp: Long) =
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))

fun dateText(timestamp: Long) =
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
