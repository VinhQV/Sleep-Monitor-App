package com.example.sleepmonitor.domain

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

data class RoomAdvice(
    val title: String,
    val evidence: String,
    val action: String,
    val priority: Boolean = false,
)

data class SimilarNights(val rows: List<SleepSession>) {
    val rating = rows.map { it.quality }.average()
    val minutes = rows.map { it.durationMinutes }.average().roundToLong()
    val wakes = rows.mapNotNull { it.awakenings?.toDouble() }.meanOrNull()

    fun description(): String {
        val count = rows.mapNotNull { it.awakenings }.size
        val wakeInfo =
            when {
                wakes == null -> ""
                count != rows.size ->
                    " Trong $count đêm có ghi số lần thức giấc, trung bình là " +
                        wakes.display() +
                        " lần."
                wakes == 0.0 -> " Cả $count đêm đều ghi nhận 0 lần thức giấc."
                else -> " Trung bình mỗi đêm thức giấc " + wakes.display() + " lần."
            }
        return "Ở " +
            rows.size +
            " đêm có nhiệt độ và độ ẩm tương tự, thời lượng ngủ trung bình là " +
            durationText(minutes) +
            ", điểm cảm nhận " +
            rating.display() +
            "/5." +
            wakeInfo
    }
}

private fun NightReport.mainNights(excludeDate: LocalDate? = null): List<SleepSession> =
    rows
        .filter {
            !it.deleted && it.end != null && it.date != excludeDate && it.durationMinutes >= 180
        }
        .groupBy { it.date }
        .values
        .map { day -> day.maxBy { it.durationMinutes } }
        .filter { it.quality in 1..5 && (rooms[it.id]?.count ?: 0) >= 3 }

data class RoomBaseline(val nights: Int, val temperature: Double, val humidity: Double)

fun NightReport.roomBaseline(excludeDate: LocalDate? = null): RoomBaseline? {
    val good =
        mainNights(excludeDate)
            .filter { it.quality >= 4 }
            .mapNotNull { rooms[it.id] }
            .filter { it.temperature != null && it.humidity != null }
    if (good.size < 5) return null

    // Moi dem co trong so nhu nhau de han che anh huong cua gia tri ngoai le.
    fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
    }
    return RoomBaseline(
        good.size,
        median(good.map { it.temperature!! }),
        median(good.map { it.humidity!! }),
    )
}

// Chi chon nhung dem co nhiet do va do am trong khoang gan voi mau tham chieu.
fun NightReport.similarNights(target: NightRoom, excludeDate: LocalDate? = null): SimilarNights? {
    val t = target.temperature ?: return null
    val h = target.humidity ?: return null
    val eligible = mainNights(excludeDate)
    val neighbours =
        eligible
            .mapNotNull { row ->
                val night = rooms[row.id] ?: return@mapNotNull null
                val dt = (night.temperature ?: return@mapNotNull null) - t
                val dh = ((night.humidity ?: return@mapNotNull null) - h) / 5.0
                val distance = dt * dt + dh * dh
                if (distance > 6.25) return@mapNotNull null
                row to distance
            }
            .sortedWith(
                compareBy<Pair<SleepSession, Double>> { it.second }
                    .thenByDescending { it.first.end }
            )
            .take(5)
            .map { it.first }
    return if (neighbours.size >= 3) SimilarNights(neighbours) else null
}

private data class Signal(
    val name: String,
    val unit: String,
    val min: Double?,
    val max: Double,
    val scale: Double,
    val low: String,
    val high: String,
    val read: (SensorSample) -> Double?,
)

