package com.example.sleepmonitor.alarm

import android.app.*
import android.content.*
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.sleepmonitor.MainActivity
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.audio.musicPrefs
import com.example.sleepmonitor.data.*
import java.time.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// Lap lich phat nhac, tat nhac va danh thuc bang AlarmManager cua Android.
const val PHONE = 0
const val BOARD = 1
const val BOTH = 2
private const val WAKE = "wake"
private const val PLAY = "play"
private const val STOP = "stop"

fun Context.canSchedule() =
    Build.VERSION.SDK_INT < 31 ||
        getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun schedule(c: Context, action: String, time: Long) {
    val manager = c.getSystemService(AlarmManager::class.java)
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    val pending =
        PendingIntent.getBroadcast(
            c,
            0,
            Intent(c, ScheduleReceiver::class.java).setAction(action),
            flags,
        )
    manager.cancel(pending)
    if (time <= 0 || !c.canSchedule()) return
    try {
        if (action == WAKE) {
            val open =
                Intent(c, MainActivity::class.java)
                    .putExtra("reminderDestination", "alarms")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val show = PendingIntent.getActivity(c, 411, open, flags)
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(time, show), pending)
        } else manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
    } catch (_: SecurityException) {
        // Nguoi dung co the thu hoi quyen giua luc kiem tra va luc dat hen gio.
    }
}

fun Context.plan() =
    musicPrefs().let {
        MusicPlan(
            it.getLong("start", 0),
            it.getLong("stop", 0),
            it.getString("track", "").orEmpty(),
        )
    }

fun savePlan(c: Context, plan: MusicPlan) {
    c.musicPrefs()
        .edit()
        .putLong("start", plan.start)
        .putLong("stop", plan.stop)
        .putString("track", plan.uri)
        .apply()
    schedule(c, PLAY, plan.start)
    schedule(c, STOP, plan.stop)
    MusicService.options()
}

data class BoardStatus(
    val message: String = "Chưa có xác nhận từ XIAO",
    val active: Set<String> = emptySet(),
)

object Alarms {
    val rows = MutableStateFlow<List<WakeAlarm>>(emptyList())
    val status = MutableStateFlow(BoardStatus())
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()
    @Volatile private var lastQueuedRevision = -1L

    private fun prefs(c: Context) =
        c.getSharedPreferences("alarms" + RoomAccount.scope(c), Context.MODE_PRIVATE)

    fun load(c: Context): List<WakeAlarm> {
        return JSONArray(prefs(c).getString("rows", "[]")).mapObjects {
            WakeAlarm(
                it.getString("id"),
                it.getInt("minute"),
                it.getInt("days"),
                it.getString("tone"),
                it.getInt("target"),
                it.getLong("at"),
                it.optBoolean("snoozed"),
            )
        }
    }

    fun restore(c: Context, resetClock: Boolean = false) {
        val now = System.currentTimeMillis()
        val stored = load(c)
        val updated =
            stored.map {
                when {
                    it.at == 0L -> it
                    resetClock && !it.snoozed -> it.copy(at = nextTime(it.minute, now, it.days))
                    it.at < now - 600000L -> it.afterRing(now, 0)
                    else -> it
                }
            }
        if (updated != stored || resetClock) save(c, updated)
        else {
            rows.value = stored
            reschedule(c)
        }
        savePlan(c, c.plan().restore(now))
    }

    fun reschedule(c: Context) {
        val first =
            rows.value
                .filter { it.at > 0 && it !in WakeService.ringing.value }
                .minOfOrNull { it.at }
        schedule(c, WAKE, first ?: 0L)
    }

    fun save(c: Context, alarms: List<WakeAlarm>) {
        val previous = load(c)
        val array = JSONArray()
        for (a in alarms) {
            array.put(
                JSONObject()
                    .put("id", a.id)
                    .put("minute", a.minute)
                    .put("days", a.days)
                    .put("tone", a.tone)
                    .put("target", a.target)
                    .put("at", a.at)
                    .put("snoozed", a.snoozed)
            )
        }
        val prefs = prefs(c)
        val editor = prefs.edit().putString("rows", array.toString())
        val board = (previous + alarms).any { it.target != PHONE }
        if (board) {
            if (!prefs.contains("client")) editor.putString("client", UUID.randomUUID().toString())
            editor.putLong("revision", prefs.getLong("revision", 0) + 1)
            status.value = BoardStatus("Đang chờ XIAO xác nhận…")
        }
        editor.apply()
        rows.value = alarms
        reschedule(c)
        if (board) sync(c.applicationContext)
    }

