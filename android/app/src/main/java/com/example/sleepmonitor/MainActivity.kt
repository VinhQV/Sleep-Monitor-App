package com.example.sleepmonitor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sleepmonitor.alarm.Alarms
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.audio.RfidService
import com.example.sleepmonitor.data.JizyNetwork
import com.example.sleepmonitor.data.RoomAccount
import com.example.sleepmonitor.reminders.SleepReminders
import com.example.sleepmonitor.ui.admin.AdminConsole
import com.example.sleepmonitor.ui.settings.RoomLogin
import com.example.sleepmonitor.ui.theme.SleepTheme
import com.example.sleepmonitor.viewmodel.ChatViewModel
import com.example.sleepmonitor.viewmodel.SleepViewModel

/** Diem vao cua app. Chon man dang nhap, quan tri hoac giao dien theo doi giac ngu. */
class MainActivity : ComponentActivity() {
    private var initialAccount: String? = null
    private var switching = false
    private val accountChanged =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            if (!switching && RoomAccount.id(this) != initialAccount) {
                switching = true
                MusicService.stopForSleep()
                RfidService.disconnect(this)
                getSystemService(android.app.NotificationManager::class.java).cancelAll()
                finish()
                startActivity(Intent(this, MainActivity::class.java))
            }
        }

    override fun onDestroy() {
        if (JizyNetwork.enabled)
            RoomAccount.prefs(this).unregisterOnSharedPreferenceChangeListener(accountChanged)
        super.onDestroy()
    }

    private val vm: SleepViewModel by viewModels()
    private val chat: ChatViewModel by viewModels()
    private val reminderTarget = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        reminderTarget.value = intent.getStringExtra("reminderDestination")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (JizyNetwork.enabled) {
            RoomAccount.upgrade(this)
            initialAccount = RoomAccount.id(this)
            RoomAccount.prefs(this).registerOnSharedPreferenceChangeListener(accountChanged)
        }
        if (
            JizyNetwork.requiresSsid && !getPreferences(MODE_PRIVATE).getBoolean("askedWifi", false)
        ) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("askedWifi", true).apply()
            requestPermissions(
                arrayOf(
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                ),
                42,
            )
        }
        Alarms.restore(this)
        reminderTarget.value = intent.getStringExtra("reminderDestination")
        SleepReminders.schedule(this)
        setContent {
            if (JizyNetwork.enabled && initialAccount == null) {
                SleepTheme { RoomLogin() }
                return@setContent
            }
            if (JizyNetwork.enabled && RoomAccount.admin(this)) {
                SleepTheme { AdminConsole(RoomAccount.connection(this)) }
                return@setContent
            }
            val state by vm.state.collectAsStateWithLifecycle()
            SleepTheme(state.motionEnabled, state.appearanceMode) {
                SleepApp(vm, chat, reminderTarget.value) { reminderTarget.value = null }
            }
        }
    }
}
