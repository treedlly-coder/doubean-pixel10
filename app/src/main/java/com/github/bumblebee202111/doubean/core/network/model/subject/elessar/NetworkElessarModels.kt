package com.github.bumblebee202111.doubean.core.network.model.subject.elessar

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPhoto
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkSizedImage
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

@Serializable
data class NetworkRatingGroup(
    val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
)

@Serializable
data class NetworkExtra(
    @SerialName("header_image")
    val headerImage: String? = null,
    val info: List<List<String>>? = null,
    @SerialName("rating_group")
    val ratingGroup: NetworkRatingGroup? = null,
    @SerialName("short_info")
    val shortInfo: String? = null,
    val year: String? = null,
)

@Serializable
data class NetworkElessarBaseSubject(
    val id: String = "",
    val title: String = "",
    val type: String = "",
    @SerialName("subtype")
    val subType: String = "",
    val uri: String = "",
    val alt: String = "",
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    val cover: NetworkSizedImage? = null,
    @SerialName("cover_url")
    val coverUrl: String = "",
    val pic: NetworkPic? = null,
    val extra: NetworkExtra? = null,
) {
    fun resolveCoverUrl(): String =
        coverUrl.ifBlank {
            cover?.normal?.url?.ifBlank { cover.large.url }
                ?: pic?.normal?.ifBlank { pic.large }
                ?: ""
        }
}

@Serializable
data class NetworkElessarSubject(
    val id: String = "",
    val title: String = "",
    @SerialName("latin_title")
    val latinTitle: String = "",
    val type: String = "",
    @SerialName("subtype")
    val subType: String = "",
    val uri: String = "",
    val alt: String = "",
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    val cover: NetworkSizedImage? = null,
    @SerialName("cover_url")
    val coverUrl: String = "",
    val pic: NetworkPic? = null,
    val extra: NetworkExtra? = null,
    @SerialName("followed_count")
    val followedCount: Int = 0,
    @SerialName("is_followed")
    val isFollowed: Boolean = false,
    val desc: String = "",
    val modules: List<NetworkElessarModule> = emptyList(),
) {
    fun resolveCoverUrl(): String =
        coverUrl.ifBlank {
            cover?.normal?.url?.ifBlank { cover.large.url }
                ?: pic?.normal?.ifBlank { pic.large }
                ?: ""
        }
}

@Serializable
data class NetworkWork(
    val roles: List<String> = emptyList(),
    val subject: NetworkElessarBaseSubject = NetworkElessarBaseSubject(),
)

@Serializable
data class NetworkCollection(
    val id: String = "",
    val title: String = "",
    val total: Int = 0,
    val uri: String? = null,
    val works: List<NetworkWork> = emptyList(),
)

@Serializable
data class NetworkElessarAward(
    val category: Category = Category(),
    val ceremony: Ceremony = Ceremony(),
    @SerialName("is_won")
    val isWon: Boolean = false,
    val subject: NetworkElessarBaseSubject? = null,
) {
    @Serializable
    data class Category(
        val title: String = "",
    )

    @Serializable
    data class Ceremony(
        val title: String = "",
        val year: Int = 0,
        val pic: NetworkPic? = null,
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class NetworkElessarModule {
    @Serializable
    @SerialName("work_collections")
    data class WorkCollections(
        val payload: Payload? = null,
    ) : NetworkElessarModule() {
        @Serializable
        data class Payload(
            val id: String = "",
            val title: String = "",
            val collections: List<NetworkCollection> = emptyList(),
        )
    }

    @Serializable
    @SerialName("photos")
    data class Photos(
        val payload: Payload? = null,
    ) : NetworkElessarModule() {
        @Serializable
        data class Payload(
            val id: String = "",
            val title: String = "",
            val total: Int = 0,
            val photos: List<NetworkPhoto> = emptyList(),
        )
    }

    @Serializable
    @SerialName("subject_collection")
    data class SubjectCollection(
        val payload: Payload? = null,
    ) : NetworkElessarModule() {
        @Serializable
        data class Payload(
            val id: String = "",
            val title: String = "",
            val total: Int = 0,
            val subjects: List<NetworkElessarBaseSubject> = emptyList(),
        )
    }

    @Serializable
    @SerialName("award_result_collection")
    data class AwardResultCollection(
        val payload: Payload? = null,
    ) : NetworkElessarModule() {
        @Serializable
        data class Payload(
            val id: String = "",
            val title: String = "",
            val total: Int = 0,
            val uri: String? = null,
            val awards: List<NetworkElessarAward> = emptyList(),
        )
    }

    @Serializable
    data class OtherModule(
        val id: String = "",
    ) : NetworkElessarModule()
}
