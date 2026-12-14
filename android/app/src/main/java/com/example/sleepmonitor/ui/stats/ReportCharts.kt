package com.example.sleepmonitor.ui.stats

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.time.*
import kotlin.math.*

// Ve phien va tong thoi luong theo ngay. Mot ngay thieu du lieu khac mot ngay co gia tri 0.
@Composable
internal fun ReportCharts(report: NightReport, window: SleepWindow) {
    val progress = remember { Animatable(0f) }
    val motion = LocalMotionEnabled.current
    LaunchedEffect(motion) { progress.animateTo(1f, tween(if (motion) 550 else 0)) }
    val byDay = remember(report) { report.rows.groupBy { it.date } }
    val count = (window.until.toEpochDay() - window.from.toEpochDay()).toInt() + 1
    Panel {
        SectionTitle("Thời lượng ngủ")
        val ceiling = maxOf(60L, report.totals.values.max())
        DailyPlot(
            count,
            window.from,
            "0 – ${durationText(ceiling)}",
            progress,
            Purple,
            { d -> report.totals[d]?.let { Slot(it.toFloat() / ceiling, durationText(it)) } },
        )
    }
    Panel {
        SectionTitle("Môi trường trong lúc ngủ")
        if (report.measures.isEmpty()) SmallLabel("Chưa có mẫu môi trường trong các phiên đã chọn.")
        else {
            var measure by remember(report.measures) { mutableStateOf(report.measures.first()) }
            MeasurePicker(report.measures, measure) { measure = it }
            val daily =
                remember(report, measure) {
                    byDay.mapValues { (_, rows) ->
                        rows.mapNotNull { report.value(it, measure) }.meanOrNull()
                    }
                }
            val values = daily.values.filterNotNull()
            val low = floor(values.min() - .1)
            val high = ceil(values.max() + .1)
            key(measure) {
                DailyPlot(
                    count,
                    window.from,
                    "${low.toInt()} – ${high.toInt()} ${measure.unit}",
                    progress,
                    Teal,
                    { day ->
                        daily[day]?.let {
                            Slot(
                                ((it - low) / (high - low)).toFloat(),
                                "${it.display()} ${measure.unit}",
                            )
                        }
                    },
                    line = true,
                )
            }
            report.measures.forEach { metric ->
                SmallLabel(
                    "${metric.title} trung bình · ${report.average(metric)?.display()} ${metric.unit}"
                )
            }
        }
    }
    Panel {
        SectionTitle("Khoảng ngủ theo phiên")
        SmallLabel("Giờ địa phương · mốc 0h là đầu ngày thức dậy")
        val intervals =
            remember(report.rows) {
                report.rows.map { row ->
                    fun relative(t: Long): Float {
                        val time = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
                        return (time.toLocalDate().toEpochDay() - row.date.toEpochDay()) * 24f +
                            time.toLocalTime().toSecondOfDay() / 3600f
                    }
                    relative(row.start) to relative(row.end!!)
                }
            }
        val low = floor(intervals.minOf { it.first } / 6) * 6
        val high = maxOf(low + 6, ceil(intervals.maxOf { it.second } / 6) * 6)
        var selected by remember { mutableIntStateOf(report.rows.lastIndex) }
        SmallLabel(
            "Dưới ${atlasClock((low*60).toInt())} · trên ${atlasClock((high*60).toInt())} · khung ${(high-low).toInt()} giờ"
        )
        val accent = Teal
        val grid = Border
        LazyRow(state = rememberLazyListState(maxOf(0, report.rows.size - 6))) {
            itemsIndexed(report.rows) { index, row ->
                Column(
                    Modifier.width(47.dp).clickable { selected = index },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.height(145.dp).fillMaxWidth()) {
                        fun y(v: Float) = size.height * (high - v) / (high - low)
                        if (low < 0 && high > 0)
                            drawLine(grid, Offset(0f, y(0f)), Offset(size.width, y(0f)), 2f)
                        val (start, end) = intervals[index]
                        val height = maxOf(3f, (y(start) - y(end)) * progress.value)
                        drawRoundRect(
                            accent.copy(alpha = if (selected == index) 1f else .57f),
                            Offset(size.width * .27f, y(start) - height),
                            Size(size.width * .46f, height),
                            CornerRadius(9f),
                        )
                    }
                    Text(shortDate.format(row.date), fontSize = 10.sp)
                }
            }
        }
        val row = report.rows[selected]
        Text(
            "${dateText(row.start)} ${clockText(row.start)} → ${clockText(row.end!!)} · ${elapsedText(row.durationMillis)}",
            fontSize = 13.sp,
        )
    }
    RatingDonut(report.ratings, progress)
    Scatter(report, progress)
    HeatCalendar(window, report)
}

private data class Slot(val top: Float, val label: String)

@Composable
private fun DailyPlot(
    count: Int,
    first: LocalDate,
    scale: String,
    progress: Animatable<Float, AnimationVector1D>,
    color: Color,
    item: (LocalDate) -> Slot?,
    line: Boolean = false,
) {
    var selection by remember { mutableIntStateOf(count - 1) }
    val grid = Border
    SmallLabel("$scale · chạm một ngày để xem")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = maxOf(43.dp, maxWidth / minOf(count, 7))
        val visible = (maxWidth / cell).toInt().coerceAtLeast(1)
        LazyRow(state = rememberLazyListState(maxOf(0, count - visible))) {
            items(count) { i ->
                val day = first.plusDays(i.toLong())
                val slot = item(day)
                val next = if (i + 1 < count) item(day.plusDays(1)) else null
                val previous = if (i > 0) item(day.minusDays(1)) else null
                Column(
                    Modifier.width(cell)
                        .clickable { selection = i }
                        .semantics { contentDescription = slot?.label ?: "Thiếu dữ liệu" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                        val h = size.height - 16.dp.toPx()
                        val w = size.width
                        fun y(value: Float) = h * (1 - value * progress.value) + 8.dp.toPx()
                        for (j in 0..2) {
                            val yy = 8.dp.toPx() + h * j / 2
                            drawLine(grid, Offset(0f, yy), Offset(w, yy), 1.dp.toPx())
                        }
                        if (slot != null) {
                            val top = y(slot.top)
                            if (line) {
                                previous?.let {
                                    drawLine(
                                        color,
                                        Offset(0f, (y(it.top) + top) / 2),
                                        Offset(w / 2, top),
                                        2.dp.toPx(),
                                    )
                                }
                                next?.let {
                                    drawLine(
                                        color,
                                        Offset(w / 2, top),
                                        Offset(w, (y(it.top) + top) / 2),
                                        2.dp.toPx(),
                                    )
                                }
                                drawCircle(
                                    color,
                                    if (i == selection) 6.dp.toPx() else 4.dp.toPx(),
                                    Offset(w / 2, top),
                                )
                            } else {
                                val width = minOf(32.dp.toPx(), w * .6f)
                                drawRoundRect(
                                    color.copy(alpha = if (i == selection) 1f else .6f),
                                    Offset((w - width) / 2, top),
                                    Size(width, maxOf(y(0f) - top, 2f)),
                                    CornerRadius(6.dp.toPx()),
                                )
                            }
                        }
                    }
                    Text(
                        shortDate.format(day),
                        color = if (selection == i) color else Muted,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
    val day = first.plusDays(selection.toLong())
    Text("${shortDate.format(day)} · ${item(day)?.label ?: "Chưa có dữ liệu"}", color = color)
}
