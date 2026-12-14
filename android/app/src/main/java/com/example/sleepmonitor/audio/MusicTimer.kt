package com.example.sleepmonitor.audio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.sleepmonitor.alarm.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.time.*

// Doi lua chon cua nguoi dung thanh MusicPlan. Scheduler dang ky gio bat va tat nhac.
@Composable
internal fun MusicTimer(selected: Track, tracks: List<Track>) {
    val c = LocalContext.current
    val now = tickingNow()
    val current = c.plan()
    var editing by rememberSaveable { mutableStateOf(false) }
    var delay by rememberSaveable { mutableStateOf("") }
    var duration by rememberSaveable { mutableStateOf("30") }
    var startMinute by rememberSaveable { mutableIntStateOf(-1) }
    var endMinute by rememberSaveable { mutableIntStateOf(-1) }
    var message by remember { mutableStateOf("") }
    Panel {
        SectionTitle("Hẹn giờ phát")
        SchedulePermissions(false)
        val active = current.start > 0 || current.stop > 0
        if (active) {
            SmallLabel(tracks.firstOrNull { it.uri == current.uri }?.title.orEmpty())
            for ((label, time) in listOf("Mở" to current.start, "Tắt" to current.stop)) {
                if (time > 0) Text("$label ${clockText(time)} · còn ${remaining(time, now)}")
            }
            Row {
                TextButton({
                    startMinute =
                        if (current.start > 0)
                            Instant.ofEpochMilli(current.start)
                                .atZone(ZoneId.systemDefault())
                                .toLocalTime()
                                .toSecondOfDay() / 60
                        else -1
                    endMinute =
                        if (current.stop > 0)
                            Instant.ofEpochMilli(current.stop)
                                .atZone(ZoneId.systemDefault())
                                .toLocalTime()
                                .toSecondOfDay() / 60
                        else -1
                    delay = ""
                    duration = ""
                    editing = true
                }) {
                    Text("Sửa lịch")
                }
                TextButton({
                    savePlan(c, MusicPlan())
                    editing = false
                }) {
                    Text("Hủy lịch", color = Rose)
                }
            }
        }
        if (editing || !active) {
            SmallLabel("Bắt đầu · ${selected.title}")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    delay,
                    {
                        delay = it.filter(Char::isDigit).take(4)
                        startMinute = -1
                    },
                    Modifier.weight(1f),
                    label = { Text("Mở sau (phút)") },
                    singleLine = true,
                )
                OutlinedButton({
                    pickTime(c, startMinute) {
                        startMinute = it
                        delay = ""
                    }
                }) {
                    Text(if (startMinute < 0) "Chọn giờ" else timeLabel(startMinute))
                }
            }
            TextButton({
                startMinute = -1
                delay = ""
            }) {
                Text("Phát ngay")
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                listOf(15, 30, 45, 60, 90).forEach { min ->
                    FilterChip(
                        duration == min.toString(),
                        {
                            duration = min.toString()
                            endMinute = -1
                        },
                        { Text("$min′") },
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    duration,
                    {
                        duration = it.filter(Char::isDigit).take(4)
                        endMinute = -1
                    },
                    Modifier.weight(1f),
                    label = { Text("Tắt sau (phút)") },
                    singleLine = true,
                )
                OutlinedButton({
                    pickTime(c, endMinute) {
                        endMinute = it
                        duration = ""
                    }
                }) {
                    Text(if (endMinute < 0) "Giờ tắt" else timeLabel(endMinute))
                }
            }
            TextButton({
                duration = ""
                endMinute = -1
            }) {
                Text("Phát đến khi tự dừng")
            }
            val start =
                if (startMinute >= 0) nextTime(startMinute, now)
                else now + (delay.toLongOrNull() ?: 0) * 60000
            val stop =
                when {
                    endMinute >= 0 -> nextTime(endMinute, start)
                    duration.isNotBlank() -> start + duration.toLong() * 60000
                    else -> 0L
                }
            SmallLabel(
                "${if (start == now) "Ngay bây giờ" else clockText(start) + " " + dateText(start)}" +
                    if (stop > 0) " → ${clockText(stop)} ${dateText(stop)} · giảm âm 15 giây cuối"
                    else ""
            )
            if (message.isNotEmpty()) Text(message, color = Rose)
            PrimaryAction(
                if (start == now) "PHÁT VÀ ÁP DỤNG" else "LƯU LỊCH",
                {
                    if (!c.canSchedule() && (start > now || stop > 0))
                        message = "Cần cấp quyền hẹn giờ."
                    else {
                        savePlan(c, MusicPlan(if (start > now) start else 0, stop, selected.uri))
                        if (start == now && !MusicService.playback.value.playing)
                            MusicService.play(c, selected.uri)
                        if (start > now) MusicService.pause()
                        editing = false
                        message = ""
                    }
                },
                stop == 0L || stop > start,
            )
        }
    }
}
