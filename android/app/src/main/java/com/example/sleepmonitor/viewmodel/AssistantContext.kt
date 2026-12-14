package com.example.sleepmonitor.viewmodel

import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Chi gui so lieu tong hop khi cho phep ca nhan hoa. Ghi chu rieng o lai tren may. */
fun assistantContext(state: AppState): JSONObject {
    val cutoff = LocalDate.now().minusDays(6)
    val sessions =
        state.sessions.filter {
            !it.deleted &&
                it.end != null &&
                !it.date.isBefore(cutoff) &&
                !it.date.isAfter(LocalDate.now())
        }
    val days = JSONArray()
    sessions
        .groupBy { it.date }
        .toSortedMap()
        .forEach { (day, rows) ->
            val qualities = rows.filter { it.quality > 0 }.map { it.quality }
            days.put(
                JSONObject()
                    .put("date", day.toString())
                    .put("minutes", rows.sumOf { it.durationMinutes }.coerceAtMost(2880))
                    .put("quality", if (qualities.isEmpty()) 0.0 else qualities.average())
            )
        }
    return JSONObject()
        .put("source", if (state.connection.demo) "demo" else "live")
        .put("days", days)
        .apply {
            val today = LocalDate.now()
            val month = SleepWindow(today.minusDays(29), today)
            val report = NightReport(month.filter(state.sessions), state.nights.rooms, state.goal)
            val current = state.environment.current
            val online =
                state.connection.demo || state.serverReachable && state.environment.status.online
            if (report.rows.isNotEmpty()) {
                val analysis = report.contextData(month)
                if (
                    online &&
                        current != null &&
                        current.source != "simulator" &&
                        System.currentTimeMillis() - current.timestamp in 0L..30000L
                ) {
                    analysis.remove("similar")
                    report.addNeighbours(
                        analysis,
                        report.similarNights(listOf(current).nightRoom()),
                    )
                    analysis.put("reference", "current")
                }
                put("analysis", analysis)
            }
            put(
                "environment",
                state.environment.roomContext(state.settings, online, state.connection.demo),
            )
        }
}
