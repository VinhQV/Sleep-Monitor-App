package com.example.sleepmonitor.ui.stats

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

// Su dung ngay thuc day de doi chieu nhip ngu cac ngay trong tuan.
@Composable
fun SleepAtlasScreen(rows: List<SleepSession>, demo: Boolean, detail: (String) -> Unit) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    var sample by rememberSaveable { mutableStateOf(false) }
    Page("Bản đồ nhịp ngủ", "14 ngày theo ngày thức dậy") {
        LiquidSegmentedControl(
            listOf(if (demo) "Nhật ký trải nghiệm" else "Nhật ký của tôi", "Xem ví dụ"),
            if (sample) 1 else 0,
            { sample = it == 1 },
        )
        key(sample, demo) {
            val nights =
                remember(rows, sample, today, zone) {
                    atlasNights(if (sample) sampleAtlas(today, zone) else rows, today, zone)
                }
            val prefs = remember {
                context.getSharedPreferences(
                    "atlas-day-kinds" + com.example.sleepmonitor.data.RoomAccount.scope(context),
                    Context.MODE_PRIVATE,
                )
            }
            val labels =
                remember(nights) {
                    mutableStateMapOf<String, DayKind>().apply {
                        for (night in nights) {
                            val id = night.session.id
                            val kind =
                                if (sample) {
                                    if (night.date.dayOfWeek.value >= 6) DayKind.FREE
                                    else DayKind.SCHEDULED
                                } else
                                    DayKind.entries.find {
                                        it.name == prefs.getString("$demo/$id", null)
                                    } ?: DayKind.UNSET
                            put(id, kind)
                        }
                    }
                }
            var pickedDay by rememberSaveable {
                mutableStateOf((nights.lastOrNull()?.date ?: today).toEpochDay())
            }
            val selected = LocalDate.ofEpochDay(pickedDay)
            val night = nights.find { it.date == selected }
            val latestWeek = selected > today.minusDays(7)
            val first = today.minusDays(if (latestWeek) 6 else 13)
            Panel {
                SectionTitle(if (sample) "Bản đồ ví dụ" else "Khung giờ đã ghi")
                SmallLabel(
                    "${nights.size}/14 ngày có phiên · Thanh biểu diễn khoảng ngủ, chấm xanh đánh dấu điểm giữa."
                )
                LiquidSegmentedControl(
                    listOf("7 ngày trước", "7 ngày gần đây"),
                    if (latestWeek) 1 else 0,
                    {
                        val from = today.minusDays(if (it == 1) 6 else 13)
                        pickedDay =
                            (nights.lastOrNull { n -> n.date in from..from.plusDays(6) }?.date
                                    ?: from.plusDays(6))
                                .toEpochDay()
                    },
                )
                AtlasChart(first, nights, selected) { pickedDay = it.toEpochDay() }
                HorizontalDivider(color = Border)
                if (night != null) {
                    Text(
                        "${selected.format(atlasDate)}   ${atlasClock(night.startMinute)} → ${atlasClock(night.endMinute)}",
                        color = Ink,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SmallLabel(
                        "${elapsedText(night.session.durationMillis)} · Điểm giữa ${atlasClock(night.midpoint)}"
                    )
                    SmallLabel("Sáng hôm đó bạn có phải dậy theo lịch học hoặc làm việc?")
                    val id = night.session.id
                    LiquidSegmentedControl(
                        DayKind.entries.map { it.label },
                        (labels[id] ?: DayKind.UNSET).ordinal,
                        {
                            val kind = DayKind.entries[it]
                            labels[id] = kind
                            if (!sample) prefs.edit().putString("$demo/$id", kind.name).apply()
                        },
                    )
                    if (!sample) TextButton({ detail(id) }) { Text("Mở phiên đã ghi") }
                } else {
                    Text("${selected.format(atlasDate)} · Chưa có phiên phù hợp", color = Ink)
                    SmallLabel("Mỗi ngày dùng phiên hoàn tất dài nhất, từ 1 phút đến dưới 24 giờ.")
                }
            }
            val scheduled = nights.filter { labels[it.session.id] == DayKind.SCHEDULED }
            val free = nights.filter { labels[it.session.id] == DayKind.FREE }
            val a = typicalMidpoint(scheduled.map { it.midpoint })
            val b = typicalMidpoint(free.map { it.midpoint })
            Panel {
                SectionTitle("Ngày có lịch và ngày tự do")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Metric("Có lịch · ${scheduled.size} ngày", a?.let(::atlasClock) ?: "—")
                    Metric("Tự do · ${free.size} ngày", b?.let(::atlasClock) ?: "—")
                }
                val difference = if (a != null && b != null) clockShift(a, b) else null
                val finding =
                    when (difference) {
                        null ->
                            if (scheduled.size < 2 || free.size < 2)
                                "Chọn loại ngày trên bản đồ. Mỗi nhóm cần ít nhất 2 ngày để so sánh điểm giữa."
                            else
                                "Giờ ngủ phân tán rộng. Chưa có điểm giữa điển hình cho cả hai nhóm."
                        0 -> "Hai nhóm có cùng điểm giữa điển hình."
                        -720 -> "Điểm giữa của hai nhóm cách nhau 12 giờ."
                        else ->
                            "Ngày tự do có điểm giữa ${if (difference > 0) "muộn" else "sớm"} hơn ${abs(difference)} phút."
                    }
                Text(finding, color = Ink)
                if (difference != null)
                    OutlinedButton({
                        val report =
                            listOf(
                                    if (sample || demo) "Bản đồ nhịp ngủ · Dữ liệu ví dụ"
                                    else "Bản đồ nhịp ngủ",
                                    "${today.minusDays(13).format(atlasDate)} – ${today.format(atlasDate)} · ${nights.size}/14 ngày",
                                    "Điểm giữa ngày có lịch (${scheduled.size} ngày) ${atlasClock(a!!)}",
                                    "Điểm giữa ngày tự do (${free.size} ngày) ${atlasClock(b!!)}",
                                    finding,
                                )
                                .joinToString("\n")
                        val intent =
                            Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, report)
                        context.startActivity(Intent.createChooser(intent, "Chia sẻ bản so sánh"))
                    }) {
                        Text("Chia sẻ bản so sánh")
                    }
            }
            SchedulePlanner(night)
            var explain by rememberSaveable { mutableStateOf(false) }
            TextButton({ explain = !explain }) {
                Text(if (explain) "Thu gọn cách tính" else "Xem cách tính")
            }
            if (explain)
                Panel {
                    SmallLabel(
                        "Mỗi ngày thức dậy lấy phiên hoàn tất dài nhất dưới 24 giờ. Điểm giữa nằm ở nửa thời lượng phiên. App tính giờ trung bình trên vòng 24 giờ để xử lý các phiên qua nửa đêm."
                    )
                    SmallLabel(
                        "Bạn tự chọn loại ngày. App chỉ so sánh khi mỗi nhóm có ít nhất hai ngày và các giờ đủ tập trung. Đây là mô tả lịch tự ghi. Tham khảo Wittmann và cộng sự, Social Jetlag (2006)."
                    )
                }
        }
    }
}

