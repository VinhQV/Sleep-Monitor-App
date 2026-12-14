package com.example.sleepmonitor

import android.app.NotificationManager
import android.content.Intent
import android.os.SystemClock
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sleepmonitor.reminders.SleepReminders
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderDeliveryTest {
    @get:Rule val ui = createEmptyComposeRule()

    private fun waitForTab(label: String) {
        ui.waitUntil(10_000) {
            ui.onAllNodes(hasText(label) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun previewPostsSilentNotificationAndDeepLink() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.getSystemService(NotificationManager::class.java)
        fun preview() = manager.activeNotifications.firstOrNull { it.id == 710 }?.notification

        // Mo truc tiep tab Ghi ngu khi Activity chua ton tai, sau do bam thong bao ve Tong quan.
        val intent =
            Intent(context, MainActivity::class.java).putExtra("reminderDestination", "sleep")
        ActivityScenario.launch<MainActivity>(intent).use {
            waitForTab("Ghi ngủ")
            manager.cancel(710)
            try {
                SleepReminders.notify(context, "bed", true)
                // Android dang thong bao bat dong bo. Doi dung id thay vi doc ngay sau notify().
                val deadline = SystemClock.elapsedRealtime() + 5_000
                var notification = preview()
                while (notification == null && SystemClock.elapsedRealtime() < deadline) {
                    SystemClock.sleep(50)
                    notification = preview()
                }
                val reminder = requireNotNull(notification) { "Chua nhan duoc thong bao nhac ngu" }
                assertNotNull(reminder.contentIntent)
                assertEquals(
                    NotificationManager.IMPORTANCE_LOW,
                    manager.getNotificationChannel(reminder.channelId).importance,
                )
                reminder.contentIntent.send()
                waitForTab("Tổng quan")
            } finally {
                manager.cancel(710)
            }
        }
    }
}
