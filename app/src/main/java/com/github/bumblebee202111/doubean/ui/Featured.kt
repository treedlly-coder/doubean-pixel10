package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.data.Title

@Composable
internal fun Featured(rows: List<Title>, state: PagerState, select: (Title) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().heightIn(max = 230.dp).aspectRatio(1.94f).clip(RoundedCornerShape(24.dp))
        .background(colors.primary)) {
        HorizontalPager(state, Modifier.fillMaxSize()) { index ->
            val item = rows.getOrNull(index) ?: return@HorizontalPager
            Box(Modifier.fillMaxSize().clickable { select(item) }) {
                Artwork(item, null, LocalTransition.current(item.page,Modifier.fillMaxSize()), ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = .14f), Color.Black.copy(alpha = .83f)))))
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
                    Text(item.title, LocalTransition.current(item.page+"#title",Modifier), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White)
                    Row(Modifier.fillMaxWidth(.63f), verticalAlignment = Alignment.CenterVertically) {
                        if (item.score.isNotBlank()) Icon(Icons.Rounded.Star, null, Modifier.size(19.dp), tint = Color(0xFFFFCA58))
                        Text(" " + item.score.ifBlank { item.note.ifBlank { item.section.label } },
                            style = MaterialTheme.typography.titleMedium, color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (rows.size > 1) Row(Modifier.align(Alignment.BottomEnd).padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(rows.size) { i ->
                val active = i == state.currentPage
                val width by animateDpAsState(if (active) 19.dp else 6.dp, label = "海报位置")
                Box(Modifier.size(width,6.dp).background(Color.White.copy(alpha = if (active) 1f else .54f), RoundedCornerShape(50)))
            }
        }
    }
}
