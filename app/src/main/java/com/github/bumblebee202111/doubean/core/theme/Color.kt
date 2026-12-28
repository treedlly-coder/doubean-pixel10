package com.github.bumblebee202111.doubean.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val primaryLight = Color(0xFF00675D)
val onPrimaryLight = Color(0xFFFFFFFF)
val primaryContainerLight = Color(0xFFC2F1E6)
val onPrimaryContainerLight = Color(0xFF002D29)
val secondaryLight = Color(0xFF40655E)
val onSecondaryLight = Color(0xFFFFFFFF)
val secondaryContainerLight = Color(0xFFA4EADB)
val onSecondaryContainerLight = Color(0xFF092F2A)
val tertiaryLight = Color(0xFF675397)
val onTertiaryLight = Color(0xFFFFFFFF)
val tertiaryContainerLight = Color(0xFFEBE2FF)
val onTertiaryContainerLight = Color(0xFF241440)
val errorLight = Color(0xFFBA1A1A)
val onErrorLight = Color(0xFFFFFFFF)
val errorContainerLight = Color(0xFFFFDAD6)
val onErrorContainerLight = Color(0xFF410002)
val backgroundLight = Color(0xFFFBFDFC)
val onBackgroundLight = Color(0xFF151D1D)
val surfaceLight = Color(0xFFFBFDFC)
val onSurfaceLight = Color(0xFF151D1D)
val surfaceVariantLight = Color(0xFFDCE5E3)
val onSurfaceVariantLight = Color(0xFF404947)
val outlineLight = Color(0xFF707977)
val outlineVariantLight = Color(0xFFC0C9C6)
val scrimLight = Color(0xFF000000)
val inverseSurfaceLight = Color(0xFF2B3231)
val inverseOnSurfaceLight = Color(0xFFEBF2F0)
val inversePrimaryLight = Color(0xFF7ADACC)
val surfaceDimLight = Color(0xFFD5DBD9)
val surfaceBrightLight = Color(0xFFFBFDFC)
val surfaceContainerLowestLight = Color(0xFFFFFFFF)
val surfaceContainerLowLight = Color(0xFFF1F7F5)
val surfaceContainerLight = Color(0xFFEAF4F1)
val surfaceContainerHighLight = Color(0xFFE1EDE9)
val surfaceContainerHighestLight = Color(0xFFDDE6E3)

val primaryDark = Color(0xFF7ADACC)
val onPrimaryDark = Color(0xFF003730)
val primaryContainerDark = Color(0xFF005048)
val onPrimaryContainerDark = Color(0xFFC2F1E6)
val secondaryDark = Color(0xFFB0CDC6)
val onSecondaryDark = Color(0xFF1E3531)
val secondaryContainerDark = Color(0xFF204C46)
val onSecondaryContainerDark = Color(0xFFA4EADB)
val tertiaryDark = Color(0xFFCEBBFF)
val onTertiaryDark = Color(0xFF362456)
val tertiaryContainerDark = Color(0xFF49396C)
val onTertiaryContainerDark = Color(0xFFEBE2FF)
val errorDark = Color(0xFFFFB4AB)
val onErrorDark = Color(0xFF690005)
val errorContainerDark = Color(0xFF93000A)
val onErrorContainerDark = Color(0xFFFFDAD6)
val backgroundDark = Color(0xFF0E1514)
val onBackgroundDark = Color(0xFFDDE6E3)
val surfaceDark = Color(0xFF0E1514)
val onSurfaceDark = Color(0xFFDDE6E3)
val surfaceVariantDark = Color(0xFF404947)
val onSurfaceVariantDark = Color(0xFFC0C9C6)
val outlineDark = Color(0xFF899492)
val outlineVariantDark = Color(0xFF404947)
val scrimDark = Color(0xFF000000)
val inverseSurfaceDark = Color(0xFFDDE6E3)
val inverseOnSurfaceDark = Color(0xFF2B3231)
val inversePrimaryDark = Color(0xFF00675D)
val surfaceDimDark = Color(0xFF0E1514)
val surfaceBrightDark = Color(0xFF343B39)
val surfaceContainerLowestDark = Color(0xFF09100F)
val surfaceContainerLowDark = Color(0xFF151D1D)
val surfaceContainerDark = Color(0xFF19211F)
val surfaceContainerHighDark = Color(0xFF242C2A)
val surfaceContainerHighestDark = Color(0xFF303836)

@Immutable
data class DoubeanExtendedColors(
    val ratingStar: Color,
    val rankFirst: Color,
    val rankSecond: Color,
    val rankThird: Color,
)

internal val LightDoubeanExtendedColors = DoubeanExtendedColors(
    ratingStar = Color(0xFFE59800),
    rankFirst = Color(0xFF9E6100),
    rankSecond = Color(0xFF5C656E),
    rankThird = Color(0xFF965530),
)

internal val DarkDoubeanExtendedColors = DoubeanExtendedColors(
    ratingStar = Color(0xFFFFCA4B),
    rankFirst = Color(0xFFFFCA4B),
    rankSecond = Color(0xFFB8C0C8),
    rankThird = Color(0xFFE09F78),
)

internal val LocalDoubeanExtendedColors = staticCompositionLocalOf { LightDoubeanExtendedColors }