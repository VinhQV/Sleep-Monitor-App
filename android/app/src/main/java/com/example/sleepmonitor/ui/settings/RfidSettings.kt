package com.example.sleepmonitor.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.sleepmonitor.audio.MusicService
import com.example.sleepmonitor.audio.RfidService
import com.example.sleepmonitor.ui.components.*

// Tuy chon bat the gan voi ket noi cua phong hien tai.
@Composable
fun RfidSettings(demo: Boolean, saving: Boolean, configure: (Boolean) -> Unit) {
    val reader by RfidService.status.collectAsState()
    val music by MusicService.playback.collectAsState()
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { SectionTitle("Thẻ ngủ RC522") }
            Switch(reader.enabled, configure, enabled = !demo && !saving)
        }
        SmallLabel(
            "Đặt thẻ để ghi ngủ và phát bài nghe gần nhất. Nhấc thẻ để thức dậy và tắt nhạc."
        )
        when {
            demo -> SmallLabel("Chọn kết nối thiết bị thật để dùng thẻ.")
            saving -> LinearProgressIndicator(Modifier.fillMaxWidth())
            reader.enabled -> {
                Text(reader.message)
                if (reader.sessionId != null && music.error.isNotEmpty()) SmallLabel(music.error)
            }
        }
    }
}
