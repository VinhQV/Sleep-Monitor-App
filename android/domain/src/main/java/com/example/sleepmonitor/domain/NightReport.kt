package com.example.sleepmonitor.domain

import java.time.*
import java.util.Locale

// SleepWindow chon khoang ngay. NightReport gom cac phien theo ngay thuc day.
data class NightRoom(
    val count: Int,
    val temperature: Double?,
    val humidity: Double?,
    val adc: Double?,
    val millivolts: Double?,
    val lux: Double?,
)

enum class Measure(val title: String, val unit: String, val read: (NightRoom) -> Double?) {
    TEMP("Nhiệt độ", "°C", NightRoom::temperature),
    HUMID("Độ ẩm", "%", NightRoom::humidity),
    ADC("Ánh sáng", "ADC", NightRoom::adc),
    MV("Điện áp", "mV", NightRoom::millivolts),
    LUX("Ánh sáng", "lux", NightRoom::lux),
}

fun List<Double>.meanOrNull() = if (isEmpty()) null else average()

fun Double.display() = String.format(Locale.US, "%.1f", this)

fun SleepSession.wakeCountText() =
    awakenings?.let { "Thức giấc $it lần" }
        ?: if (interrupted) "Có thức giấc · chưa rõ số lần" else "Chưa ghi số lần thức giấc"

data class SleepWindow(val from: LocalDate, val until: LocalDate) {
    fun filter(rows: List<SleepSession>) =
        completed(rows).filter { it.date in from..until && it.end!! > it.start }

    fun previous(mode: Int): SleepWindow {
        val before = from.minusDays(1)
        val prior =
            when (mode) {
                2 -> from.minusMonths(1)
                3 -> from.minusYears(1)
                else -> before.minusDays(until.toEpochDay() - from.toEpochDay())
            }
        return SleepWindow(prior, before)
    }
}

fun reportPeriod(mode: Int, anchor: LocalDate, today: LocalDate, custom: SleepWindow): SleepWindow {
    return when (mode) {
        1,
        2 -> SleepWindow(periodStart(mode == 2, anchor), minOf(today, periodEnd(mode == 2, anchor)))
        3 ->
            SleepWindow(
                anchor.withDayOfYear(1),
                minOf(today, anchor.withDayOfYear(anchor.lengthOfYear())),
            )
        4 -> custom
        else -> SleepWindow(today, today)
    }
}

fun meanClock(times: List<Long>): Int? {
    val minutes =
        times.map {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime().toSecondOfDay() /
                60
        }
    return minutes.singleOrNull() ?: typicalMidpoint(minutes)
}

class NightReport(val rows: List<SleepSession>, val rooms: Map<String, NightRoom>, val goal: Int) {
    val totals = dailyMinutes(rows).toSortedMap()
    val mean = dailyAverage(rows)
    val ratings = rows.map { it.quality }.filter { it in 1..5 }
    val score = ratings.map(Int::toDouble).meanOrNull()
    val goalDays = totals.values.count { it >= goal }
    val bed = meanClock(rows.map { it.start })
    val wake = meanClock(rows.mapNotNull { it.end })
    val latest = rows.maxByOrNull { it.end!! }
    val measures = Measure.entries.filter { metric -> rows.any { value(it, metric) != null } }

    fun value(row: SleepSession, metric: Measure) = rooms[row.id]?.let(metric.read)

    fun average(metric: Measure) = rows.mapNotNull { value(it, metric) }.meanOrNull()

    fun comparisons(): List<String> =
        measures.mapNotNull { metric ->
            val good = rows.filter { it.quality >= 4 }.mapNotNull { value(it, metric) }
            val poor = rows.filter { it.quality in 1..2 }.mapNotNull { value(it, metric) }
            if (good.size < 2 || poor.size < 2) return@mapNotNull null
            "${metric.title} · ${good.size} phiên tốt ${good.average().display()} ${metric.unit}, " +
                "${poor.size} phiên kém ${poor.average().display()} ${metric.unit}."
        }

    fun advice(settings: Settings): List<String> {
        if (totals.isEmpty()) return listOf("Ghi giờ ngủ và giờ thức dậy để xem gợi ý cho kỳ này.")
        val tips = mutableListOf<String>()
        val gap = goal - mean
        tips +=
            if (gap > 0)
                "Trung bình ${durationText(mean)} còn thiếu $gap phút so với mục tiêu. Thử dành thêm ${minOf(gap, 20)} phút nghỉ tối nay."
            else
                "Bạn đạt mục tiêu $goalDays/${totals.size} ngày. Hãy giữ khung giờ nghỉ thuận tiện nhất."
        val t = average(Measure.TEMP)
        val h = average(Measure.HUMID)
        if (t != null && t !in settings.temperatureMin..settings.temperatureMax) {
            val action = if (t > settings.temperatureMax) "làm mát" else "giữ ấm"
            tips +=
                "Phòng trung bình ${t.display()} °C, ngoài khoảng ${settings.temperatureMin}–${settings.temperatureMax} °C bạn đặt. Thử $action phòng trước khi ngủ."
        }
        if (h != null && h !in settings.humidityMin..settings.humidityMax)
            tips +=
                "Độ ẩm ${h.display()}% nằm ngoài khoảng ${settings.humidityMin}–${settings.humidityMax}%. Kiểm tra thông gió và đo lại trước khi nghỉ."
        if (totals.size >= 2) {
            val spread = totals.values.max() - totals.values.min()
            tips +=
                "Ngày dài và ngắn nhất lệch $spread phút. " +
                    (bed?.let {
                        "Thử bắt đầu nghỉ quanh ${atlasClock(it)}, giờ đi ngủ trung bình của bạn."
                    } ?: "Chọn một giờ ngủ thuận tiện để theo dõi trong tuần tới.")
        }
        val counts = rows.mapNotNull { it.awakenings }
        if (counts.isNotEmpty() && counts.sum() > 0)
            tips +=
                "Bạn ghi ${counts.sum()} lần thức giấc trong ${counts.size} phiên. Xem lại diễn biến phòng của các phiên này."
        tips +=
            if (ratings.isEmpty())
                "Chưa có đánh giá trong ${rows.size} phiên. Hãy chấm điểm ngay khi thức dậy."
            else
                "Điểm trung bình ${score?.display()}/5 từ ${ratings.size} phiên. Thử thay đổi một thói quen rồi so sánh điểm tuần tới."
        return tips.take(3)
    }
}
