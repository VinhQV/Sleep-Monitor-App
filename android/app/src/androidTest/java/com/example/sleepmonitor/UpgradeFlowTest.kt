package com.example.sleepmonitor

import android.app.AlarmManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sleepmonitor.alarm.*
import com.example.sleepmonitor.audio.*
import com.example.sleepmonitor.data.*
import com.example.sleepmonitor.domain.*
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpgradeFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun libraryAndAlarmEditor() {
        ui.onNodeWithText("Nhạc thư giãn").performScrollTo().performClick()
        ui.onNodeWithText("Mưa đêm").performScrollTo().performClick()
        ui.waitUntil(15000) { MusicService.playback.value.playing }
        ui.onNodeWithContentDescription("Tạm dừng").performScrollTo().performClick()
        ui.waitUntil(8000) { !MusicService.playback.value.playing }
        ui.onNodeWithContentDescription("Bài tiếp").performScrollTo().performClick()
        ui.waitUntil(8000) { MusicService.playback.value.playing }
        ui.onNodeWithContentDescription("Quay lại").performClick()
        ui.onNodeWithContentDescription("Dừng phát").performClick()
        ui.onNodeWithText("Báo thức").performScrollTo().performClick()
        ui.onNodeWithText("THÊM BÁO THỨC").performScrollTo().performClick()
        ui.onNodeWithText("T2").performClick()
        ui.onNodeWithText("Cả hai").performScrollTo().performClick()
        ui.onNodeWithText("Hủy").performClick()
    }

    @Test
    fun monthlyDashboardWithRealControls() {
        ui.withDemoDiary {
            ui.onNode(hasText("Thống kê") and isSelectable()).performClick()
            ui.onNodeWithText("Theo tháng").performClick().assertIsSelected()
            ui.onNodeWithText("Theo năm").performClick()
            ui.onNodeWithText("Thời lượng ngủ").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("Môi trường trong lúc ngủ").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("Khoảng ngủ theo phiên").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("Cảm nhận khi thức dậy").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("Môi trường và điểm giấc ngủ").performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("Lịch thời lượng ngủ").performScrollTo().assertIsDisplayed()
            // Cuon ca hang bo loc vao tam nhin truoc khi mo cua so chon ngay.
            ui.onNodeWithText("Theo tuần").performScrollTo()
            ui.onNodeWithText("Tùy chọn").performScrollTo().assertIsDisplayed().performClick()
            ui.waitUntil(10000) {
                ui.onAllNodesWithText("Áp dụng").fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText("Áp dụng").assertIsEnabled().performClick()
            ui.onNodeWithText("Tùy chọn").assertIsSelected()
        }
    }

    @Test
    fun exactPlaybackAndSimultaneousAlarmsWhileScreenIsOff() {
        val context = ui.activity.applicationContext
        val args = InstrumentationRegistry.getArguments()
        Assume.assumeTrue("Requires an isolated emulator", args.getString("isolated") == "true")
        Assert.assertTrue(context.canSchedule())
        Assert.assertEquals(MusicPlan(), context.plan())
        Assert.assertTrue(Alarms.load(context).isEmpty())
        val shell = InstrumentationRegistry.getInstrumentation().uiAutomation
        val now = System.currentTimeMillis()
        val target = now + 18000
        val group = listOf("test-a", "test-b").map { WakeAlarm(it, 360, 0, "", PHONE, target) }
        try {
            ui.runOnIdle {
                savePlan(context, MusicPlan(now + 5500, now + 60000, context.tracks().first().uri))
                Alarms.save(context, group)
                Alarms.restore(context)
                Assert.assertEquals(
                    target,
                    context.getSystemService(AlarmManager::class.java).nextAlarmClock.triggerTime,
                )
            }
            shell.executeShellCommand("input keyevent KEYCODE_SLEEP").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
            ui.waitUntil(16000) { MusicService.playback.value.playing }
            Assert.assertFalse(
                context.getSystemService(android.os.PowerManager::class.java).isInteractive
            )
            ui.waitUntil(24000) { WakeService.ringing.value.size == 2 }
            Assert.assertFalse(MusicService.playback.value.playing)
            ui.runOnUiThread { WakeService.resolve(context, 5) }
            Assert.assertTrue(Alarms.load(context).all { it.at > target && it.snoozed })
        } finally {
            shell.executeShellCommand("input keyevent KEYCODE_WAKEUP").close()
            ui.runOnUiThread {
                Alarms.save(context, emptyList())
                WakeService.refresh(context)
                MusicService.stop()
                savePlan(context, MusicPlan())
            }
        }
    }
}
