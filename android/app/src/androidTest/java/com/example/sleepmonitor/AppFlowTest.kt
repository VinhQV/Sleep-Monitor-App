package com.example.sleepmonitor

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import java.io.File
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        val file = File(ui.activity.filesDir, "$name.png")
        file.outputStream().use {
            ui.onRoot()
                .captureToImage()
                .asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun demoSleepCycleHistoryStatisticsAndEnvironment() {
        ui.withDemoDiary { vm ->
            shot("01-home")
            val id = ui.recordAndRate(vm)
            Assert.assertEquals(5, vm.state.value.sessions.single { it.id == id }.quality)
            ui.onNode(hasText("Lịch sử") and isSelectable()).performClick()
            ui.onNodeWithText("+ Ghi giấc ngủ").assertExists()
            shot("02-history")
            ui.onNode(hasText("Thống kê") and isSelectable()).performClick()
            ui.onNodeWithText("Theo tháng").performClick().assertIsSelected()
            ui.onNodeWithText("Trung bình / ngày có ghi nhận").assertExists()
            shot("03-statistics")
            ui.onNode(hasText("Tổng quan") and isSelectable()).performClick()
            ui.onNodeWithText("Phòng ngủ của bạn").performScrollTo().performClick()
            ui.waitUntil(15000) { vm.state.value.environment.current != null }
            ui.onNodeWithText("Dữ liệu mô phỏng").assertExists()
            ui.onNodeWithText("30 đêm mẫu").performClick().assertIsSelected()
            shot("04-environment")
        }
    }

    @Test
    fun sqliteSeparatesDemoAndLiveAndSurvivesReopen() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = LocalStore(ctx)
        val now = System.currentTimeMillis()
        db.put(true, SleepSession("isolation-check", now - 60000, now))
        db.put(false, SleepSession("live-check", now - 60000, now, dirty = true))
        db.close()
        val reopened = LocalStore(ctx)
        Assert.assertFalse(reopened.sessions(false).any { it.id == "isolation-check" })
        Assert.assertFalse(reopened.sessions(true).any { it.id == "live-check" })
        Assert.assertTrue(reopened.sessions(false).first { it.id == "live-check" }.dirty)
        reopened.resetLive()
        reopened.close()
    }

    @Test
    fun manualRecordEditingDeletionAndSettingsValidation() {
        ui.withDemoDiary {
            ui.onNode(hasText("Ghi ngủ") and isSelectable()).performClick()
            val notes = ui.onNodeWithText("Ghi chú thêm")
            notes.performScrollTo().performTextInput("QA manual record")
            shot("05-sleep-form")
            fun saveAndCheck(expected: String) {
                ui.onNodeWithText("LƯU GIẤC NGỦ").performScrollTo().performClick()
                ui.waitUntil(10000) {
                    ui.onAllNodesWithText("Chi tiết giấc ngủ").fetchSemanticsNodes().isNotEmpty()
                }
                ui.onNodeWithText(expected).assertExists()
            }
            saveAndCheck("QA manual record")
            shot("06-detail")
            ui.onNodeWithText("Sửa phiên ngủ").performScrollTo().performClick()
            notes.performScrollTo().performTextReplacement("QA edited record")
            saveAndCheck("QA edited record")
            ui.onNodeWithText("Xóa phiên ngủ").performScrollTo().performClick()
            ui.onNodeWithText("Xóa", useUnmergedTree = true).performClick()
            ui.waitUntil(10000) {
                ui.onAllNodesWithText("Chi tiết giấc ngủ").fetchSemanticsNodes().isEmpty()
            }
            LocalStore(ui.activity).use { db ->
                ui.waitUntil(10000) {
                    db.sessions(true).any { it.notes == "QA edited record" && it.deleted }
                }
            }
            // Chi mo duoc cac o nhap nhiet do khi da mo rong muc nguong.
            ui.onNodeWithContentDescription("Cài đặt").performClick()
            shot("07-settings")
            ui.onNodeWithText("Ngưỡng cảnh báo môi trường").performScrollTo().performClick()
            ui.onNodeWithText("Nhiệt độ thấp (°C)").performScrollTo().performTextClearance()
            ui.onNodeWithText("Lưu ngưỡng").assertIsNotEnabled()
        }
    }

    @Test
    fun emulatorCanReachRealBackendAndSyncOfflineSession() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = LocalStore(ctx)
        val connection = Connection(demo = false)
        val repo = LocalSleepRepository(db, connection)
        val now = System.currentTimeMillis()
        val id = "android-integration-$now"
        repo.saveSleepSession(
            SleepSession(id, now - 8 * 3600000, now - 1000, 4, "Emulator integration test")
        )
        Assert.assertTrue(repo.getSleepSessions().first { it.id == id }.dirty)
        repo.synchronize()
        val saved = repo.getSleepSessions().first { it.id == id }
        Assert.assertFalse(saved.dirty)
        Assert.assertEquals(1, saved.version)
        repo.saveSleepSession(saved.copy(deleted = true))
        repo.synchronize()
        Assert.assertTrue(repo.getSleepSessions().first { it.id == id }.deleted)
        db.close()
    }
}
