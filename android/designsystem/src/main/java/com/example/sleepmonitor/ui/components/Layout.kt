package com.example.sleepmonitor.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.theme.*

// Cac khoi co ban de dung trang, the noi dung va nhan trang thai.
@Composable
fun Page(title: String, subtitle: String = "", content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Spacer(Modifier.height(2.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Ink)
            if (subtitle.isNotEmpty())
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        content()
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = Card,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiquidGlass(modifier.fillMaxWidth(), corner = 12, tint = color) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = Ink)
}

@Composable
fun SmallLabel(text: String) {
    Text(text, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
}

@Composable
fun Metric(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SmallLabel(label)
        Text(value, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, color = Ink)
    }
}

@Composable
fun StatusPill(text: String, color: Color = Teal, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = .10f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(5.dp).background(color, CircleShape))
        Text(text, fontSize = 10.sp, color = color, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun IconTile(icon: ImageVector, color: Color = Purple, size: Int = 38) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = .12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size((size * .52f).dp), tint = color)
    }
}
