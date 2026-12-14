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
import java.util.Locale

// Hien so do kem don vi. Gia tri thieu duoc phan biet voi so 0.
@Composable
fun SensorTile(
    label: String,
    value: Double?,
    unit: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(color.copy(alpha = .13f), Card.copy(alpha = .86f)))
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(color.copy(alpha = .28f), Border.copy(alpha = .35f))),
                RoundedCornerShape(10.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(19.dp), tint = color)
            Text(unit, color = Muted, fontSize = 10.sp)
        }
        Text(
            if (value == null) "—"
            else
                String.format(
                    Locale.US,
                    if (unit == "lux" || unit == "ADC") "%.0f" else "%.1f",
                    value,
                ),
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(label, color = Muted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
fun SensorCard(label: String, value: Double?, unit: String) {
    Panel {
        SmallLabel(label)
        Text(
            if (value == null) "—" else String.format(Locale.US, "%.1f %s", value, unit),
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
