package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val CapsuleHeight = 52.dp
private val CapsuleMargin = 6.dp

// Reserve space only at the end of scrollable content. The viewport itself
// extends through the gap on either side of the floating tabs.
@Composable
private fun reserveCapsule() = LocalConfiguration.current.screenHeightDp < 520 &&
    LocalDensity.current.fontScale >= 1.5f

@Composable
internal fun capsuleClearance() = if (reserveCapsule()) 0.dp else capsuleHeightWithInset()

@Composable
private fun capsuleHeightWithInset() = CapsuleHeight + CapsuleMargin * 2 +
    WindowInsets.safeDrawing.exclude(WindowInsets.ime).asPaddingValues().calculateBottomPadding()

@Composable
internal fun NavigationFrame(
    selected: Int, searching: Boolean, select: (Int) -> Unit, content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        .imePadding(), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxSize().then(when {
            searching -> Modifier.navigationBarsPadding()
            reserveCapsule() -> Modifier.padding(bottom=capsuleHeightWithInset())
            else -> Modifier
        }),
            content = content)
        if (!searching) CompactNavigation(selected, select)
    }
}

@Composable
private fun CompactNavigation(selected: Int, select: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tabs = updateTransition(selected, label = "底栏切换")
    val slide = tabs.animateFloat(transitionSpec = { spring(.91f, 580f) }, label = "导航位置") { it.toFloat() }
    val surface = if (DoubeanTheme.isDark) colors.surfaceContainerHigh else colors.surfaceContainerLowest
    BoxWithConstraints(Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .padding(vertical = CapsuleMargin), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.width((maxWidth * .5f).coerceIn(156.dp, 272.dp)).height(CapsuleHeight).motionRate(tabs.isRunning),
            shape = CircleShape, color = surface, shadowElevation = 3.dp
        ) {
            Box(Modifier.padding(2.dp)) {
                Box(Modifier.fillMaxWidth(.5f).fillMaxHeight()
                    .graphicsLayer {
                        translationX = size.width * slide.value * if (rtl) -1f else 1f
                    }
                    .padding(3.dp).background(colors.secondaryContainer, CircleShape))
                Row(Modifier.fillMaxSize().selectableGroup()) {
                    repeat(2) { i ->
                        val active = i == selected
                        val tint = animateColorAsState(if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
                            label = "导航着色")
                        val scale = animateFloatAsState(if (active) 1.08f else .96f,
                            spring(.65f, 530f), label = "导航回弹")
                        val label = if (i == 0) "发现" else "我的"
                        Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .semantics { contentDescription = label }
                            .selectable(active, role = Role.Tab) {
                            if (!active) {
                                view.feedback(Feedback.Selection)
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
