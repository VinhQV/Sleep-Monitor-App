package com.example.sleepmonitor

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.audio.musicPrefs
import com.example.sleepmonitor.audio.tracks
import com.example.sleepmonitor.data.LocalStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Chay tren may ao rieng, bam nut tren man hinh va mo lai SQLite de kiem tra. */
class DiaryFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun wakeStopsMusicEvenAfterChangingTrack() {
        ui.withDemoDiary { vm ->
            val context = ui.activity.applicationContext
            val last = context.tracks()[1].uri
            context.musicPrefs().edit().putString("last", last).apply()
            ui.runOnUiThread { vm.startSleep() }
            try {
                ui.waitUntil(5000) {
                    val state = MusicService.playback.value
                    state.playing && state.uri == last
                }
                ui.runOnUiThread { MusicService.step(context, 1) }
                ui.waitUntil(5000) {
                    val state = MusicService.playback.value
                    state.playing && state.uri == context.tracks()[2].uri
                }
            } finally {
                ui.runOnUiThread { vm.wakeUp() }
            }
            ui.waitUntil(10000) {
                vm.state.value.ratingId != null && !MusicService.playback.value.playing
            }
        }
    }

    @Test
    fun recordWakeRateEditDeleteAndReopen() {
        ui.withDemoDiary { vm ->
            val context = ui.activity.applicationContext
            val id = ui.recordAndRate(vm)
            fun readBack() =
                LocalStore(context).use { db -> db.sessions(true).single { it.id == id } }
            val rated = readBack()
            assertNotNull(rated.end)
            assertEquals(5, rated.quality)
            val end = rated.end!!
            vm.saveManual(id, end - 3_600_000L, end, 4, "test", true, 2)
            ui.waitUntil(10000) {
                vm.state.value.sessions.any { it.id == id && it.awakenings == 2 }
            }
            assertEquals(60L, readBack().durationMinutes)
            assertEquals("test", readBack().notes)
            vm.deleteSession(id)
            ui.waitUntil(10000) { vm.state.value.sessions.any { it.id == id && it.deleted } }
            assertTrue(readBack().deleted)
        }
    }
}
