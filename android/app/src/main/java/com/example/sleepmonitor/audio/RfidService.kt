package com.example.sleepmonitor.audio

import android.app.*
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.sleepmonitor.MainActivity
import com.example.sleepmonitor.R
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

data class RfidStatus(
    val enabled: Boolean = false,
    val message: String = "",
    val sessionId: String? = null,
)

// May chu ghi phien ngu. Dien thoai da bat RC522 theo doi id phien de dieu khien nhac.
class RfidService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitor: Job? = null
    private var connection: Connection? = null

    companion object {
        private const val CHANNEL = "sleep_rc522"
        private const val WAITING = "Đang kết nối đầu đọc…"
        val status = MutableStateFlow(RfidStatus())

        private fun prefs(c: Context) = c.getSharedPreferences("rc522", Context.MODE_PRIVATE)

        fun configure(c: Context, server: Connection, enabled: Boolean) {
            prefs(c).edit().putBoolean(connectionFingerprint(server), enabled).apply()
            restore(c, server)
        }

        fun restore(c: Context, server: Connection) {
            if (server.demo || !prefs(c).getBoolean(connectionFingerprint(server), false)) {
                disconnect(c)
                return
            }
            if (!status.value.enabled) status.value = RfidStatus(true, WAITING)
            runCatching {
                    ContextCompat.startForegroundService(c, Intent(c, RfidService::class.java))
                }
                .onFailure {
                    status.value =
                        RfidStatus(true, "Đã bật ghi ngủ trên máy chủ. Mở lại app để kết nối nhạc.")
                }
        }

        fun disconnect(c: Context) {
            status.value.sessionId?.let { MusicService.stopForSleep(it) }
            status.value = RfidStatus()
            c.stopService(Intent(c, RfidService::class.java))
        }
    }

    override fun onBind(intent: Intent?) = null

    private fun notification(message: String): Notification {
        val open =
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_sleep_notification)
            .setContentTitle("Thẻ ngủ RC522")
            .setContentText(message)
            .setContentIntent(
                PendingIntent.getActivity(this, 622, open, PendingIntent.FLAG_IMMUTABLE)
            )
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Thẻ ngủ RC522", NotificationManager.IMPORTANCE_LOW)
        )
        startForeground(622, notification(status.value.message.ifBlank { WAITING }))
        val server = LocalStore(this).use { it.connection() }
        if (server.demo || !prefs(this).getBoolean(connectionFingerprint(server), false)) {
            disconnect(this)
            return START_NOT_STICKY
        }
        if (server != connection || monitor?.isActive != true) {
            monitor?.cancel()
            connection = server
            monitor = scope.launch { watch(server) }
        }
        return START_STICKY
    }

    private suspend fun watch(server: Connection) {
        val api = Api(server)
        while (currentCoroutineContext().isActive) {
            var pollDelay = 500L
            val next =
                try {
                    val data = withContext(Dispatchers.IO) { JSONObject(api.request("/rfid")) }
                    if (!data.getBoolean("enabled")) {
                        configure(this, server, false)
                        return
                    }
                    val id = if (data.isNull("sessionId")) null else data.getString("sessionId")
                    val present = if (data.isNull("present")) null else data.getBoolean("present")
                    val reading = cardReading(present, id, status.value.sessionId)
                    RfidStatus(true, reading.message, reading.sessionId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (e is ApiException && e.status == 401) {
                        disconnect(this)
                        return
                    }
                    pollDelay = 1200L
                    status.value.copy(message = "Đang kết nối lại máy chủ")
                }
            val previous = status.value
            if (previous != next) {
                status.value = next
                // Cung mot the co the duoc doc nhieu lan. Chi doi nhac khi id phien thay doi.
                if (previous.sessionId != next.sessionId) {
                    previous.sessionId?.let { MusicService.stopForSleep(it) }
                    next.sessionId?.let { MusicService.playForSleep(this, it) }
                }
                getSystemService(NotificationManager::class.java)
                    .notify(622, notification(next.message))
            }
            delay(pollDelay)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
