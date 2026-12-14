package com.example.sleepmonitor.alarm

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.util.UUID

// Chon gio, ngay lap va noi phat bao thuc. Alarms luu lich va dong bo thiet bi.
private val weekdays = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
private val targets = listOf("Điện thoại", "IoT", "Cả hai")

@Composable
fun AlarmScreen(demo: Boolean) {
    val c = LocalContext.current
    val now = tickingNow()
    val rows by Alarms.rows.collectAsState()
    val status by Alarms.status.collectAsState()
    val next = rows.filter { it.at > 0 }.minByOrNull { it.at }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    fun save(items: List<WakeAlarm>) {
        Alarms.save(c, items)
        WakeService.refresh(c)
    }
    Page("Báo thức") {
        SchedulePermissions(true)
        Panel(color = Lavender) {
            SmallLabel("BÁO THỨC TIẾP THEO")
            if (next == null) SectionTitle("Chưa đặt giờ thức dậy")
            else {
                Text(clockText(next.at), color = Ink, fontSize = 40.sp)
                SmallLabel("${dateText(next.at)} · còn ${remaining(next.at, now)}")
            }
            SmallLabel(if (demo) "Trải nghiệm · Chỉ báo trên điện thoại" else status.message)
            PrimaryAction("THÊM BÁO THỨC", { editor = "" }, icon = Icons.Outlined.AddAlarm)
        }
        rows
            .sortedBy { it.minute }
            .forEach { alarm ->
                Panel(Modifier.clickable { editor = alarm.id }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                timeLabel(alarm.minute),
                                fontSize = 30.sp,
                                color = if (alarm.at > 0) Ink else Muted,
                            )
                            SmallLabel(
                                weekdays
                                    .filterIndexed { i, _ -> alarm.days and (1 shl i) != 0 }
                                    .joinToString(" ")
                                    .ifEmpty { "Một lần" } + " · " + targets[alarm.target]
                            )
                            if (alarm.snoozed) SmallLabel("Báo lại lúc ${clockText(alarm.at)}")
                        }
                        IconButton({ editor = alarm.id }) { Icon(Icons.Outlined.Edit, "Sửa") }
                        Switch(
                            alarm.at > 0,
                            { enabled ->
                                val at =
                                    if (enabled) nextTime(alarm.minute, now, alarm.days) else 0L
                                save(
                                    rows.map {
                                        if (it == alarm) it.copy(at = at, snoozed = false) else it
                                    }
                                )
                            },
                        )
                    }
                }
            }
    }
    editor?.let { id ->
        val original = rows.find { it.id == id }
        var minute by rememberSaveable(id) { mutableIntStateOf(original?.minute ?: 420) }
        var mask by rememberSaveable(id) { mutableIntStateOf(original?.days ?: 0) }
        var tone by rememberSaveable(id) { mutableStateOf(original?.tone.orEmpty()) }
        var target by rememberSaveable(id) { mutableIntStateOf(original?.target ?: PHONE) }
        val picker =
            rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                @Suppress("DEPRECATION")
                val sound =
                    it.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (sound != null) tone = sound.toString()
            }
        AlertDialog(
            onDismissRequest = { editor = null },
            title = { Text(if (original == null) "Thêm báo thức" else "Sửa báo thức") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton({ pickTime(c, minute) { minute = it } }) {
                        Text(timeLabel(minute), fontSize = 38.sp)
                    }
                    SmallLabel(if (mask == 0) "Một lần · Chọn ngày để lặp" else "Lặp hằng tuần")
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        weekdays.forEachIndexed { i, day ->
                            val bit = 1 shl i
                            FilterChip(mask and bit != 0, { mask = mask xor bit }, { Text(day) })
                        }
                    }
                    SmallLabel("Phát trên")
                    targets.forEachIndexed { i, label ->
                        Row(
                            Modifier.fillMaxWidth().clickable { target = i },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(target == i, { target = i })
                            Text(label)
                        }
                    }
                    if (target != PHONE)
                        SmallLabel(
                            "IoT cần XIAO đã đồng bộ. Điện thoại dự phòng sau 7 giây nếu mất tín hiệu báo."
                        )
                    val label =
                        remember(tone) {
                            if (tone.isEmpty()) "Mặc định"
                            else
                                runCatching {
                                        RingtoneManager.getRingtone(c, Uri.parse(tone))?.getTitle(c)
                                    }
                                    .getOrNull() ?: "Mặc định"
                        }
                    OutlinedButton({
                        picker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(
                                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                                    RingtoneManager.TYPE_ALARM,
                                )
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        )
                    }) {
                        Text("Âm báo · $label")
                    }
                    if (original != null)
                        TextButton({
                            save(rows - original)
                            editor = null
                        }) {
                            Text("Xóa báo thức", color = Rose)
                        }
                }
            },
            confirmButton = {
                TextButton({
                    val alarm =
                        WakeAlarm(
                            original?.id ?: UUID.randomUUID().toString(),
                            minute,
                            mask,
                            tone,
                            target,
                            nextTime(minute, System.currentTimeMillis(), mask),
                        )
                    save(rows.filterNot { it.id == id } + alarm)
                    editor = null
                }) {
                    Text("Lưu và bật")
                }
            },
            dismissButton = { TextButton({ editor = null }) { Text("Hủy") } },
        )
    }
}
