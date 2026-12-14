package com.example.sleepmonitor.ui.stats

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import com.example.sleepmonitor.viewmodel.*
import java.time.*
import java.time.format.DateTimeFormatter

// Nguoi dung chon ky. SleepWindow loc phien, NightReport tinh so lieu cho bieu do.
internal val shortDate = DateTimeFormatter.ofPattern("dd/MM")
private const val DEMO_MONTH = 5
private val date = DateTimeFormatter.ofPattern("dd/MM/yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(state: AppState, vm: SleepViewModel, openAtlas: () -> Unit) {
    val today = Instant.ofEpochMilli(state.now).atZone(ZoneId.systemDefault()).toLocalDate()
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var anchorDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var start by rememberSaveable { mutableLongStateOf(today.minusDays(6).toEpochDay()) }
    var end by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var picker by rememberSaveable { mutableStateOf(false) }
    val anchor = minOf(LocalDate.ofEpochDay(anchorDay), today)
    val preview = mode == DEMO_MONTH
    val source = if (preview) remember(today) { demoMonth(ZonedDateTime.now()) } else state.sessions
    val connection = if (preview) state.connection.copy(demo = true) else state.connection
    val window =
        if (preview) SleepWindow(source.first().date, source.last().date)
        else
            reportPeriod(
                mode,
                anchor,
                today,
                SleepWindow(LocalDate.ofEpochDay(start), LocalDate.ofEpochDay(end)),
            )
    val rows = remember(source, window) { window.filter(source).sortedBy { it.end } }
    val previous = remember(source, window, mode) { window.previous(mode).filter(source) }
    var retry by remember { mutableIntStateOf(0) }
    var data by remember(rows, connection) { mutableStateOf<NightData?>(null) }
    LaunchedEffect(connection, rows, retry, state.serverReachable) {
        data = vm.measurements(rows, connection)
    }
    val report =
        remember(rows, data, state.goal) { NightReport(rows, data?.rooms.orEmpty(), state.goal) }
    if (picker) {
        val calendar =
            rememberDateRangePickerState(
                initialSelectedStartDateMillis = start * 86400000,
                initialSelectedEndDateMillis = end * 86400000,
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long) =
                            utcTimeMillis <= today.toEpochDay() * 86400000
                    },
            )
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(
                    {
                        start = calendar.selectedStartDateMillis!! / 86400000
                        end = calendar.selectedEndDateMillis!! / 86400000
                        mode = 4
                        picker = false
                    },
                    enabled =
                        calendar.selectedStartDateMillis != null &&
                            calendar.selectedEndDateMillis != null,
                ) {
                    Text("Áp dụng")
                }
            },
            dismissButton = { TextButton({ picker = false }) { Text("Hủy") } },
        ) {
            DateRangePicker(
                calendar,
                Modifier.weight(1f),
                title = null,
                headline = {
                    Text(
                        "Chọn ngày bắt đầu và kết thúc",
                        Modifier.padding(start = 18.dp),
                        fontSize = 14.sp,
                    )
                },
            )
        }
    }
    fun shift(direction: Long) {
        val next =
            when (mode) {
                1 -> window.from.plusWeeks(direction)
                2 -> window.from.plusMonths(direction)
                else -> window.from.plusYears(direction)
            }
        anchorDay = minOf(today, next).toEpochDay()
    }
    Page("Thống kê giấc ngủ") {
        Column {
            LiquidSegmentedControl(
                listOf("Hôm nay", "Theo tuần", "Theo tháng"),
                if (mode < 3) mode else -1,
                {
                    mode = it
                    anchorDay = today.toEpochDay()
                },
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    mode == 3,
                    {
                        mode = 3
                        anchorDay = today.toEpochDay()
                    },
                    { Text("Theo năm") },
                )
                FilterChip(
                    mode == 4,
                    { picker = true },
                    { Text("Tùy chọn") },
                    leadingIcon = { Icon(Icons.Outlined.DateRange, null, Modifier.size(17.dp)) },
                )
                FilterChip(
                    preview,
                    { mode = if (preview) 1 else DEMO_MONTH },
                    { Text("30 ngày mẫu") },
                )
                if (mode in 1..3 && window.until < today)
                    TextButton({ anchorDay = today.toEpochDay() }) { Text("Hiện tại") }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (mode in 1..3)
                    LiquidIconButton(Icons.Outlined.ChevronLeft, "Kỳ trước", { shift(-1) })
                Text(
                    if (window.from == window.until) date.format(window.from)
                    else "${date.format(window.from)} – ${date.format(window.until)}",
                    color = Ink,
                    fontSize = 14.sp,
                )
                if (mode in 1..3)
                    LiquidIconButton(
                        Icons.Outlined.ChevronRight,
                        "Kỳ sau",
                        { shift(1) },
                        enabled = window.until < today,
                    )
            }
        }
        if (!preview)
            Panel(Modifier.clickable(onClick = openAtlas), color = Lavender) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Timeline, null, tint = Teal)
                    Column(Modifier.weight(1f)) {
                        SectionTitle("Bản đồ nhịp ngủ")
                        SmallLabel("So sánh nhịp ngủ trong 14 ngày")
                    }
                    Icon(Icons.Outlined.ChevronRight, null)
                }
            }
        if (connection.demo) StatusPill("Dữ liệu trải nghiệm")
        if (rows.isEmpty()) {
            Panel {
                SectionTitle("Chưa có phiên đã kết thúc")
                SmallLabel("Chọn khoảng ngày khác hoặc ghi thêm một giấc ngủ.")
            }
        } else {
            Overview(report, previous, vm::setGoal)
            if (data == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (data?.offline == true) {
                SmallLabel("Máy chủ chưa phản hồi. Đang dùng số đo đã lưu nếu có.")
                TextButton({ retry++ }) { Text("Thử tải lại") }
            }
            key(window, rows, data) { ReportCharts(report, window) }
            val coach =
                if (preview)
                    AppState(
                        connection = connection,
                        sessions = rows,
                        settings = state.settings,
                        goal = state.goal,
                        aiPersonalization = state.aiPersonalization,
                    )
                else state
            CoachCard(coach, window, report)
            SmallLabel(
                "Phiên được tính theo ngày thức dậy. Trung bình bỏ qua ngày thiếu dữ liệu. Các chỉ số phòng là trung bình của các phiên có số đo."
            )
        }
    }
}

