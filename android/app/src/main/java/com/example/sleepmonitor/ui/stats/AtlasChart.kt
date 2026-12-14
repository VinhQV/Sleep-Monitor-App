package com.example.sleepmonitor.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.theme.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Truc gio tu trua den trua hom sau giup ve lien mach giac ngu qua nua dem.
internal val atlasDate: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")

@Composable
internal fun AtlasChart(
    first: LocalDate,
    nights: List<AtlasNight>,
    selected: LocalDate,
    pick: (LocalDate) -> Unit,
) {
    val grid = Border
    val accent = Purple
    val point = Teal
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Spacer(Modifier.width(49.dp))
        BoxWithConstraints(Modifier.weight(1f).padding(horizontal = 4.dp).height(22.dp)) {
            val axisWidth = maxWidth
            listOf("12h", "18h", "0h", "6h", "12h").forEachIndexed { index, label ->
                val left =
                    (axisWidth * (index / 4f) - 12.dp).coerceIn(
                        0.dp,
                        (axisWidth - 24.dp).coerceAtLeast(0.dp),
                    )
                Text(
                    label,
                    Modifier.offset(x = left).width(24.dp),
                    fontSize = 11.sp,
                    color = Muted,
                    textAlign =
                        when (index) {
                            0 -> androidx.compose.ui.text.style.TextAlign.Start
                            4 -> androidx.compose.ui.text.style.TextAlign.End
                            else -> androidx.compose.ui.text.style.TextAlign.Center
                        },
                )
            }
        }
    }
    Column {
        repeat(7) { index ->
            val day = first.plusDays(index.toLong())
            val night = nights.find { it.date == day }
            val active = day == selected
            val description =
                if (night == null) "Chưa ghi"
                else
                    "Ngủ ${atlasClock(night.startMinute)}, dậy ${atlasClock(night.endMinute)}, điểm giữa ${atlasClock(night.midpoint)}"
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(
                        if (active) accent.copy(alpha = .10f)
                        else androidx.compose.ui.graphics.Color.Transparent
                    )
                    .clickable { pick(day) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${day.format(atlasDate)}. $description"
                        this.selected = active
                    }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    day.format(atlasDate),
                    Modifier.width(49.dp),
                    color = if (active) Ink else Muted,
                    fontSize = 12.sp,
                )
                Canvas(Modifier.weight(1f).height(36.dp).padding(horizontal = 4.dp)) {
                    val y = size.height / 2
                    for (tick in 0..4) {
                        val x = size.width * tick / 4
                        drawLine(
                            grid,
                            Offset(x, 0f),
                            Offset(x, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    if (night != null) {
                        fun position(minute: Int) =
                            size.width * Math.floorMod(minute - 720, 1440) / 1440f
                        val start = position(night.startMinute)
                        val end = position(night.endMinute)
                        fun band(left: Float, right: Float) {
                            drawLine(
                                accent.copy(alpha = if (active) .95f else .58f),
                                Offset(left, y),
                                Offset(right, y),
                                strokeWidth = 7.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        if (end >= start) band(start, end)
                        else {
                            band(start, size.width)
                            band(0f, end)
                        }
                        drawCircle(point, 4.5.dp.toPx(), Offset(position(night.midpoint), y))
                    }
                }
            }
        }
    }
}