@Composable
private fun SchedulePlanner(night: AtlasNight?) {
    val context = LocalContext.current
    var bed by rememberSaveable { mutableIntStateOf(23 * 60) }
    var wake by rememberSaveable { mutableIntStateOf(7 * 60) }
    fun edit(value: Int, change: (Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> change(h * 60 + m) }, value / 60, value % 60, true)
            .show()
    }
    Panel {
        SectionTitle("Thử một lịch ngủ")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ edit(bed) { bed = it } }, Modifier.weight(1f)) {
                Text("Ngủ ${atlasClock(bed)}")
            }
            OutlinedButton({ edit(wake) { wake = it } }, Modifier.weight(1f)) {
                Text("Dậy ${atlasClock(wake)}")
            }
        }
        val minutes = plannedDuration(bed, wake)
        if (minutes == 0) SmallLabel("Chọn hai giờ khác nhau để tính khoảng nghỉ.")
        else {
            Text(
                durationText(minutes.toLong()),
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )
            SmallLabel("Khoảng nghỉ dự kiến · Điểm giữa ${atlasClock(bed + minutes / 2)}")
            night?.let {
                val delta = minutes.toLong() - it.session.durationMinutes
                SmallLabel(
                    if (delta == 0L) "Bằng thời lượng ngày ${it.date.format(atlasDate)}."
                    else
                        "${if (delta > 0) "Dài" else "Ngắn"} hơn ${abs(delta)} phút so với phiên ngày ${it.date.format(atlasDate)}."
                )
            }
        }
    }
}
