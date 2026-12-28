package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import kotlin.math.*

internal val states = listOf("wish", "do", "collect")

@Composable
internal fun Segments(labels: List<String>, selected: Int, modifier: Modifier = Modifier, choose: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            val active = i == selected
            val curve by animateDpAsState(if (active) 22.dp else 5.dp, spring(.68f, 520f), label = "圆角")
            val weight by animateFloatAsState(if (active) 1.12f else 1f, spring(.72f, 540f), label = "选中宽度")
            val bg by animateColorAsState(if (active) colors.primary else colors.primaryContainer, label = "选择")
            val left = if (i == 0) 24.dp else curve
            val right = if (i == labels.lastIndex) 24.dp else curve
            val shape = RoundedCornerShape(left, right, right, left)
            val ink = if (active) colors.onPrimary else colors.onPrimaryContainer
            Row(Modifier.weight(weight).heightIn(min = 48.dp).clip(shape).background(bg).selectable(active, role = Role.Tab, onClick = { choose(i) })
                .padding(horizontal = 4.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (active && androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.15f) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = ink)
                    Spacer(Modifier.width(4.dp))
                }
                Text(label, maxLines=1, overflow=TextOverflow.Ellipsis, color = ink, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

// One continuous silhouette, with a quiet edge so the number remains the focal point.
@Composable
internal fun Rosette(color: Color, size: Dp, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(size).drawWithCache {
        val flower = Path()
        val r = this.size.minDimension / 2
        val middle = androidx.compose.ui.geometry.Offset(this.size.width/2f,this.size.height/2f)
        for (i in 0..240) {
            val a = i * PI / 120
            val radius = r * (0.953 + 0.047 * cos(a * 12))
            val x = middle.x + (cos(a) * radius).toFloat()
            val y = middle.y + (sin(a) * radius).toFloat()
            if (i == 0) flower.moveTo(x,y) else flower.lineTo(x,y)
        }
        flower.close()
        onDrawBehind { drawPath(flower, color) }
    }, contentAlignment = Alignment.Center, content = content)
}

@Composable
internal fun Score(value: String, count: Int) {
    val dark = DoubeanTheme.isDark
    val score = value.toDoubleOrNull()?.takeIf { it > 0 && it <= 10 }
    if (score == null) {
        Text("暂无评分", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Rosette(if (dark) Color(0xFF69420B) else Color(0xFFFFCF82), 68.dp) {
            Text("%.1f".format(java.util.Locale.ROOT, score), fontWeight = FontWeight.Black,
                color = if (dark) Color(0xFFFFE4B3) else Color(0xFF362308),
                maxLines = 1, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) {
                    (if (score >= 9.95) 20.dp else 25.dp).toSp()
                })
        }
        Column {
            Text("豆瓣评分", style = MaterialTheme.typography.titleSmall)
            if (count > 0) Text("$count 人评价", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun RatingStar(star: Int, stars: Int, description: String, onClick: () -> Unit) {
    val filled = star <= stars
    val scale = remember { Animatable(1f) }
    LaunchedEffect(filled) {
        if (filled) {
            kotlinx.coroutines.delay(22L * (star - 1))
            scale.animateTo(1.24f, tween(70))
        }
        scale.animateTo(1f, spring(.5f, 530f))
    }
    val color by animateColorAsState(if (filled) Color(0xFFFFAE16) else MaterialTheme.colorScheme.outline,label="点星")
    IconButton(onClick = onClick) {
        Icon(if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder, description,
            Modifier.size(34.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value; rotationZ = (scale.value-1f)*24f },
            tint = color)
    }
}

@Composable
internal fun PosterCaption(title: String, score: String, note: String) {
    Text(title, Modifier.padding(top = 6.dp), maxLines = 2, style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold, overflow = TextOverflow.Ellipsis)
    if (score.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = Color(0xFFF6AA19))
        Text(" $score", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    } else if (note.isNotBlank()) Text(note, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}
