package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
internal fun CompactNavigation(selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide = animateFloatAsState(selected.toFloat(), spring(.85f, 520f), label = "导航位置")
    BoxWithConstraints(Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.width((maxWidth * .5f).coerceIn(156.dp, 272.dp)).height(52.dp),
            shape = CircleShape, color = colors.surfaceContainerHigh, shadowElevation = 3.dp
        ) {
            Box(Modifier.padding(2.dp)) {
                Box(Modifier.fillMaxWidth(.5f).fillMaxHeight()
                    .graphicsLayer {
                        translationX = size.width * slide.value * if (rtl) -1f else 1f
                    }
                    .padding(3.dp).background(colors.primaryContainer, CircleShape))
                Row(Modifier.fillMaxSize().selectableGroup()) {
                    repeat(2) { i ->
                        val active = i == selected
                        val tint = animateColorAsState(if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            label = "导航着色")
                        val scale = animateFloatAsState(if (active) 1.08f else .96f,
                            spring(.65f, 530f), label = "导航回弹")
                        val label = if (i == 0) "发现" else "我的"
                        Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .semantics { contentDescription = label }
                            .selectable(active, role = Role.Tab) {
                            if (!active) {
                                view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                                select(i)
                            }
                        }, contentAlignment = Alignment.Center) {
                            Icon(if (i == 0) Glyph.Explore else Glyph.Person,
                                contentDescription = null, tint = tint.value,
                                modifier = Modifier.size(24.dp).graphicsLayer {
                                    scaleX = scale.value
                                    scaleY = scale.value
                                })
                        }
                    }
                }
            }
        }
    }
}
