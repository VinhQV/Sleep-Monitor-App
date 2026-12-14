package com.example.sleepmonitor.ui.stats

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import com.example.sleepmonitor.viewmodel.AppState
import java.time.LocalDate
import kotlinx.coroutines.*

// Chi goi AI khi nguoi dung yeu cau. Goi y tinh tai may co the hien tu du lieu da luu.
@Composable
fun DailyCoach(state: AppState) {
    val today = LocalDate.now()
    val month = SleepWindow(today.minusDays(29), today)
    val week = SleepWindow(today.minusDays(6), today)
    val report =
        remember(state.sessions, state.nights, state.goal, today) {
            NightReport(month.filter(state.sessions), state.nights.rooms, state.goal)
        }
    val weekly = week.filter(report.rows)
    val live = state.environment
    Panel {
        SectionTitle("Gợi ý trước khi ngủ")
        val room =
            personalTip(
                CoachFocus.ROOM,
                state.sessions,
                live,
                state.settings,
                System.currentTimeMillis(),
            )
        if (state.connection.demo || live.current?.source == "simulator")
            SmallLabel("Số đo mô phỏng")
        if (!state.connection.demo && (!state.serverReachable || !live.status.online)) {
            SmallLabel("Mất kết nối phòng ngủ · Kiểm tra thiết bị trước khi điều chỉnh.")
        } else {
            Text(room.observation)
            SmallLabel(room.nextStep)
        }
        if (weekly.isNotEmpty())
            SmallLabel("7 ngày · ${durationText(dailyAverage(weekly))}/ngày có ghi nhận")
        if (report.rows.isNotEmpty())
            SmallLabel("30 ngày · ${durationText(report.mean)}/ngày có ghi nhận")
    }
    if (report.rows.isNotEmpty()) CoachCard(state, month, report, true)
}

@Composable
fun CoachCard(state: AppState, window: SleepWindow, report: NightReport, morning: Boolean = false) {
    val latest = report.latest ?: return
    val wakeTime = latest.end ?: return
    val key =
        listOf(
            window,
            report.rows,
            report.rooms,
            state.connection,
            state.aiPersonalization,
            state.goal,
        )
    var request by remember(key) { mutableIntStateOf(0) }
    var answer by remember(key) { mutableStateOf("") }
    var pending by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key, request) {
        if (request == 0 || !state.aiPersonalization) return@LaunchedEffect
        pending = true
        failed = false
        try {
            answer =
                withContext(Dispatchers.IO) {
                    askReport(
                        state.connection,
                        state.settings,
                        state.aiPersonalization,
                        window,
                        report,
                        morning,
                    )
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            pending = false
        }
    }
    Panel(color = Lavender) {
        SectionTitle(if (morning) "Báo cáo sau khi thức dậy" else "Sleep AI · Kỳ đã chọn")
        SmallLabel(
            if (state.connection.demo) "Dữ liệu trải nghiệm" else "Nhật ký và số đo thiết bị"
        )
        if (morning) {
            Text(
                "${dateText(wakeTime)} · ${clockText(latest.start)} – ${clockText(wakeTime)} · ${elapsedText(latest.durationMillis)}"
            )
            SmallLabel("${latest.wakeCountText()} · ${qualities[latest.quality]}")
            val room = report.rooms[latest.id]
            if (room != null && room.count > 0) {
                SmallLabel(
                    "${room.count} mẫu · " +
                        report.measures
                            .mapNotNull { m -> m.read(room)?.let { "${it.display()} ${m.unit}" } }
                            .joinToString(" · ")
                )
            } else SmallLabel("Chưa có số đo phòng trong phiên này.")
            val lastWeek =
                report.rows.filter {
                    it.date >= LocalDate.now().minusDays(6) && it.date < latest.date
                }
            if (lastWeek.isNotEmpty()) {
                val delta = latest.durationMinutes - dailyAverage(lastWeek)
                SmallLabel(
                    "So với ${dailyMinutes(lastWeek).size} ngày trước có ghi nhận trong tuần qua · ${if (delta > 0) "+" else ""}$delta phút"
                )
            }
        }
        report.rooms[latest.id]
            ?.takeIf { it.count > 0 }
            ?.let { room ->
                val tip = roomAdvice(room, emptyList(), state.settings, true)
                if (tip.priority) {
                    Text("Phiên gần nhất · " + tip.title, color = Amber)
                    SmallLabel(tip.evidence + " " + tip.action)
                }
                report.similarNights(room, latest.date)?.let { SmallLabel(it.description()) }
            }
        val comparisons = report.comparisons()
        if (comparisons.isNotEmpty()) {
            comparisons.forEach { SmallLabel(it) }
            SmallLabel("So sánh 4–5 với 1–2 sao. Chênh lệch chỉ mô tả các phiên đã ghi.")
        }
        report.advice(state.settings).forEachIndexed { index, tip -> Text("${index + 1}. $tip") }
        if (pending) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (answer.isNotEmpty()) Text(answer)
        if (failed) SmallLabel("Chưa nhận được phản hồi AI. Gợi ý trên được tính trên máy.")
        if (state.aiPersonalization) {
            TextButton({ request++ }, enabled = !pending) {
                Text(if (failed) "Thử lại" else "Phân tích thêm với Sleep AI")
            }
        } else SmallLabel("Đang dùng gợi ý trên máy. Có thể bật cá nhân hóa trong Cài đặt.")
    }
}
