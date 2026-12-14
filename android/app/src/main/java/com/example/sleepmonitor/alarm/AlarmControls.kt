package com.example.sleepmonitor.alarm

import android.Manifest
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.*
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.sleepmonitor.ui.components.SmallLabel
import java.time.LocalTime
import kotlinx.coroutines.delay

// Chon gio theo so phut tu nua dem va mo phan cap quyen bao thuc chinh xac.
@Composable
fun tickingNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    return now
}

fun pickTime(context: Context, minute: Int, select: (Int) -> Unit) {
    val initial = if (minute < 0) LocalTime.now().toSecondOfDay() / 60 else minute
    TimePickerDialog(
            context,
            { _, hour, min -> select(hour * 60 + min) },
            initial / 60,
            initial % 60,
            true,
        )
        .show()
}

@Composable
fun SchedulePermissions(alarms: Boolean) {
    val c = LocalContext.current
    val manager = c.getSystemService(NotificationManager::class.java)
    var exact by remember { mutableStateOf(c.canSchedule()) }
    var enabled by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    var full by remember { mutableStateOf(true) }
    var denied by remember { mutableStateOf(false) }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            enabled = it
            denied = !it
        }
    LifecycleResumeEffect(Unit) {
        exact = c.canSchedule()
        enabled = manager.areNotificationsEnabled()
        full = Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
        if (exact) Alarms.restore(c)
        onPauseOrDispose {}
    }
    fun settings(action: String) {
        val uri = Uri.parse("package:${c.packageName}")
        runCatching { c.startActivity(Intent(action, uri)) }
            .onFailure {
                c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            }
    }
    if (!exact) {
        SmallLabel("Cần cấp quyền Báo thức và lời nhắc để kích hoạt lịch chính xác.")
        Button({ settings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }) {
            Text("Cấp quyền hẹn giờ")
        }
    }
    if (!enabled)
        TextButton({
            if (Build.VERSION.SDK_INT >= 33 && !denied)
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            else settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        }) {
            Text("Bật thông báo để điều khiển khi khóa máy")
        }
    if (alarms && !full)
        TextButton({ settings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) }) {
            Text("Cho phép báo thức toàn màn hình")
        }
}
