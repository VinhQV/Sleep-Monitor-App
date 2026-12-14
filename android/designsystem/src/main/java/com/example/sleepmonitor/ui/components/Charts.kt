package com.example.sleepmonitor.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.theme.*
import java.util.Locale

// Ve chuoi so do va thoi luong ngu bang toa do tu kich thuoc Canvas.
@Composable
fun LineChart(samples: List<SensorSample>, value: (SensorSample) -> Double?, label: String) {
    val Border = Border
    val Purple = Purple
    val Teal = Teal
    val vals = samples.map(value)
    val gapLimit =
        ((samples.zipWithNext { a, b -> b.timestamp - a.timestamp }.filter { it > 0 }.minOrNull()
                ?: 60000) * 3)
            .coerceAtLeast(120000)
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val reveal by
        animateFloatAsState(
            if (entered) 1f else 0f,
            tween(if (LocalMotionEnabled.current) 700 else 0),
            label = "line-reveal",
        )
    Panel {
        SectionTitle(label)
        if (vals.count { it != null } < 2) SmallLabel("Chưa đủ dữ liệu để vẽ biểu đồ")
        else {
            val valid = vals.filterNotNull()
            SmallLabel(
                "${String.format(Locale.US, "%.1f", valid.min())} — ${String.format(Locale.US, "%.1f", valid.max())}"
            )
            Canvas(
                Modifier.fillMaxWidth().height(120.dp).semantics {
                    contentDescription = "$label, ${valid.size} bản ghi"
                }
            ) {
                repeat(3) { i ->
                    val y = size.height * i / 2
                    drawLine(Border.copy(alpha = .6f), Offset(0f, y), Offset(size.width, y), 1f)
                }
                val min = valid.min()
                val span = (valid.max() - min).coerceAtLeast(1.0)
                val path = Path()
                var pen = false
                vals.forEachIndexed { i, v ->
                    if (v == null) pen = false
                    else {
                        val x =
                            (samples[i].timestamp - samples.first().timestamp).toFloat() /
                                (samples.last().timestamp - samples.first().timestamp)
                                    .coerceAtLeast(1) * size.width
                        val y = size.height - ((v - min) / span).toFloat() * (size.height - 20) - 10
                        if (x <= size.width * reveal) {
                            if (
                                pen &&
                                    (i == 0 ||
                                        samples[i].timestamp - samples[i - 1].timestamp <= gapLimit)
                            )
                                path.lineTo(x, y)
                            else path.moveTo(x, y)
                        }
                        pen = true
                    }
                }
                drawPath(
                    path,
                    Purple.copy(alpha = .1f),
                    style = Stroke(10.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path,
                    Brush.horizontalGradient(listOf(Purple, Teal)),
                    style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SmallLabel(clockText(samples.first().timestamp))
                SmallLabel(clockText(samples.last().timestamp))
            }
        }
    }
}

@Composable
fun BarChart(values: List<Pair<String, Long?>>) {
    val Border = Border
    val Purple = Purple
    val Teal = Teal
    var selected by remember(values) { mutableIntStateOf((values.size - 1).coerceAtLeast(0)) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val rise by
        animateFloatAsState(
            if (entered) 1f else 0f,
            tween(if (LocalMotionEnabled.current) 800 else 0, easing = FastOutSlowInEasing),
            label = "bar-rise",
        )
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionTitle("Nhịp ngủ của bạn")
            Text("Giờ ngủ / ngày", color = Muted, fontSize = 11.sp)
        }
        if (values.isEmpty()) SmallLabel("Chưa có phiên ngủ trong kỳ này")
        else {
            SmallLabel(
                "${values[selected].first} · ${values[selected].second?.let{durationText(it)} ?: "Chưa ghi nhận"}"
            )
            Canvas(
                Modifier.fillMaxWidth()
                    .height(150.dp)
                    .pointerInput(values) {
                        detectTapGestures {
                            selected =
                                (it.x / size.width * values.size).toInt().coerceIn(values.indices)
                        }
                    }
                    .semantics {
                        contentDescription =
                            values.joinToString {
                                "${it.first}: ${it.second?.let{m->durationText(m)} ?: "Chưa ghi nhận"}"
                            }
                        customActions =
                            values.mapIndexed { index, v ->
                                CustomAccessibilityAction("Xem ngày ${v.first}") {
                                    selected = index
                                    true
                                }
                            }
                    }
            ) {
                val max = values.maxOf { it.second ?: 0L }.coerceAtLeast(600).toFloat()
                val w = size.width / values.size
                repeat(4) { i ->
                    val y = size.height * i / 3
                    drawLine(Border.copy(alpha = .6f), Offset(0f, y), Offset(size.width, y), 1f)
                }
                values.forEachIndexed { i, v ->
                    val h = ((v.second ?: 0L) / max * size.height * rise).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        Brush.verticalGradient(
                            if (v.second == null) listOf(Border, Border)
                            else if (i == selected) listOf(Teal, Teal.copy(alpha = .45f))
                            else listOf(Purple, Purple.copy(alpha = .35f))
                        ),
                        Offset(i * w + w * .22f, size.height - h),
                        Size(w * .56f, h),
                        CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SmallLabel(values.first().first)
                SmallLabel(values.last().first)
            }
        }
    }
}
