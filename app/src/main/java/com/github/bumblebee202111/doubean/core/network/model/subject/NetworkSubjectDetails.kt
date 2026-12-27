package com.github.bumblebee202111.doubean.core.network.model.subject

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
data class NetworkSimpleCelebrity(
    val id: String = "",
    val name: String = "",
)

@Serializable
data class NetworkCelebrity(
    val id: String = "",
    val name: String = "",
    @SerialName("simple_character")
    val simpleCharacterField: String = "",
    val character: String = "",
    val roles: List<String> = emptyList(),
    val avatar: NetworkPic = NetworkPic(),
    val uri: String = "",
    val url: String = "",
) {
    val simpleCharacter: String
        get() = simpleCharacterField.ifBlank {
            character.ifBlank { roles.joinToString(" / ") }
        }
}

@Serializable
data class NetworkCreditList(
    val items: List<NetworkCelebrity>? = null,
    val total: Int? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NetworkVendor(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val uri: String = "",
    val icon: String = "",
    @SerialName("grey_icon")
    @JsonNames("gray_icon")
    val grayIcon: String = "",
    @SerialName("payment_desc")
    val paymentDesc: String = "",
)

@Serializable
data class NetworkMovieTrailer(
    val id: String = "",
    @SerialName("cover_url")
    val coverUrl: String = "",
    @SerialName("video_url")
    val videoUrl: String = "",
    val title: String = "",
    val runtime: String = "",
)

@Serializable
data class NetworkMovieDetail(
    val id: String = "",
    val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    val title: String = "",
    @SerialName("cover_url")
    val coverUrlField: String = "",
    val pic: NetworkPic? = null,
    val uri: String = "",
    val intro: String = "",
    val interest: NetworkSubjectInterest? = null,
    @SerialName("is_released")
    val isReleased: Boolean = true,
    val vendors: List<NetworkVendor> = emptyList(),
    val pubdate: List<String> = emptyList(),
    val year: String = "",
    val genres: List<String> = emptyList(),
    val actors: List<NetworkSimpleCelebrity> = emptyList(),
    val durations: List<String> = emptyList(),
    val trailers: List<NetworkMovieTrailer> = emptyList(),
    val countries: List<String> = emptyList(),
    @SerialName("original_title")
    val originalTitle: String = "",
    val directors: List<NetworkSimpleCelebrity> = emptyList(),
) {
    val coverUrl: String
        get() = coverUrlField.ifBlank { pic?.normal?.ifBlank { pic.large } ?: "" }
}

@Serializable
data class NetworkTvDetail(
    val id: String = "",
    val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    val title: String = "",
    @SerialName("cover_url")
    val coverUrlField: String = "",
    val pic: NetworkPic? = null,
    val uri: String = "",
    val intro: String = "",
    val interest: NetworkSubjectInterest? = null,
    @SerialName("is_released")
    val isReleased: Boolean = true,
    val vendors: List<NetworkVendor> = emptyList(),
    val pubdate: List<String> = emptyList(),
    val year: String = "",
    val languages: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val actors: List<NetworkSimpleCelebrity> = emptyList(),
    @SerialName("episodes_count")
    val episodesCount: Int = 0,
    val durations: List<String> = emptyList(),
    val trailers: List<NetworkMovieTrailer> = emptyList(),
    val countries: List<String> = emptyList(),
    @SerialName("original_title")
    val originalTitle: String = "",
    val directors: List<NetworkSimpleCelebrity> = emptyList(),
) {
    val coverUrl: String
        get() = coverUrlField.ifBlank { pic?.normal?.ifBlank { pic.large } ?: "" }
}

@Serializable
data class NetworkBookSeries(
    val title: String = "",
    @SerialName("total_number")
    val totalNumber: Int = 0,
    @SerialName("publisher_basic")
    val publisherBasic: String = "",
    val uri: String = "",
    val url: String = "",
)

@Serializable
data class NetworkBookDetail(
    val id: String = "",
    val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    val title: String = "",
    @SerialName("cover_url")
    val coverUrlField: String = "",
    val pic: NetworkPic? = null,
    val uri: String = "",
    val intro: String = "",
    val interest: NetworkSubjectInterest? = null,
    @SerialName("is_released")
    val isReleased: Boolean = true,
    val pubdate: List<String> = emptyList(),
    val author: List<String> = emptyList(),
    val translator: List<String> = emptyList(),
    @SerialName("book_subtitle")
    val bookSubtitle: String = "",
    val producers: List<String> = emptyList(),
    val press: List<String> = emptyList(),
    val pages: List<String> = emptyList(),
    @SerialName("book_series")
    val bookSeries: NetworkBookSeries? = null,
) {
    val coverUrl: String
        get() = coverUrlField.ifBlank { pic?.normal?.ifBlank { pic.large } ?: "" }
}

@Serializable
data class NetworkSong(
    val title: String = "",
)

@Serializable
data class NetworkMusicDetail(
    val id: String = "",
    val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    val title: String = "",
    @SerialName("cover_url")
    val coverUrlField: String = "",
    val pic: NetworkPic? = null,
    val uri: String = "",
    val intro: String = "",
    val interest: NetworkSubjectInterest? = null,
    @SerialName("is_released")
    val isReleased: Boolean = true,
    val pubdate: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val singer: List<NetworkSimpleCelebrity> = emptyList(),
    val songs: List<NetworkSong> = emptyList(),
) {
    val coverUrl: String
        get() = coverUrlField.ifBlank { pic?.normal?.ifBlank { pic.large } ?: "" }
}

@Serializable
data class NetworkRecommendSubject(
    val id: String = "",
    val title: String = "",
    @SerialName("pic")
    val picture: NetworkPic = NetworkPic(),
    val rating: NetworkRating? = null,
    val type: String = "",
    val uri: String = "",
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    val interest: NetworkSubjectInterest? = null,
)

sealed interface NetworkRecommend {
    data class Subject(val subject: NetworkRecommendSubject) : NetworkRecommend
    data object Other : NetworkRecommend
}

data class NetworkRecommendList(
    val subjects: List<NetworkRecommend> = emptyList(),
)
