package com.example.sleepmonitor.domain

import java.time.*
import kotlin.math.roundToInt

/** Trung binh tung phien. dailyAverage gom cac phien cung ngay truoc khi tinh. */
fun averageMinutes(rows: List<SleepSession>): Long =
    rows
        .filter { it.end != null && !it.deleted }
        .map { it.durationMinutes }
        .let { if (it.isEmpty()) 0 else it.average().roundToInt().toLong() }

fun completed(rows: List<SleepSession>) = rows.filter { !it.deleted && it.end != null }

fun periodStart(month: Boolean, today: LocalDate = LocalDate.now()): LocalDate =
    if (month) today.withDayOfMonth(1)
    else today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun periodEnd(month: Boolean, anchor: LocalDate): LocalDate =
    if (month) anchor.withDayOfMonth(anchor.lengthOfMonth())
    else periodStart(false, anchor).plusDays(6)

fun periodRows(
    rows: List<SleepSession>,
    month: Boolean,
    today: LocalDate = LocalDate.now(),
): List<SleepSession> {
    val from = periodStart(month, today)
    return completed(rows).filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
}

fun periodTotals(
    rows: List<SleepSession>,
    month: Boolean,
    today: LocalDate = LocalDate.now(),
): List<Pair<LocalDate, Long?>> {
    val totals = dailyMinutes(periodRows(rows, month, today))
    val from = periodStart(month, today)
    return (0..java.time.temporal.ChronoUnit.DAYS.between(from, today)).map {
        from.plusDays(it).let { day -> day to totals[day] }
    }
}

// Cong mili giay truoc de tranh mat phan le khi mot ngay co nhieu giac ngan.
fun dailyMinutes(rows: List<SleepSession>) =
    completed(rows)
        .groupBy { it.date }
        .mapValues { (_, day) -> day.sumOf { it.durationMillis } / 60_000 }

fun dailyAverage(rows: List<SleepSession>): Long =
    dailyMinutes(rows).values.let { if (it.isEmpty()) 0 else it.average().roundToInt().toLong() }
