package com.example.sleepmonitor.ui.stats

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.time.*
import kotlin.math.*

// Dung diem danh gia de ve ty le va so sanh voi tung chi so moi truong.
@Composable
internal fun MeasurePicker(measures: List<Measure>, selected: Measure, choose: (Measure) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        measures.forEach { m ->
            FilterChip(m == selected, { choose(m) }, { Text("${m.title} (${m.unit})") })
        }
    }
}

@Composable
internal fun RatingDonut(scores: List<Int>, progress: Animatable<Float, AnimationVector1D>) {
    Panel {
        SectionTitle("Cảm nhận khi thức dậy")
        if (scores.isEmpty()) {
            SmallLabel("Chưa đánh giá phiên nào.")
            return@Panel
        }
        val colors = listOf(Rose, Amber, Muted, Purple, Teal)
        val counts = (1..5).map { score -> scores.count { it == score } }
        var selected by remember(scores) { mutableIntStateOf(counts.indexOf(counts.max())) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier.size(94.dp).pointerInput(counts) {
                        detectTapGestures { point ->
                            val angle =
                                (atan2(point.y - size.height / 2f, point.x - size.width / 2f) *
                                    180 / PI + 450) % 360
                            val target = angle / 360 * scores.size
                            selected =
                                counts.indices.firstOrNull { counts.take(it + 1).sum() > target }
                                    ?: selected
                        }
                    }
                ) {
                    var start = -90f
                    counts.forEachIndexed { i, n ->
                        val sweep = 360f * n / scores.size * progress.value
                        drawArc(
                            colors[i],
                            start,
                            sweep,
                            false,
                            style = Stroke(if (i == selected) 15.dp.toPx() else 10.dp.toPx()),
                        )
                        start += sweep
                    }
                }
                Text(
                    "${(100f*counts[selected]/scores.size).roundToInt()}%",
                    color = colors[selected],
                )
            }
            Column(Modifier.weight(1f)) {
                counts.forEachIndexed { i, n ->
                    Text(
                        "${qualities[i+1]} · $n",
                        Modifier.fillMaxWidth().clickable { selected = i }.padding(7.dp),
                        color = colors[i],
                        fontSize = 13.sp,
                    )
                }
            }
        }
        SmallLabel("${selected+1} sao · ${counts[selected]}/${scores.size} phiên đã đánh giá")
    }
}

@Composable
internal fun Scatter(report: NightReport, progress: Animatable<Float, AnimationVector1D>) {
    Panel {
        SectionTitle("Môi trường và điểm giấc ngủ")
        val measures =
            report.measures.filter { m ->
                report.rows.count { it.quality > 0 && report.value(it, m) != null } >= 3
            }
        if (measures.isEmpty()) {
            SmallLabel("Cần 3 phiên có cả số đo và đánh giá.")
            return@Panel
        }
        var measure by remember { mutableStateOf(measures.first()) }
        MeasurePicker(measures, measure) { measure = it }
        val pairs =
            report.rows
                .filter { it.quality > 0 }
                .mapNotNull { row -> report.value(row, measure)?.let { it to row } }
        val min = floor(pairs.minOf { it.first } - .1)
        val max = ceil(pairs.maxOf { it.first } + .1)
        var selected by remember(measure) { mutableIntStateOf(0) }
        val grid = Border
        val color = Purple
        val focus = Teal
        fun point(i: Int, w: Float, h: Float) =
            Offset(
                ((pairs[i].first - min) / (max - min)).toFloat() * w,
                h * (5 - pairs[i].second.quality) / 4,
            )
        Row {
            Column(Modifier.height(148.dp), verticalArrangement = Arrangement.SpaceBetween) {
                for (star in 5 downTo 1) Text("$star ★", fontSize = 10.sp, color = Muted)
            }
            Canvas(
                Modifier.weight(1f).padding(10.dp).height(128.dp).pointerInput(pairs) {
                    detectTapGestures { tap ->
                        selected =
                            pairs.indices.minBy {
                                (point(it, size.width.toFloat(), size.height.toFloat()) - tap)
                                    .getDistanceSquared()
                            }
                    }
                }
            ) {
                repeat(5) {
                    val y = size.height * it / 4
                    drawLine(grid, Offset(0f, y), Offset(size.width, y))
                }
                pairs.indices.forEach {
                    drawCircle(
                        color.copy(alpha = .58f),
                        4.dp.toPx() * progress.value,
                        point(it, size.width, size.height),
                    )
                }
                drawCircle(
                    focus,
                    7.dp.toPx(),
                    point(selected, size.width, size.height),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SmallLabel("${min.toInt()} ${measure.unit}")
            SmallLabel("${max.toInt()} ${measure.unit}")
        }
        val (value, row) = pairs[selected]
        SmallLabel("${dateText(row.end!!)} · ${value.display()} ${measure.unit} · ${row.quality}/5")
    }
}
