package com.example.sleepmonitor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.data.LocalStore
import com.example.sleepmonitor.domain.Connection
import com.example.sleepmonitor.viewmodel.SleepViewModel
import org.junit.Assume.assumeTrue

// Cac bai test sua nhat ky tren may ao dung du lieu mau. Khoi phuc ket noi sau moi bai.
internal fun AndroidComposeTestRule<*, MainActivity>.withDemoDiary(test: (SleepViewModel) -> Unit) {
    assumeTrue(InstrumentationRegistry.getArguments().getString("isolated") == "true")
    val context = activity.applicationContext
    val vm = runOnUiThread { ViewModelProvider(activity)[SleepViewModel::class.java] }
    val previous = vm.state.value.connection
    try {
        vm.connect(Connection(demo = true))
        waitUntil(25000) { vm.state.value.connection.demo && vm.state.value.sessions.isNotEmpty() }
        test(vm)
    } finally {
        LocalStore(context).use { it.connection(previous) }
    }
}

// Thao tac tren giao dien, tra ve id de doi chieu phien da luu trong SQLite.
internal fun AndroidComposeTestRule<*, MainActivity>.recordAndRate(vm: SleepViewModel): String {
    onNodeWithText("BẮT ĐẦU NGỦ").performScrollTo().performClick()
    waitUntil(10000) { vm.state.value.sessions.any { !it.deleted && it.end == null } }
    waitUntil(5000) { MusicService.playback.value.playing }
    val session = vm.state.value.sessions.single { !it.deleted && it.end == null }
    // Dong ho dang ngu cap nhat moi giay. Tien qua hieu ung doi nut,
    // roi dung dong ho ao de Compose co the nhan thao tac thuc day.
    mainClock.autoAdvance = false
    try {
        mainClock.advanceTimeBy(500)
        onNodeWithText("THỨC DẬY").performScrollTo().performClick()
    } finally {
        mainClock.autoAdvance = true
    }
    waitUntil(10000) {
        vm.state.value.ratingId == session.id && !MusicService.playback.value.playing
    }
    onNode(hasText("Rất tốt") and isSelectable()).performClick()
    onNodeWithText("Lưu đánh giá").performClick()
    waitUntil(10000) { vm.state.value.ratingId == null }

    return session.id
}
