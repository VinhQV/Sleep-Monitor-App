package com.example.sleepmonitor.data

import com.example.sleepmonitor.domain.*
import org.json.JSONArray
import org.json.JSONObject

// Gom cac chi so theo ky de AI so sanh. Khong dua noi dung ghi chu vao yeu cau.
private fun NightReport.numbers() =
    JSONObject().apply {
        put("days", totals.size)
        put("sessions", rows.size)
        put("averageMinutes", mean.takeIf { rows.isNotEmpty() })
        put("goalMinutes", goal)
        put("metGoal", goalDays)
        put("rating", score)
        put("bedMinute", bed)
        put("wakeMinute", wake)
        put(
            "recordedAwakenings",
            rows.mapNotNull { it.awakenings }.takeIf { it.isNotEmpty() }?.sum(),
        )
        put("sessionsWithCount", rows.count { it.awakenings != null })
        put("withRoom", rows.count { (rooms[it.id]?.count ?: 0) > 0 })
        measures.forEach { put(it.name, average(it)) }
    }

fun NightReport.contextData(window: SleepWindow) =
    JSONObject().apply {
        put("from", window.from.toString())
        put("to", window.until.toString())
        put("period", numbers())
        latest?.let { row ->
            rooms[row.id]?.let { addNeighbours(this, similarNights(it, row.date)) }
        }
        val good = rows.filter { it.quality >= 4 }
        val poor = rows.filter { it.quality in 1..2 }
        if (good.size >= 2 && poor.size >= 2) {
            put("good", NightReport(good, rooms, goal).numbers())
            put("poor", NightReport(poor, rooms, goal).numbers())
        }
        latest?.let { put("latest", NightReport(listOf(it), rooms, goal).numbers()) }
    }

suspend fun askReport(
    connection: Connection,
    settings: Settings,
    personalized: Boolean,
    window: SleepWindow,
    report: NightReport,
    morning: Boolean,
): String {
    require(personalized && report.rows.isNotEmpty())
    val context =
        JSONObject()
            .put("source", if (connection.demo) "demo" else "live")
            .put("days", JSONArray())
            .put("analysis", report.contextData(window))
    context.getJSONObject("analysis").put("limits", settings.roomLimits())
    val question =
        if (morning)
            "Viết báo cáo sau khi thức dậy cho phiên latest, so sánh với period và gợi ý cho tối nay."
        else "Nhận xét kỳ đã chọn, so sánh các nhóm khi đủ số liệu và đề xuất cải thiện."
    val body =
        JSONObject()
            .put("cloudConversation", "gemini-v1")
            .put("context", context)
            .put(
                "messages",
                JSONArray()
                    .put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "content",
                                "$question Dùng dữ liệu analysis. Mỗi nhận xét cần số liệu minh chứng, không kết luận nhân quả.",
                            )
                    ),
            )
    return AssistantApi(connection).stream(body) {}.getString("text")
}

private fun Settings.roomLimits() =
    JSONObject()
        .put("temperatureMin", temperatureMin)
        .put("temperatureMax", temperatureMax)
        .put("humidityMin", humidityMin)
        .put("humidityMax", humidityMax)
        .put("lightMax", lightMax)

fun Environment.roomContext(settings: Settings, online: Boolean, simulated: Boolean): JSONObject? {
    val sample = current ?: return null
    val rows =
        samples.filter {
            it.source == sample.source && sample.timestamp - it.timestamp in 0L..7200000L
        }
    return JSONObject().apply {
        put("timestamp", sample.timestamp)
        put(
            "source",
            if (simulated) "demo"
            else sample.source.takeIf { it in listOf("device", "simulator") } ?: "unknown",
        )
        put("online", online && System.currentTimeMillis() - sample.timestamp in 0L..30000L)
        put("temperature", sample.temperature)
        put("humidity", sample.humidity)
        put("light", sample.light)
        put("lightAdc", sample.lightAdc)
        put("lightMillivolts", sample.lightMillivolts)
        put("limits", settings.roomLimits())
        if (rows.size >= 3) {
            val temp = rows.mapNotNull { it.temperature }
            val humid = rows.mapNotNull { it.humidity }
            val lux = rows.mapNotNull { it.light }
            put(
                "recent",
                JSONObject()
                    .put("temperatureCount", temp.size)
                    .put(
                        "temperatureOutside",
                        temp.count { it !in settings.temperatureMin..settings.temperatureMax },
                    )
                    .put("humidityCount", humid.size)
                    .put(
                        "humidityOutside",
                        humid.count { it !in settings.humidityMin..settings.humidityMax },
                    )
                    .put("luxCount", lux.size)
                    .put("luxOutside", lux.count { it > settings.lightMax }),
            )
        }
    }
}

fun NightReport.addNeighbours(analysis: JSONObject, similar: SimilarNights?) {
    if (similar != null) analysis.put("similar", NightReport(similar.rows, rooms, goal).numbers())
}

suspend fun askAboutRoom(
    connection: Connection,
    env: Environment,
    report: NightReport,
    matches: SimilarNights?,
    selected: SleepSession?,
    settings: Settings,
    simulated: Boolean,
): String {
    val context =
        JSONObject().put("source", if (simulated) "demo" else "live").put("days", JSONArray())
    if (report.rows.isNotEmpty()) {
        val range = SleepWindow(report.rows.minOf { it.date }, report.rows.maxOf { it.date })
        val analysis = report.contextData(range)
        analysis.remove("similar")
        analysis.put("reference", if (selected == null) "current" else "selected")
        report.addNeighbours(analysis, matches)
        if (selected != null) {
            analysis.put(
                "selected",
                NightReport(listOf(selected), report.rooms, report.goal).numbers(),
            )
            analysis.put("selectedDate", selected.date.toString())
            analysis.put("limits", settings.roomLimits())
        }
        context.put("analysis", analysis)
    }
    if (selected == null) context.put("environment", env.roomContext(settings, true, simulated))
    val question =
        if (selected == null)
            "So sánh số đo phòng gần đây với ngưỡng đã đặt và nhóm đêm tương tự nếu có. Tôi nên ưu tiên thay đổi gì tối nay?"
        else
            "Đọc đêm selected vào selectedDate. So với những đêm tương tự, phòng có gì đáng chú ý và nên thử thay đổi gì?"
    val body =
        JSONObject()
            .put("cloudConversation", "gemini-v1")
            .put("coachTopic", "ROOM")
            .put("roomReview", true)
            .put("replyStyle", "steps")
            .put("context", context)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", question)),
            )
    return AssistantApi(connection).stream(body) {}.getString("text")
}
