package com.example.sleepmonitor

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.viewmodel.AppState
import com.example.sleepmonitor.viewmodel.assistantContext
import java.io.File
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        File(ui.activity.filesDir, "$name.png").outputStream().use {
            ui.onRoot()
                .captureToImage()
                .asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    // Cong tac ca nhan hoa nam trong Cai dat va duoc dung chung voi phan bao cao.
    private fun personalize(enabled: Boolean) {
        ui.onNodeWithContentDescription("Cài đặt").performClick()
        val toggle = isToggleable() and hasAnySibling(hasText("Cá nhân hóa từ nhật ký"))
        val desired = if (enabled) isOn() else isOff()
        ui.onNode(toggle).performScrollTo()
        if (ui.onAllNodes(toggle and desired).fetchSemanticsNodes().isEmpty()) {
            ui.onNode(toggle).performClick()
        }
        ui.onNode(toggle).assert(desired)
        ui.onNodeWithContentDescription("Quay lại").performClick()
    }

    private fun send(text: String) {
        ui.onNode(hasSetTextAction()).performTextInput(text)
        val submit = hasContentDescription("Gửi câu hỏi") and isEnabled()
        ui.waitUntil(15_000) { ui.onAllNodes(submit).fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(submit).performClick()
    }

    private fun waitForText(text: String) {
        ui.waitUntil(15_000) {
            ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun realHttpChatOptInRetryCancellationAndClear() {
        // Chi chay voi du lieu thu nghiem va backend/test/android-fixture.js tren may phat trien.
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("isolated") == "true")
        personalize(false)
        ui.onNodeWithContentDescription("Mở Sleep AI").performClick()
        shot("08-assistant-welcome")
        send("Giúp tôi ngủ tốt hơn")
        waitForText("Không có dữ liệu nhật ký.")

        ui.onNodeWithContentDescription("Quay lại").performClick()
        personalize(true)
        ui.onNodeWithContentDescription("Mở Sleep AI").performClick()
        send("Nhìn lại giấc ngủ 7 ngày qua")
        waitForText("Có tóm tắt được cho phép.")
        shot("09-assistant-http-test")

        send("TEST_ERROR")
        waitForText("Thử lại")
        ui.onNodeWithText("Thử lại").performScrollTo().performClick()
        waitForText("Thử lại")

        send("TEST_CANCEL")
        ui.waitUntil(5000) {
            ui.onAllNodesWithContentDescription("Dừng trả lời").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithContentDescription("Dừng trả lời").performClick()
        waitForText("Đã dừng trả lời.")
        ui.onNodeWithContentDescription("Xóa hội thoại").performClick()
        ui.onNodeWithText("Xóa", useUnmergedTree = true).performClick()
        ui.onNodeWithText("Gợi ý thói quen thư giãn trước khi ngủ").assertExists()
        ui.onNodeWithContentDescription("Xóa hội thoại").assertDoesNotExist()
        ui.onNodeWithContentDescription("Quay lại").performClick()
        personalize(false)
    }

    @Test
    fun contextContainsOnlySevenDaysAndNeverPrivateNotesOrDeletedSessions() {
        val now = System.currentTimeMillis()
        val state =
            AppState(
                sessions =
                    listOf(
                        SleepSession("private-id", now - 3600000, now, 4, "PRIVATE SECRET"),
                        SleepSession("deleted", now - 3600000, now, 3, deleted = true),
                        SleepSession("old", now - 20 * 86400000, now - 19 * 86400000, 1),
                    ),
                environment =
                    Environment(
                        current = SensorSample("private-sensor", now, 25.0, 60.0, 20.0, "device")
                    ),
            )
        val json = assistantContext(state)
        val raw = json.toString()
        Assert.assertFalse(raw.contains("PRIVATE"))
        Assert.assertFalse(raw.contains("private-id"))
        Assert.assertFalse(raw.contains("private-sensor"))
        Assert.assertEquals(1, json.getJSONArray("days").length())
        Assert.assertEquals(60, json.getJSONArray("days").getJSONObject(0).getInt("minutes"))
        Assert.assertEquals("demo", json.getString("source"))
    }
}