fun roomAdvice(
    room: NightRoom,
    samples: List<SensorSample>,
    settings: Settings,
    night: Boolean,
): RoomAdvice {
    val signals =
        listOf(
            Signal(
                "Nhiệt độ",
                "°C",
                settings.temperatureMin,
                settings.temperatureMax,
                1.0,
                "Giảm mức làm lạnh hoặc tránh luồng gió thổi thẳng vào giường.",
                "Làm mát phòng trước khi ngủ, rồi kiểm tra lại sau 15 phút.",
                SensorSample::temperature,
            ),
            Signal(
                "Độ ẩm",
                "%",
                settings.humidityMin,
                settings.humidityMax,
                5.0,
                "Nếu đang bật chế độ hút ẩm, hãy giảm mức hút và đo lại.",
                "Kiểm tra nguồn ẩm và thử chế độ hút ẩm nếu có.",
                SensorSample::humidity,
            ),
            Signal(
                "Ánh sáng",
                "lux",
                null,
                settings.lightMax,
                50.0,
                "",
                "Hạ đèn đầu giường hoặc kéo rèm, rồi xem lại số lux.",
                SensorSample::light,
            ),
        )
    val means = listOf(room.temperature, room.humidity, room.lux)
    val issues =
        signals.mapIndexedNotNull { index, signal ->
            val measurements = samples.mapNotNull(signal.read)
            val value = means[index] ?: return@mapIndexedNotNull null
            val lowCount = signal.min?.let { min -> measurements.count { it < min } } ?: 0
            val highCount = measurements.count { it > signal.max }
            val low =
                signal.min != null &&
                    (value < signal.min || value <= signal.max && lowCount > highCount)
            val limit = if (low) requireNotNull(signal.min) else signal.max
            val delta = if (low) limit - value else value - limit
            val outside = if (low) lowCount else highCount
            val share = outside.toDouble() / measurements.size.coerceAtLeast(1)
            if (delta <= 0 && !(night && outside >= 3 && share >= .2)) return@mapIndexedNotNull null
            val bound = if (low) "dưới" else "trên"
            val position = if (low) "thấp" else "cao"
            val subject = if (night) signal.name + " trung bình" else signal.name + " hiện tại"
            fun format(number: Double) =
                number.display().removeSuffix(".0") +
                    if (signal.unit == "%") "%" else " " + signal.unit
            val limitText = format(limit)
            val counts =
                if (measurements.size >= 3)
                    "$outside/" + measurements.size + " mẫu $bound $limitText"
                else "ngưỡng đã đặt là $limitText"
            val title =
                if (delta > 0) signal.name + " " + position + " hơn ngưỡng"
                else signal.name + " có lúc vượt ngưỡng"
            val advice =
                RoomAdvice(
                    title,
                    subject + " " + format(value) + ", " + counts + ".",
                    if (low) signal.low else signal.high,
                    true,
                )
            advice to delta.coerceAtLeast(0.0) / signal.scale + share
        }
    val ranked = issues.sortedByDescending { it.second }.map { it.first }
    if (ranked.size == 1) return ranked.first()
    if (ranked.size > 1) {
        val first = ranked.first()
        val second = ranked[1]
        return first.copy(
            evidence = first.evidence + " " + second.evidence,
            action = first.action + " " + second.action,
        )
    }
    if (room.temperature == null || room.humidity == null || room.adc == null && room.lux == null) {
        return RoomAdvice(
            "Thiếu số đo",
            "Chưa có đủ nhiệt độ, độ ẩm và ánh sáng.",
            "Kiểm tra cảm biến và chờ thêm mẫu trước khi điều chỉnh phòng.",
        )
    }
    val label = if (room.lux == null) "Nhiệt độ và độ ẩm" else "Nhiệt độ, độ ẩm và ánh sáng"
    val note =
        if (room.adc != null) " Ánh sáng là tín hiệu ADC thô, cần hiệu chuẩn để so với lux." else ""
    return RoomAdvice(
        "Phòng trong khoảng đã đặt",
        "$label đều trong ngưỡng.$note",
        "Giữ thiết lập này và ghi cảm nhận khi thức dậy để so sánh các đêm.",
    )
}

fun NightReport.roomPattern(): String? {
    val primary = mainNights()
    val good = primary.filter { it.quality >= 4 }
    val poor = primary.filter { it.quality in 1..2 }
    return listOf(Measure.TEMP to 1.0, Measure.HUMID to 5.0, Measure.LUX to 50.0)
        .mapNotNull { (metric, scale) ->
            val a = good.mapNotNull { value(it, metric) }
            val b = poor.mapNotNull { value(it, metric) }
            if (a.size < 3 || b.size < 3) return@mapNotNull null
            val gap = abs(a.average() - b.average()) / scale
            if (gap < .5) return@mapNotNull null
            val text =
                metric.title +
                    " trung bình ở " +
                    a.size +
                    " đêm được 4–5 sao là " +
                    a.average().display() +
                    " " +
                    metric.unit +
                    ", so với " +
                    b.average().display() +
                    " " +
                    metric.unit +
                    " ở " +
                    b.size +
                    " đêm được 1–2 sao."
            text to gap
        }
        .maxByOrNull { it.second }
        ?.first
}
