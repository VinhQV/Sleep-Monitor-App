package com.example.sleepmonitor

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.*
import org.junit.runner.RunWith

/** Chup tung man hinh tren may ao khi di qua cac nut cua ung dung. */
@RunWith(AndroidJUnit4::class)
class VisualReviewTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        ui.waitForIdle()
        android.os.SystemClock.sleep(500)
        File(ui.activity.filesDir, "$name.png").outputStream().use {
            InstrumentationRegistry.getInstrumentation()
                .uiAutomation
                .takeScreenshot()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun reviewAllScreensAndKeyboard() {
        fun tab(label: String) = ui.onNode(hasText(label) and isSelectable()).performClick()
        ui.onNodeWithText("NHẬT KÝ GIẤC NGỦ").assertIsDisplayed()
        shot("01-home")
        ui.onNodeWithText("Phòng ngủ của bạn").performScrollTo()
        shot("01-home-assistant-card")
        ui.onNodeWithText("Phòng ngủ của bạn").performClick()
        ui.onNodeWithText("30 đêm mẫu").assertExists()
        shot("04-environment")
        ui.onNodeWithContentDescription("Quay lại").performClick()
        tab("Thống kê")
        shot("03-statistics")
        tab("Lịch sử")
        shot("02-history")
        tab("Ghi ngủ")
        shot("05-sleep-form")
        ui.onNodeWithContentDescription("Cài đặt").performClick()
        shot("07-settings")
        ui.onNodeWithText("Mở Sleep AI").performScrollTo().performClick()
        ui.onNodeWithText("Gợi ý cho tôi").assertExists()
        shot("08-assistant")
        ui.onNode(hasSetTextAction()).performClick().performTextInput("Tôi muốn ngủ đều giờ hơn")
        ui.onNodeWithContentDescription("Gửi câu hỏi").assertIsDisplayed()
        shot("10-assistant-keyboard")
    }
}
