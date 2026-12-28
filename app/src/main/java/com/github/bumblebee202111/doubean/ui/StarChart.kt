package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun StarChart(parts: List<Double>) {
    val growth = remember(parts) { Animatable(0f) }
    LaunchedEffect(parts) { growth.animateTo(1f, tween(430)) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().semantics { contentDescription = "评分分布" },
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (star in 5 downTo 1) {
            val fraction = parts[star - 1]
            val percent = remember(fraction) {
                if (fraction > 0 && fraction < .0005) "<0.1%" else "%.1f%%".format(Locale.ROOT, fraction * 100)
            }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "${star}星，占比$percent" },
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$star 星", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Box(Modifier.weight(1f).height(9.dp).clip(CircleShape).background(colors.surfaceContainerHighest)) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val radius = size.height / 2
                        drawRoundRect(Color(0xFFF2B630), size = size.copy(width = size.width * fraction.toFloat() * (growth.value*1.28f-(5-star)*.07f).coerceIn(0f,1f)),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius))
                    }
                }
                Text(percent, Modifier.widthIn(min = 54.dp), textAlign = TextAlign.End,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
