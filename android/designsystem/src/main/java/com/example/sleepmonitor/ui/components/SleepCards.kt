package com.example.sleepmonitor.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.theme.*

// Hien thong tin mot phien tren trang chu va trong lich su.
@Composable
fun SleepSummaryCard(s: SleepSession?, label: String = "GIẤC NGỦ GẦN NHẤT") {
    AuroraPanel {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            Icon(Icons.Outlined.NightsStay, null, Modifier.size(17.dp), tint = Purple)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (s == null) {
                    Text(
                        "Một giấc ngủ\nđáng để chăm sóc",
                        fontSize = 25.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SmallLabel("Bắt đầu nhật ký của bạn hôm nay")
                } else {
                    Text(
                        elapsedText(s.durationMillis),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-1).sp,
                    )
                    StatusPill(qualities[s.quality], if (s.quality >= 4) Teal else Purple)
                    SmallLabel(dateText(s.end ?: s.start))
                }
            }
            MoonOrb(Modifier.size(100.dp), (s?.durationMinutes ?: 0) / 480f)
        }
        s?.end?.let { end ->
            HorizontalDivider(color = Border)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TimeMetric(Icons.Outlined.Bedtime, "Đi ngủ", clockText(s.start))
                TimeMetric(Icons.Outlined.WbSunny, "Thức dậy", clockText(end), Amber)
            }
        }
    }
}

@Composable
private fun TimeMetric(icon: ImageVector, label: String, value: String, color: Color = Purple) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = color)
        Column {
            SmallLabel(label)
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun SleepHistoryItem(s: SleepSession, onClick: () -> Unit) {
    Panel(Modifier.clickable(onClick = onClick)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconTile(Icons.Outlined.Bedtime, if (s.end == null) Amber else Purple)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(dateText(s.end ?: s.start), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                SmallLabel("${clockText(s.start)} → ${s.end?.let { clockText(it) } ?: "…"}")
            }
            Text(
                if (s.end == null) "Đang ngủ" else elapsedText(s.durationMillis),
                color = Purple,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
            )
            Icon(Icons.Outlined.ChevronRight, null, tint = Muted, modifier = Modifier.size(16.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                qualities[s.quality],
                fontSize = 11.sp,
                color = if (s.quality >= 4) Teal else Muted,
            )
            if (s.dirty) Text("Chờ đồng bộ", fontSize = 11.sp, color = Amber)
        }
        if (s.notes.isNotBlank())
            Text(
                s.notes,
                fontSize = 12.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
    }
}
