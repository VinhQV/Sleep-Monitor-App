package com.example.sleepmonitor.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.sleepmonitor.MainActivity
import com.example.sleepmonitor.R
import com.example.sleepmonitor.alarm.*
import kotlinx.coroutines.flow.MutableStateFlow

/** Phat nhac nen cho trinh phat, lich hen gio va phien ngu (nut bam hoac the RFID). */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MusicService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private val handler = Handler(Looper.getMainLooper())
    private var started = 0L

    companion object {
        val playback = MutableStateFlow(Playback())
        private var instance: MusicService? = null

        private var sleepSessionId: String? = null

        // Chon bai gan nhat. Neu chua nghe bai nao, dung bai dau tien cua thu vien.
        fun playForSleep(context: Context, id: String) {
            val last = context.musicPrefs().getString("last", null)
            val tracks = context.tracks()
            val track = tracks.firstOrNull { it.uri == last } ?: tracks.first()
            requestPlayback(context, track.uri, id)
        }

        fun stopForSleep(id: String? = sleepSessionId) {
            if (id != null && id == sleepSessionId) stop()
        }

        // Doi bai hoac phat tiep van thuoc phien dang ngu cho den khi dung nhac.
        fun play(context: Context, uri: String) = requestPlayback(context, uri, sleepSessionId)

        private fun requestPlayback(context: Context, uri: String, sleepId: String?) {
            if (WakeService.ringing.value.isNotEmpty()) {
                playback.value =
                    playback.value.copy(error = "Hãy tắt báo thức trước khi phát nhạc.")
                return
            }
            val request =
                Intent(context, MusicService::class.java).setAction("play").putExtra("track", uri)
            request.putExtra("sleepId", sleepId)
            runCatching { ContextCompat.startForegroundService(context, request) }
                .onSuccess { sleepSessionId = sleepId }
                .onFailure {
                    playback.value =
                        Playback(error = "Android chưa cho phép phát nền. Hãy mở lại trình phát.")
                }
        }

        fun pause() {
            instance?.player?.pause()
        }

        fun stop() {
            sleepSessionId = null
            instance?.apply {
                player.pause()
                player.stop()
                player.clearMediaItems()
                stopSelf()
            }
            playback.value = Playback()
        }

        fun options() {
            instance?.applyOptions()
        }

        fun step(context: Context, delta: Int) {
            val list = context.tracks()
            val index = list.indexOfFirst { it.uri == playback.value.uri }.coerceAtLeast(0)
            play(context, list[Math.floorMod(index + delta, list.size)].uri)
        }
    }

    private fun applyOptions() {
        player.repeatMode =
            if (musicPrefs().getBoolean("loop", true)) Player.REPEAT_MODE_ONE
            else Player.REPEAT_MODE_ALL
        player.volume =
            musicPrefs().getFloat("gain", .65f) *
                fadeLevel(
                    System.currentTimeMillis(),
                    started,
                    musicPrefs().getLong("stop", 0),
                    immediate = sleepSessionId != null,
                )
    }

    private val tick =
        object : Runnable {
            override fun run() {
                val end = musicPrefs().getLong("stop", 0)
                if (end > 0 && end <= System.currentTimeMillis()) {
                    savePlan(this@MusicService, MusicPlan())
                    stop()
                    return
                }
                applyOptions()
                if (player.playWhenReady) handler.postDelayed(this, 200)
            }
        }

    override fun onCreate() {
        super.onCreate()
        instance = this
        player =
            ExoPlayer.Builder(this).build().apply {
                setAudioAttributes(AudioAttributes.DEFAULT, true)
                setHandleAudioBecomingNoisy(true)
                setWakeMode(C.WAKE_MODE_LOCAL)
                addListener(
                    object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) {
                            if (player.playerError != null) return
                            val uri = player.currentMediaItem?.mediaId.orEmpty()
                            playback.value = Playback(uri, uri.isNotBlank() && player.playWhenReady)
                            if (uri.isNotBlank()) musicPrefs().edit().putString("last", uri).apply()
                        }

                        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                            handler.removeCallbacks(tick)
                            if (playWhenReady) {
                                started = System.currentTimeMillis()
                                handler.post(tick)
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            playback.value =
                                Playback(error = "Không mở được âm thanh. Hãy chọn lại tệp.")
                            stopSelf()
                        }
                    }
                )
            }
        val open =
            Intent(this, MainActivity::class.java)
                .putExtra("reminderDestination", "music")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val action =
            PendingIntent.getActivity(
                this,
                410,
                open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        session = MediaSession.Builder(this, player).setSessionActivity(action).build()
        // Khi lich tu phat nhac, MediaController co the chua ket noi voi phien phat.
        addSession(session)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != "play") return super.onStartCommand(intent, flags, startId)
        if (!player.isPlaying) {
            val channel = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(
                    NotificationChannel(
                        channel,
                        "Nhạc thư giãn",
                        NotificationManager.IMPORTANCE_LOW,
                    )
                )
            val notification =
                Notification.Builder(this, channel)
                    .setContentTitle("Đang mở nhạc thư giãn")
                    .setSmallIcon(R.drawable.ic_sleep_notification)
                    .setContentIntent(session.sessionActivity)
                    .setOnlyAlertOnce(true)
                    .build()
            startForeground(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification)
        }
        // Neu vua bam thuc day trong luc dich vu dang khoi dong, bo yeu cau cu.
        val requestedId = intent.getStringExtra("sleepId")
        if (requestedId != null && requestedId != sleepSessionId) {
            if (!player.playWhenReady) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        val tracks = tracks()
        val uri = intent.getStringExtra("track")
        val index = tracks.indexOfFirst { it.uri == uri }.coerceAtLeast(0)
        started = System.currentTimeMillis()
        applyOptions()
        if (player.currentMediaItem?.mediaId != uri || player.playerError != null) {
            player.setMediaItems(
                tracks.map {
                    MediaItem.Builder()
                        .setMediaId(it.uri)
                        .setUri(it.uri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(it.title)
                                .setArtist("Sleep Monitor")
                                .build()
                        )
                        .build()
                },
                index,
                0,
            )
        }
        player.prepare()
        player.play()
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        session.release()
        player.release()
        instance = null
        if (playback.value.error.isEmpty()) playback.value = Playback()
        super.onDestroy()
    }
}