    fun sync(c: Context) {
        if (!prefs(c).contains("client")) return
        worker.launch {
            if (!syncLock.isLocked) synchronize(c.applicationContext)
            else {
                // Neu lich doi trong khi gui, gui tiep phien ban moi nhat sau khi hoan tat.
                if (lastQueuedRevision != prefs(c).getLong("revision", 0)) {
                    lastQueuedRevision = prefs(c).getLong("revision", 0)
                    synchronize(c.applicationContext)
                }
            }
        }
    }

    suspend fun synchronize(c: Context) =
        syncLock.withLock {
            val storage = prefs(c)
            val client = storage.getString("client", null) ?: return@withLock
            val revision = storage.getLong("revision", 0)
            val connection = LocalStore(c).use { it.connection() }
            if (connection.demo) {
                status.value = BoardStatus("Chế độ trải nghiệm · Chỉ báo trên điện thoại")
                return@withLock
            }
            val outgoing = JSONArray()
            for (alarm in load(c).filter { it.target != PHONE && it.at > 0 }) {
                val offset =
                    Instant.ofEpochMilli(alarm.at)
                        .atZone(ZoneId.systemDefault())
                        .offset
                        .totalSeconds / 60
                outgoing.put(
                    JSONObject()
                        .put("id", alarm.id)
                        .put("at", alarm.at)
                        .put("minute", alarm.minute)
                        .put("days", alarm.days)
                        .put("offset", offset)
                )
            }
            try {
                val body =
                    JSONObject()
                        .put("client", client)
                        .put("revision", revision)
                        .put("alarms", outgoing)
                val reply = JSONObject(Api(connection).request("/alarms", "POST", body))
                withContext(Dispatchers.Main) {
                    if (prefs(c) != storage || revision != storage.getLong("revision", 0))
                        return@withContext
                    val events =
                        reply
                            .getJSONArray("events")
                            .mapObjects { it }
                            .associateBy { it.getString("id") }
                    val updated =
                        rows.value.map { a ->
                            val event = events[a.id]
                            if (event == null || a.at != event.getLong("at")) a
                            else {
                                val until = event.getLong("until")
                                if (until > System.currentTimeMillis())
                                    a.copy(at = until, snoozed = true)
                                else a.afterRing(System.currentTimeMillis(), 0)
                            }
                        }
                    if (updated != rows.value) {
                        save(c, updated)
                        WakeService.refresh(c)
                    } else {
                        val message =
                            when {
                                !reply.getBoolean("online") ->
                                    "XIAO ngoại tuyến · Điện thoại dự phòng"
                                !reply.getBoolean("synced") -> "Đã gửi máy chủ · Chờ XIAO lưu lịch"
                                else -> "XIAO đã xác nhận lịch"
                            }
                        val ids = reply.getJSONArray("active")
                        status.value =
                            BoardStatus(
                                message,
                                (0 until ids.length()).map { ids.getString(it) }.toSet(),
                            )
                    }
                }
            } catch (e: Exception) {
                status.value =
                    BoardStatus(
                        if (e is ApiException) e.message.orEmpty()
                        else "Mất kết nối · Báo trên điện thoại"
                    )
            }
        }
}

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        val plan = c.plan()
        when (intent.action) {
            PLAY ->
                if (plan.start in 1..now) {
                    savePlan(c, plan.copy(start = 0).restore(now))
                    if (plan.stop == 0L || plan.stop > now) MusicService.play(c, plan.uri)
                }
            STOP ->
                if (plan.stop in 1..now) {
                    savePlan(c, MusicPlan())
                    MusicService.stop()
                }
            WAKE -> {
                Alarms.rows.value = Alarms.load(c)
                if (Alarms.rows.value.any { it.at in 1..now }) {
                    ContextCompat.startForegroundService(c, Intent(c, WakeService::class.java))
                } else Alarms.reschedule(c)
            }
            else ->
                Alarms.restore(
                    c,
                    intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
                        intent.action == Intent.ACTION_TIME_CHANGED,
                )
        }
    }
}
