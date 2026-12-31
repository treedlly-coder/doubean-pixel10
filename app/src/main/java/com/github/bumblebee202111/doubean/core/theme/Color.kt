package com.github.bumblebee202111.doubean.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// A uses the vivid leaf as a tonal elevation tint. Solid buttons and links
// need a deeper green to keep white labels and small text readable.
val DoubanGreen = Color(0xFF00B51D)
private val SoyYellow = Color(0xFFF9C84B)
private val Roast = Color(0xFF49250F)

val primaryLight = Color(0xFF007618)
val onPrimaryLight = Color(0xFFFFFFFF)
val primaryContainerLight = Color(0xFFE1F5DF)
val onPrimaryContainerLight = Color(0xFF0D3715)
val secondaryLight = Color(0xFF3C6337)
val onSecondaryLight = Color(0xFFFFFFFF)
val secondaryContainerLight = Color(0xFFD3EFCF)
val onSecondaryContainerLight = Color(0xFF073A0E)
val tertiaryLight = Color(0xFF815000)
val onTertiaryLight = Color(0xFFFFFFFF)
val tertiaryContainerLight = Color(0xFFFFF0BE)
val onTertiaryContainerLight = Color(0xFF482A08)
val errorLight = Color(0xFFBA1A1A)
val onErrorLight = Color(0xFFFFFFFF)
val errorContainerLight = Color(0xFFFFDAD6)
val onErrorContainerLight = Color(0xFF410002)
val backgroundLight = Color(0xFFFBFDFA)
val onBackgroundLight = Color(0xFF151C14)
val surfaceLight = Color(0xFFFBFDFA)
val onSurfaceLight = Color(0xFF151C14)
val surfaceVariantLight = Color(0xFFDEE9DA)
val onSurfaceVariantLight = Color(0xFF3F493C)
val outlineLight = Color(0xFF6B7868)
val outlineVariantLight = Color(0xFFC2CDBE)
val scrimLight = Color(0xFF000000)
val inverseSurfaceLight = Color(0xFF2A3329)
val inverseOnSurfaceLight = Color(0xFFEFF6EC)
val inversePrimaryLight = Color(0xFF83DF7D)
val surfaceDimLight = Color(0xFFD4DDD2)
val surfaceBrightLight = Color(0xFFFBFDFA)
val surfaceContainerLowestLight = Color(0xFFFFFFFF)
val surfaceContainerLowLight = Color(0xFFF3F8F1)
val surfaceContainerLight = Color(0xFFEDF5EA)
val surfaceContainerHighLight = Color(0xFFECF4EA)
val surfaceContainerHighestLight = Color(0xFFDEE9DA)

val primaryDark = Color(0xFF83DF7D)
val onPrimaryDark = Color(0xFF00390A)
val primaryContainerDark = Color(0xFF1B4222)
val onPrimaryContainerDark = Color(0xFFD4F8CD)
val secondaryDark = Color(0xFFB4D6A9)
val onSecondaryDark = Color(0xFF183715)
val secondaryContainerDark = Color(0xFF243F29)
val onSecondaryContainerDark = Color(0xFFD8F7D2)
val tertiaryDark = Color(0xFFFFD476)
val onTertiaryDark = Color(0xFF402900)
val tertiaryContainerDark = Color(0xFF543C0D)
val onTertiaryContainerDark = Color(0xFFFFE8AF)
val errorDark = Color(0xFFFFB4AB)
val onErrorDark = Color(0xFF690005)
val errorContainerDark = Color(0xFF93000A)
val onErrorContainerDark = Color(0xFFFFDAD6)
val backgroundDark = Color(0xFF101411)
val onBackgroundDark = Color(0xFFE1E8DE)
val surfaceDark = Color(0xFF101411)
val onSurfaceDark = Color(0xFFE1E8DE)
val surfaceVariantDark = Color(0xFF3F493C)
val onSurfaceVariantDark = Color(0xFFC2CBBE)
val outlineDark = Color(0xFF909D8C)
val outlineVariantDark = Color(0xFF3F493C)
val scrimDark = Color(0xFF000000)
val inverseSurfaceDark = Color(0xFFE1E8DE)
val inverseOnSurfaceDark = Color(0xFF293127)
val inversePrimaryDark = Color(0xFF007618)
val surfaceDimDark = Color(0xFF101411)
val surfaceBrightDark = Color(0xFF353C34)
val surfaceContainerLowestDark = Color(0xFF090E09)
val surfaceContainerLowDark = Color(0xFF161D15)
val surfaceContainerDark = Color(0xFF1A2119)
val surfaceContainerHighDark = Color(0xFF242C23)
val surfaceContainerHighestDark = Color(0xFF30382F)

@Immutable
data class DoubeanExtendedColors(
    val ratingStar: Color,
    val rankFirst: Color,
    val rankSecond: Color,
    val rankThird: Color,
    val starInk: Color = ratingStar,
    val ratingBadge: Color = SoyYellow,
    val onRatingBadge: Color = Roast,
)

internal val LightDoubeanExtendedColors = DoubeanExtendedColors(
    ratingStar = Color(0xFFB87100),
    starInk = Color(0xFF885000),
    rankFirst = Color(0xFF9E6100),
    rankSecond = Color(0xFF5C656E),
    rankThird = Color(0xFF965530),
)

internal val DarkDoubeanExtendedColors = DoubeanExtendedColors(
    ratingStar = SoyYellow,
    ratingBadge = Color(0xFF614716),
    onRatingBadge = Color(0xFFFFE6A2),
    rankFirst = SoyYellow,
    rankSecond = Color(0xFFB8C0C8),
    rankThird = Color(0xFFE09F78),
)

internal val LocalDoubeanExtendedColors = staticCompositionLocalOf { LightDoubeanExtendedColors }
