package com.example.sleepmonitor.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
internal fun RoomReplay(session: SleepSession, history: List<SensorSample>) {
    val end = session.end ?: return
    if (end <= session.start) return
    val samples =
        remember(session.start, end, history) {
            history.filter { it.timestamp in session.start..end }.sortedBy { it.timestamp }
        }
    Panel {
        SectionTitle("Phát lại phòng ngủ")
        if (samples.isEmpty()) {
            SmallLabel("Chưa có mẫu môi trường để phát lại trong phiên này.")
        } else {
            var instant by
                rememberSaveable(session.id, session.start, end) {
                    mutableLongStateOf(samples.first().timestamp)
                }
            val pos = samples.binarySearchBy(instant) { it.timestamp }
            val next = if (pos >= 0) pos + 1 else -pos - 1
            val prev = if (pos >= 0) pos - 1 else next - 1
            val nearest =
                if (pos >= 0) samples[pos]
                else
                    listOfNotNull(samples.getOrNull(prev), samples.getOrNull(next)).minByOrNull {
                        abs(it.timestamp - instant)
                    }
            val sample = nearest?.takeIf { abs(it.timestamp - instant) <= 30000 }
            val span = end - session.start
            val fraction = (instant - session.start).toDouble().div(span).toFloat().coerceIn(0f, 1f)
            val grid = Border
            val color = Teal
            val marker = Purple
            SmallLabel("${dateText(instant)} · ${clockText(instant)}")
            // Gioi han chi phi ve khi keo thanh thoi gian qua nhieu mau do.
            val bins =
                remember(samples, span) {
                    samples
                        .map { (((it.timestamp - session.start).toDouble() / span) * 255).toInt() }
                        .distinct()
                }
            Canvas(Modifier.fillMaxWidth().height(32.dp)) {
                drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
                for (bin in bins) {
                    val x = size.width * bin / 255f
                    drawLine(
                        color,
                        Offset(x, size.height * .27f),
                        Offset(x, size.height * .73f),
                        2.dp.toPx(),
                    )
                }
                val x = fraction * size.width
                drawLine(marker, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            }
            Slider(
                fraction,
                { instant = session.start + (it.toDouble() * span).roundToLong() },
                modifier = Modifier.semantics { contentDescription = "Thời điểm phát lại" },
            )
            if (sample == null) SmallLabel("Không có mẫu trong vòng 30 giây quanh thời điểm này.")
            else {
                fun display(value: Double?) =
                    value?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—"
                Text(
                    "${display(sample.temperature)} °C   ·   ${display(sample.humidity)} %   ·   ${display(sample.lightReading)} ${sample.lightUnit}"
                )
                val source =
                    when (sample.source) {
                        "device" -> "Thiết bị"
                        "simulator",
                        "demo" -> "Dữ liệu ví dụ"
                        else -> "Lịch sử phòng"
                    }
                SmallLabel(
                    "$source · Mẫu lúc ${java.time.Instant.ofEpochMilli(sample.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))}"
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { instant = samples[prev].timestamp }, enabled = prev >= 0) {
                    Text("‹ Mẫu trước")
                }
                TextButton(
                    onClick = { instant = samples[next].timestamp },
                    enabled = next < samples.size,
                ) {
                    Text("Mẫu sau ›")
                }
            }
        }
    }
}
