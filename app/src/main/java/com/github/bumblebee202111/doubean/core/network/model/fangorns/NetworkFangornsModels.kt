package com.github.bumblebee202111.doubean.core.network.model.fangorns

import com.github.bumblebee202111.doubean.core.network.util.DoubanLocalDateTimeSerializer
import com.github.bumblebee202111.doubean.model.ImageItem
import com.github.bumblebee202111.doubean.model.Photo
import com.github.bumblebee202111.doubean.model.PhotoList
import com.github.bumblebee202111.doubean.model.SizedImage
import com.github.bumblebee202111.doubean.model.SizedPhoto
import com.github.bumblebee202111.doubean.model.common.ColorScheme
import com.github.bumblebee202111.doubean.model.user.ProfileImage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime

@Serializable
data class NetworkPic(
    val large: String = "",
    val normal: String = "",
)

@Serializable
data class NetworkCoverUrl(
    val url: String = "",
)

@Serializable
data class NetworkImageItem(
    val height: Int = 0,
    val size: Long? = null,
    val url: String = "",
    val width: Int = 0,
)

@Serializable
data class NetworkSizedImage(
    val large: NetworkImageItem = NetworkImageItem(),
    val normal: NetworkImageItem = NetworkImageItem(),
)

@Serializable
data class NetworkSizedPhoto(
    val id: String = "",
    val description: String = "",
    val image: NetworkSizedImage = NetworkSizedImage(),
    val origin: Boolean? = null,
    val tag: String = "",
)

fun NetworkImageItem.asEntityAndExternalModel() = ImageItem(
    height = height,
    size = size,
    url = url,
    width = width,
)

fun NetworkSizedImage.asEntityAndExternalModel() = SizedImage(
    large = large.asEntityAndExternalModel(),
    normal = normal.asEntityAndExternalModel(),
)

fun NetworkSizedPhoto.asEntityAndExternalModel() = SizedPhoto(
    id = id,
    description = description,
    image = image.asEntityAndExternalModel(),
    origin = origin,
    tag = tag,
)

@Serializable
data class NetworkPhoto(
    val id: String? = null,
    val image: NetworkSizedImage = NetworkSizedImage(),
)

@Serializable
data class NetworkPhotoList(
    val count: Int = 0,
    val photos: List<NetworkPhoto> = emptyList(),
    val start: Int = 0,
    val total: Int = 0,
)

fun NetworkPhoto.toPhoto() = Photo(
    image = image.asEntityAndExternalModel(),
    id = id,
)

fun NetworkPhotoList.toPhotoList() = PhotoList(
    count = count,
    photos = photos.map(NetworkPhoto::toPhoto),
    start = start,
    total = total,
)

@Serializable
data class NetworkColorScheme(
    @SerialName("is_dark")
    val isDark: Boolean = false,
    @SerialName("primary_color_dark")
    val primaryColorDark: String = "4c4c4c",
    @SerialName("primary_color_light")
    val primaryColorLight: String = "7f7f7f",
    @SerialName("secondary_color")
    val secondColor: String = "f4f4f4",
)

fun NetworkColorScheme.toColorScheme() = ColorScheme(
    isDark = isDark,
    primaryColorDark = primaryColorDark,
    primaryColorLight = primaryColorLight,
    secondColor = secondColor,
)

@Serializable
data class NetworkProfileImage(
    val color: String = "",
    @SerialName("is_default")
    val isDefault: Boolean = true,
    val large: String = "",
    val normal: String = "",
)

fun NetworkProfileImage.toProfileImage() = ProfileImage(
    color = color,
    isDefault = isDefault,
    large = large,
    normal = normal,
)

@Serializable
data class NetworkLocation(
    val id: String = "",
    val name: String = "",
    val uid: String = "",
)

@Serializable
data class NetworkUser(
    val id: String = "",
    val uid: String = "",
    val name: String = "",
    val avatar: String = "",
    val uri: String = "",
    @SerialName("url")
    val urlField: String = "",
    @SerialName("alt")
    val altField: String = "",
) {
    val alt: String
        get() = altField.ifBlank { urlField }
}

@Serializable
data class NetworkUserDetail(
    val id: String = "",
    val uid: String = "",
    val name: String = "",
    val avatar: String = "",
    val uri: String = "",
    @SerialName("url")
    val urlField: String = "",
    @SerialName("alt")
    val altField: String = "",
    @SerialName("reg_time")
    @Serializable(with = DoubanLocalDateTimeSerializer::class)
    val registerTime: LocalDateTime = LocalDateTime.now(),
    @SerialName("movie_collected_count")
    val movieCollectedCount: Int = 0,
    @SerialName("book_collected_count")
    val bookCollectedCount: Int = 0,
    @SerialName("music_collected_count")
    val musicCollectedCount: Int = 0,
    @SerialName("has_community_contribution")
    val hasCommunityContribution: Boolean = false,
    @SerialName("ip_location")
    val ipLocation: String? = null,
    val hometown: NetworkLocation? = null,
    @SerialName("loc")
    val location: NetworkLocation? = null,
    @SerialName("hidden_types_in_profile")
    val hiddenTypesInProfile: List<String> = emptyList(),
    @SerialName("profile_hiding_reason")
    val profileHidingReason: String = "",
    val intro: String = "",
    @SerialName("profile_banner")
    val profileBanner: NetworkProfileImage = NetworkProfileImage(),
) {
    val alt: String
        get() = altField.ifBlank { urlField }
}
