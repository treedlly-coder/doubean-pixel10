package com.github.bumblebee202111.doubean.core.network.model

import com.github.bumblebee202111.doubean.model.BackgroundColorScheme
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkBackgroundColorScheme(
    @SerialName("is_dark")
    val isDark: Boolean = false,
    @SerialName("primary_color_dark")
    val primaryColorDark: String = "4c4c4c",
    @SerialName("primary_color_light")
    val primaryColorLight: String = "7f7f7f",
    @SerialName("secondary_color")
    val secondaryColor: String = "f4f4f4",
)

fun NetworkBackgroundColorScheme?.toBackgroundColorScheme(): BackgroundColorScheme =
    BackgroundColorScheme(
        isDark = this?.isDark ?: false,
        primaryColorDark = this?.primaryColorDark ?: "4c4c4c",
        primaryColorLight = this?.primaryColorLight ?: "7f7f7f",
        secondaryColor = this?.secondaryColor ?: "f4f4f4",
    )
