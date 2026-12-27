package com.github.bumblebee202111.doubean.core.network.model

import com.github.bumblebee202111.doubean.model.subject.Rating
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkRating(
    val count: Int = 0,
    val max: Int = 10,
    val value: Float = 0f,
    @SerialName("star_count")
    val starCount: Float = 0f,
)

fun NetworkRating?.toRating(nullRatingReason: String = ""): Rating {
    if (this == null || value <= 0f) {
        return Rating.Null(nullRatingReason)
    }
    return Rating.NonNull(value = value, max = max)
}

fun NetworkRating.toNonNullRating(): Rating.NonNull? {
    if (value <= 0f) return null
    return Rating.NonNull(value = value, max = max)
}
