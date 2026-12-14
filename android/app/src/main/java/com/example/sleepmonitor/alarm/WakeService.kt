package com.example.sleepmonitor.alarm

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.*
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.example.sleepmonitor.R
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.domain.clockText
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

// Quan ly nhung bao thuc dang reo, bao gom truong hop nhieu lich trung gio.
private const val CHANNEL = "wake-clock-v1"
private const val NOTICE = 722

class WakeService : Service() {
    private var sound: MediaPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var began = 0L
    private var toneStarted = 0L
    private var lock: PowerManager.WakeLock? = null

    companion object {
        val ringing = MutableStateFlow<List<WakeAlarm>>(emptyList())
        private var running: WakeService? = null

        fun refresh(c: Context) {
            ringing.value = ringing.value.filter { it in Alarms.rows.value }
            Alarms.reschedule(c)
            if (ringing.value.isEmpty()) running?.finishRing()
        }

        fun resolve(c: Context, minutes: Int) {
            val group = ringing.value
            val now = System.currentTimeMillis()
            Alarms.save(
                c,
                Alarms.rows.value.map { if (it in group) it.afterRing(now, minutes) else it },
            )
            refresh(c)
        }
    }

    override fun onBind(intent: Intent?) = null

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Báo thức", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val screen =
            PendingIntent.getActivity(this, 0, Intent(this, WakeActivity::class.java), flags)
        fun button(min: Int) =
            PendingIntent.getService(
                this,
                min,
                Intent(this, WakeService::class.java).setAction("resolve").putExtra("minutes", min),
                flags,
            )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_sleep_notification)
            .setContentTitle("Đến giờ thức dậy")
            .setContentText("Chạm để chọn thời gian báo lại")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(screen, true)
            .setContentIntent(screen)
            .addAction(0, "Báo lại 5 phút", button(5))
            .addAction(0, "Tắt", button(0))
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "resolve") {
            resolve(this, intent.getIntExtra("minutes", 0))
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTICE, notification())
        val now = System.currentTimeMillis()
        val due = Alarms.rows.value.filter { it.at in 1..now }
        if (due.isEmpty()) {
            Alarms.reschedule(this)
            stopSelf()
            return START_NOT_STICKY
        }
        MusicService.stop()
        val music = plan()
        if (music.start == 0L) savePlan(this, MusicPlan())
        ringing.value = due
        Alarms.reschedule(this)
        if (running == null) {
            running = this
            lock =
                getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepMonitor:wake")
                    .apply { acquire(620000L) }
            began = SystemClock.elapsedRealtime()
            scope.launch {
                while (isActive && ringing.value.isNotEmpty()) {
                    val elapsed = SystemClock.elapsedRealtime() - began
                    if (elapsed > 600000) {
                        resolve(this@WakeService, 0)
                        break
                    }
                    if (elapsed % 2000 < 250 && ringing.value.any { it.target != PHONE })
                        Alarms.sync(this@WakeService)
                    val phone = ringing.value.firstOrNull { it.target != BOARD }
                    val needsBackup =
                        elapsed >= 7000 &&
                            ringing.value.any { it.id !in Alarms.status.value.active }
                    if (phone != null || needsBackup) {
                        if (sound == null) playTone(phone ?: ringing.value.first())
                        val gain =
                            ((SystemClock.elapsedRealtime() - toneStarted) / 25000f).coerceIn(
                                .08f,
                                1f,
                            )
                        sound?.setVolume(gain, gain)
                    } else silence()
                    delay(250)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun playTone(alarm: WakeAlarm) {
        val local = Uri.parse("android.resource://$packageName/${R.raw.nocturne}")
        val uri =
            if (alarm.tone.isEmpty())
                RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            else Uri.parse(alarm.tone)
        for (source in listOfNotNull(uri, local)) {
            val player = MediaPlayer()
            try {
                player.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                )
                player.setDataSource(this, source)
                player.isLooping = true
                player.setVolume(.08f, .08f)
                player.prepare()
                player.start()
                toneStarted = SystemClock.elapsedRealtime()
                sound = player
                return
            } catch (_: Exception) {
                player.release()
            }
        }
    }

    private fun silence() {
        sound?.release()
        sound = null
    }

    private fun finishRing() {
        silence()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        silence()
        if (lock?.isHeld == true) lock?.release()
        running = null
        ringing.value = emptyList()
        super.onDestroy()
    }
}

class WakeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            SleepTheme {
                val rows by WakeService.ringing.collectAsState()
                LaunchedEffect(rows) { if (rows.isEmpty()) finish() }
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.fillMaxSize().padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement =
                            Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
                    ) {
                        MoonOrb(Modifier.size(116.dp), 1f)
                        Text(clockText(tickingNow()), style = MaterialTheme.typography.displayLarge)
                        Text("Đến giờ thức dậy")
                        PrimaryAction("TẮT BÁO THỨC", { WakeService.resolve(this@WakeActivity, 0) })
                        Text("Báo lại sau")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(5, 10, 15).forEach {
                                OutlinedButton(
                                    { WakeService.resolve(this@WakeActivity, it) },
                                    contentPadding = PaddingValues(12.dp),
                                ) {
                                    Text("$it phút")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
