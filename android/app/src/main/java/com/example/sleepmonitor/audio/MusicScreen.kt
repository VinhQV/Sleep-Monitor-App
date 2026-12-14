package com.example.sleepmonitor.audio

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.sleepmonitor.alarm.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.components.*
import com.example.sleepmonitor.ui.theme.*
import java.time.*
import org.json.JSONObject

// Trinh phat nho va man hinh thu vien cung quan sat MusicService.playback.
@Composable
fun MiniPlayer(open: () -> Unit) {
    val c = LocalContext.current
    val state by MusicService.playback.collectAsState()
    if (state.uri.isEmpty()) return
    val title = remember(state.uri) { c.tracks().find { it.uri == state.uri }?.title }
    LiquidToolbarSurface(Modifier.padding(horizontal = 18.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = open).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.GraphicEq, null, tint = Teal)
            Text(
                title.orEmpty(),
                Modifier.weight(1f).padding(horizontal = 10.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LiquidIconButton(
                if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                if (state.playing) "Tạm dừng" else "Phát",
                { if (state.playing) MusicService.pause() else MusicService.play(c, state.uri) },
            )
            LiquidIconButton(Icons.Outlined.SkipNext, "Bài tiếp", { MusicService.step(c, 1) })
            LiquidIconButton(Icons.Outlined.Close, "Dừng phát", MusicService::stop)
        }
    }
}

@Composable
fun MusicScreen() {
    val c = LocalContext.current
    val prefs = c.musicPrefs()
    val state by MusicService.playback.collectAsState()
    var tracks by remember { mutableStateOf(c.tracks()) }
    val selected =
        tracks.find { it.uri == state.uri.ifEmpty { prefs.getString("last", "") } }
            ?: tracks.first()
    var gain by remember { mutableFloatStateOf(prefs.getFloat("gain", .65f)) }
    var loop by remember { mutableStateOf(prefs.getBoolean("loop", true)) }
    var favorites by remember {
        mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty().toSet())
    }
    var favoriteOnly by rememberSaveable { mutableStateOf(false) }
    var importError by remember { mutableStateOf(false) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                importError =
                    runCatching {
                            val resolver = c.contentResolver
                            resolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                            val name =
                                resolver
                                    .query(
                                        uri,
                                        arrayOf(OpenableColumns.DISPLAY_NAME),
                                        null,
                                        null,
                                        null,
                                    )
                                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                                    ?: "Nhạc cá nhân"
                            val files =
                                JSONObject(prefs.getString("files", "{}")!!)
                                    .put(uri.toString(), name)
                            prefs.edit().putString("files", files.toString()).apply()
                            tracks = c.tracks()
                            favoriteOnly = false
                            MusicService.play(c, uri.toString())
                        }
                        .isFailure
            }
        }
    Page("Nhạc thư giãn") {
        Panel(color = Lavender) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconTile(Icons.Outlined.Headphones, Purple, 54)
                Column(Modifier.weight(1f)) {
                    SmallLabel(if (state.playing) "ĐANG PHÁT" else "ÂM THANH ĐÃ CHỌN")
                    SectionTitle(selected.title)
                }
                IconToggleButton(
                    loop,
                    {
                        loop = it
                        prefs.edit().putBoolean("loop", it).apply()
                        MusicService.options()
                    },
                ) {
                    Icon(
                        if (loop) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                        "Lặp một bài",
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ MusicService.step(c, -1) }) {
                    Icon(Icons.Outlined.SkipPrevious, "Bài trước")
                }
                FilledIconButton(
                    {
                        if (state.playing) MusicService.pause()
                        else MusicService.play(c, selected.uri)
                    },
                    Modifier.size(62.dp),
                ) {
                    Icon(
                        if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        if (state.playing) "Tạm dừng" else "Phát",
                        Modifier.size(32.dp),
                    )
                }
                IconButton({ MusicService.step(c, 1) }) {
                    Icon(Icons.Outlined.SkipNext, "Bài tiếp")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Outlined.VolumeDown, "Âm lượng")
                Slider(
                    gain,
                    {
                        gain = it
                        prefs.edit().putFloat("gain", it).apply()
                        MusicService.options()
                    },
                    Modifier.weight(1f),
                )
                SmallLabel("${(gain * 100).toInt()}%")
            }
            if (state.error.isNotEmpty()) Text(state.error, color = Rose)
        }
        MusicTimer(selected, tracks)
        LiquidSegmentedControl(
            listOf("Thư viện", "Yêu thích"),
            if (favoriteOnly) 1 else 0,
            { favoriteOnly = it == 1 },
        )
        Panel {
            if (favoriteOnly && favorites.isEmpty())
                SmallLabel("Chạm trái tim bên cạnh bản nhạc để lưu vào đây.")
            tracks
                .filter { !favoriteOnly || it.uri in favorites }
                .forEach { track ->
                    val liked = track.uri in favorites
                    Row(
                        Modifier.fillMaxWidth().clickable { MusicService.play(c, track.uri) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (selected == track) Icons.Outlined.GraphicEq
                            else Icons.Outlined.MusicNote,
                            null,
                            tint = if (selected == track) Teal else Muted,
                        )
                        Text(
                            track.title,
                            Modifier.weight(1f).padding(horizontal = 12.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconToggleButton(
                            liked,
                            {
                                favorites = if (it) favorites + track.uri else favorites - track.uri
                                prefs.edit().putStringSet("favorites", favorites).apply()
                            },
                        ) {
                            Icon(
                                if (liked) Icons.Outlined.Favorite
                                else Icons.Outlined.FavoriteBorder,
                                "Yêu thích",
                                tint = if (liked) Rose else Muted,
                            )
                        }
                    }
                }
            TextButton({ picker.launch(arrayOf("audio/*")) }) {
                Text("＋ Chọn nhạc trên điện thoại")
            }
            if (importError) Text("Không thể lưu quyền đọc. Hãy chọn tệp khác.", color = Rose)
        }
    }
}
