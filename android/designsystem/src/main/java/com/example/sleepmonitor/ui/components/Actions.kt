package com.example.sleepmonitor.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.sleepmonitor.domain.*
import com.example.sleepmonitor.ui.theme.*

// Chuyen thao tac bam nut hoac chon muc danh gia thanh su kien cho man hinh.
@Composable
fun PrimaryAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            if (pressed) .975f else 1f,
            tween(if (LocalMotionEnabled.current) 120 else 0),
            label = "button-press",
        )
    val phase = ambientPhase(10000)
    val shape = RoundedCornerShape(10.dp)
    val dark = LocalDarkTheme.current
    Button(
        onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = shape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = Color.White,
                disabledContainerColor = CardRaised,
            ),
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 54.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    if (enabled) 12.dp else 0.dp,
                    shape,
                    ambientColor = Purple.copy(alpha = .24f),
                    spotColor = Purple.copy(alpha = .24f),
                )
                .background(
                    if (enabled)
                        Brush.horizontalGradient(
                            if (dark)
                                listOf(Color(0xFF8755DC), Color(0xFF6766D7), Color(0xFF4E7CA8))
                            else listOf(Color(0xFF287FB4), Color(0xFF3D9CC6), Color(0xFF6CB8D0))
                        )
                    else Brush.linearGradient(listOf(CardRaised, CardRaised)),
                    shape,
                )
                .clip(shape)
                .border(1.dp, Color.White.copy(alpha = if (enabled) .20f else .04f), shape)
                .drawWithContent {
                    drawContent()
                    if (enabled) {
                        val x = (kotlin.math.sin(phase.value) + 1f) * .5f * size.width
                        drawRect(
                            Brush.linearGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = .07f),
                                    Color.Transparent,
                                ),
                                Offset(x - size.width * .4f, 0f),
                                Offset(x + size.width * .2f, size.height),
                            )
                        )
                    }
                },
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
        }
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun QualitySelector(selected: Int, onSelect: (Int) -> Unit) {
    val icons =
        listOf(
            Icons.Outlined.SentimentVeryDissatisfied,
            Icons.Outlined.SentimentDissatisfied,
            Icons.Outlined.SentimentNeutral,
            Icons.Outlined.SentimentSatisfied,
            Icons.Outlined.SentimentVerySatisfied,
        )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..5).forEach { i ->
            val chosen = selected == i
            val scale by
                animateFloatAsState(
                    if (chosen) 1.04f else 1f,
                    if (LocalMotionEnabled.current) spring(dampingRatio = .65f, stiffness = 450f)
                    else snap(),
                    label = "feeling-pop",
                )
            val color by
                androidx.compose.animation.animateColorAsState(
                    if (chosen) Purple else Muted,
                    tween(if (LocalMotionEnabled.current) 180 else 0),
                    label = "quality",
                )
            Column(
                Modifier.weight(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (chosen) Lavender else Card)
                    .border(
                        1.dp,
                        if (chosen) Purple.copy(alpha = .6f) else Border,
                        RoundedCornerShape(8.dp),
                    )
                    .selectable(
                        selected = chosen,
                        role = Role.RadioButton,
                        onClick = { onSelect(i) },
                    )
                    .padding(vertical = 12.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(icons[i - 1], null, Modifier.size(25.dp), tint = color)
                Text(
                    qualities[i],
                    color = color,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    minLines = 2,
                    maxLines = 2,
                )
            }
        }
    }
}
