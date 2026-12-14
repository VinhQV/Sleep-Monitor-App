package com.example.sleepmonitor

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.audio.RfidService
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.viewmodel.SleepViewModel
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Gui mau gia lap len backend thu nghiem, kiem tra tu cam bien den nhat ky va nhac. */
class RoomFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun simulatedReaderAndLiveDiaryShareTheSameSession() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("isolated") == "true")
        val vm = ui.runOnUiThread { ViewModelProvider(ui.activity)[SleepViewModel::class.java] }
        val connection = vm.state.value.connection
        check(!connection.demo && connection.url == "http://10.0.2.2:8080")
        val api = Api(connection)
        fun measure(rfid: Boolean) {
            api.request(
                "/device/environment",
                "POST",
                JSONObject()
                    .put("temperature", 24)
                    .put("humidity", 56)
                    .put("lightAdc", 735)
                    .put("rfid", rfid),
            )
        }
        try {
            measure(false)
            val sampleId =
                JSONObject(api.request("/environment")).getJSONObject("current").getString("id")
            ui.runOnUiThread { vm.configureRfid(true) }
            ui.waitUntil(22000) { RfidService.status.value.enabled && !vm.state.value.rfidSaving }
            ui.waitUntil(22000) { vm.state.value.environment.current?.id == sampleId }
            val env = vm.state.value.environment
            assertTrue(env.status.online)
            assertEquals(735.0, env.current?.lightAdc)
            assertEquals(24.0, env.current?.temperature)
            assertEquals(56.0, env.current?.humidity)
            measure(true)
            ui.waitUntil(18000) {
                MusicService.playback.value.playing && RfidService.status.value.sessionId != null
            }
            val id = RfidService.status.value.sessionId!!
            ui.waitUntil(18000) {
                vm.state.value.sessions.any { it.id == id && !it.deleted && it.end == null }
            }
            // Giu nguyen the tren dau doc khong duoc tao them phien.
            measure(true)
            assertEquals(1, vm.state.value.sessions.count { !it.deleted && it.end == null })
            measure(false)
            ui.waitUntil(18000) {
                !MusicService.playback.value.playing && RfidService.status.value.sessionId == null
            }
            ui.waitUntil(18000) {
                vm.state.value.sessions.any { it.id == id && it.end != null } &&
                    vm.state.value.ratingId == id
            }
            LocalStore(ui.activity).use { db ->
                assertNotNull(db.sessions(false).single { it.id == id }.end)
                assertFalse(db.sessions(true).any { it.id == id })
                assertEquals(735.0, JSONObject(db.cache("env")!!).environment().current?.lightAdc)
            }
        } finally {
            measure(false)
            ui.runOnUiThread { vm.configureRfid(false) }
            ui.waitUntil(15000) { !RfidService.status.value.enabled && !vm.state.value.rfidSaving }
        }
    }
}
