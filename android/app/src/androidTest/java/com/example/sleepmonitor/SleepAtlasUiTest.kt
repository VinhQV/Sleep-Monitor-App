package com.example.sleepmonitor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.history.RoomReplay
import com.example.sleepmonitor.ui.stats.SleepAtlasScreen
import com.example.sleepmonitor.ui.theme.SleepTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SleepAtlasUiTest {
    @get:Rule val ui = createComposeRule()

    @Test fun exampleCanBeExploredWithoutAddingDiaryEntries() {
        ui.setContent { SleepTheme(false, AppearanceMode.LIGHT) { SleepAtlasScreen(emptyList(), false) {} } }
        ui.onNodeWithText("0/14 ngày", substring = true).assertExists()
        ui.onNodeWithText("Xem ví dụ").performClick()
        ui.onNodeWithText("13/14 ngày", substring = true).assertExists()
        ui.onNodeWithText("7 ngày trước").performScrollTo().performClick()
        ui.onNodeWithText("Chia sẻ bản so sánh").performScrollTo().assertIsEnabled()
        ui.onNodeWithText("Thử một lịch ngủ").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Nhật ký của tôi").performScrollTo().performClick()
        ui.onNodeWithText("0/14 ngày", substring = true).assertExists()
        ui.onNodeWithText("Chia sẻ bản so sánh").assertDoesNotExist()
    }

    @Test fun replayShowsGapAndAdvancesToActualSample() {
        val night = SleepSession("fixture", 100000L, 3700000L)
        val samples = listOf(SensorSample("a", 100000, 20.0, 44.0, null, "device", 300.0),
            SensorSample("b", 3700000, 23.0, 50.0, null, "device", 400.0))
        ui.setContent { SleepTheme(false, AppearanceMode.DARK) { RoomReplay(night, samples) } }
        ui.onNodeWithText("Mẫu sau ›").performClick()
        ui.onNodeWithText("Mẫu sau ›").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Thời điểm phát lại").performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        ui.onNodeWithText("Không có mẫu trong vòng", substring = true).assertExists()
        ui.onNodeWithText("‹ Mẫu trước").performClick()
        ui.onNodeWithText("‹ Mẫu trước").assertIsNotEnabled()
        ui.onNodeWithText("Không có mẫu trong vòng", substring = true).assertDoesNotExist()
    }
}
