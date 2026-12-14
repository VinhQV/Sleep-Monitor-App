package com.example.sleepmonitor.ui.stats

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

// Moi o la mot ngay trong khoang da chon. Mau sac bieu dien tong thoi luong ngu.
@Composable
internal fun HeatCalendar(window: SleepWindow, report: NightReport) {
    var offset by remember { mutableLongStateOf(0) }
    val month = YearMonth.from(window.until).plusMonths(offset)
    var selected by remember(month) { mutableStateOf<LocalDate?>(null) }
    Panel {
        SectionTitle("Lịch thời lượng ngủ")
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidIconButton(
                Icons.Outlined.ChevronLeft,
                "Tháng trước",
                { offset-- },
                enabled = month > YearMonth.from(window.from),
            )
            Text("Tháng ${month.monthValue} / ${month.year}")
            LiquidIconButton(
                Icons.Outlined.ChevronRight,
                "Tháng sau",
                { offset++ },
                enabled = offset < 0,
            )
        }
        Row {
            listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SmallLabel(it) }
            }
        }
        val pad = month.atDay(1).dayOfWeek.value - 1
        repeat((pad + month.lengthOfMonth() + 6) / 7) { week ->
            Row {
                repeat(7) { i ->
                    val number = week * 7 + i - pad + 1
                    val day = if (number in 1..month.lengthOfMonth()) month.atDay(number) else null
                    val valid = day != null && day in window.from..window.until
                    val amount = day?.let { report.totals[it] }
                    val tint =
                        when {
                            !valid -> Color.Transparent
                            amount == null -> Border.copy(alpha = .36f)
                            else ->
                                Teal.copy(
                                    alpha = (amount.toFloat() / report.goal).coerceIn(.15f, 1f)
                                )
                        }
                    Box(
                        Modifier.weight(1f)
                            .aspectRatio(1f)
                            .padding(2.dp)
                            .background(tint, RoundedCornerShape(8.dp))
                            .clickable(enabled = valid) { selected = day },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (valid)
                            Text(
                                number.toString(),
                                fontSize = 12.sp,
                                color = if (day == selected) Purple else Ink,
                            )
                    }
                }
            }
        }
        SmallLabel(
            selected?.let {
                "${shortDate.format(it)} · ${report.totals[it]?.let(::durationText) ?: "Chưa ghi nhận"}"
            } ?: "Xanh đậm khi đạt mục tiêu · xám khi thiếu dữ liệu"
        )
    }
}