@Composable
private fun Overview(report: NightReport, previous: List<SleepSession>, save: (Int) -> Unit) {
    var setting by remember { mutableStateOf(false) }
    if (setting) {
        var value by remember { mutableFloatStateOf(report.goal.toFloat()) }
        AlertDialog(
            onDismissRequest = { setting = false },
            title = { Text("Mục tiêu mỗi ngày") },
            text = {
                Column {
                    Text(durationText(value.toLong()))
                    Slider(value, { value = it }, valueRange = 60f..960f, steps = 59)
                }
            },
            confirmButton = {
                TextButton({
                    save((value / 15 + .5f).toInt() * 15)
                    setting = false
                }) {
                    Text("Lưu")
                }
            },
            dismissButton = { TextButton({ setting = false }) { Text("Hủy") } },
        )
    }
    Panel(color = Lavender) {
        SmallLabel("Trung bình / ngày có ghi nhận")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(durationText(report.mean), fontSize = 32.sp, color = Ink)
                if (previous.isEmpty()) SmallLabel("Chưa có dữ liệu kỳ trước")
                else {
                    val delta = report.mean - dailyAverage(previous)
                    SmallLabel("${if (delta > 0) "+" else ""}$delta phút/ngày so với kỳ trước")
                }
            }
            MoonOrb(Modifier.size(78.dp), (report.mean.toFloat() / report.goal).coerceIn(0f, 1f))
        }
        HorizontalDivider(color = Border)
        Text(
            "Tổng ${durationText(report.totals.values.sum())} · ${report.totals.size} ngày · ${report.rows.size} phiên"
        )
        Text(
            "Đi ngủ ${report.bed?.let(::atlasClock) ?: "—"}   /   Thức dậy ${report.wake?.let(::atlasClock) ?: "—"}"
        )
        SmallLabel(
            "Điểm trung bình · ${report.score?.let { it.display() + "/5" } ?: "Chưa đánh giá"}"
        )
        val longest = report.totals.maxBy { it.value }
        val shortest = report.totals.minBy { it.value }
        SmallLabel("Nhiều nhất ${shortDate.format(longest.key)} · ${durationText(longest.value)}")
        SmallLabel("Ít nhất ${shortDate.format(shortest.key)} · ${durationText(shortest.value)}")
        TextButton({ setting = true }) {
            Text(
                "Đạt ${report.goalDays}/${report.totals.size} ngày · Sửa mục tiêu ${durationText(report.goal.toLong())}"
            )
        }
    }
}
