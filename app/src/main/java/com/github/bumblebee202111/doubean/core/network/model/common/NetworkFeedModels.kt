package com.github.bumblebee202111.doubean.core.network.model.common

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubject
import com.github.bumblebee202111.doubean.core.network.model.doulists.NetworkMyCollectedItemDouList
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkCoverUrl
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPhoto
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkUser
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkSubjectInterest
import com.github.bumblebee202111.doubean.core.network.util.DoubanLocalDateTimeSerializer
import com.github.bumblebee202111.doubean.core.network.util.NullableDoubanLocalDateTimeSerializer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator
import java.time.LocalDateTime

@Serializable
data class NetworkDouLists(
    val count: Int = 0,
    val start: Int = 0,
    val total: Int = 0,
    val items: List<NetworkDouListItem> = emptyList(),
)

@Serializable
data class NetworkDouListItem(
    val id: String = "",
    val uri: String = "",
    @SerialName("url")
    val urlField: String = "",
    @SerialName("alt")
    val altField: String = "",
    val type: String = "",
    @SerialName("type_cn")
    val typeCn: String = "",
    val layout: String = "",
    @SerialName("create_time")
    @Serializable(with = NullableDoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime? = null,
    val owner: NetworkUser? = null,
    val uid: String = "",
    @SerialName("action_text")
    val actionText: String? = null,
    @SerialName("reactions_count")
    val reactionsCount: Int = 0,
    @SerialName("comments_count")
    val commentsCount: Int = 0,
    @SerialName("reshares_count")
    val resharesCount: Int = 0,
    val resharer: NetworkUser? = null,
    val content: NetworkFeedContent? = null,
    @SerialName("collection_reason")
    val collectionReason: String = "",
    @SerialName("collection_time")
    @Serializable(with = DoubanLocalDateTimeSerializer::class)
    val collectionTime: LocalDateTime = LocalDateTime.now(),
    val doulist: NetworkMyCollectedItemDouList? = null,
) {
    val alt: String
        get() = altField.ifBlank { urlField }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class NetworkFeedContent {
    abstract val contentType: String

    @Serializable
    @SerialName("subject")
    data class Subject(
        val subject: Subject,
    ) : NetworkFeedContent() {
        override val contentType: String get() = "subject"

        @OptIn(ExperimentalSerializationApi::class)
        @Serializable
        @JsonClassDiscriminator("type")
        sealed class Subject {
            abstract val id: String
            abstract val title: String
            abstract val rating: NetworkRating?
            abstract val nullRatingReason: String
            abstract val cardSubtitle: String
            abstract val uri: String
            abstract val coverUrl: String
            abstract val pic: NetworkPic?
            abstract val cover: NetworkCoverUrl?
            abstract val interest: NetworkSubjectInterest?

            fun resolvedImageUrl(): String {
                val p = pic
                return coverUrl.ifBlank {
                    p?.normal?.ifBlank { p.large }
                        ?: cover?.url
                        ?: ""
                }
            }
        }

        @Serializable
        @SerialName("movie")
        data class Movie(
            override val id: String = "",
            override val title: String = "",
            override val rating: NetworkRating? = null,
            @SerialName("null_rating_reason")
            override val nullRatingReason: String = "",
            @SerialName("card_subtitle")
            override val cardSubtitle: String = "",
            override val uri: String = "",
            @SerialName("cover_url")
            override val coverUrl: String = "",
            override val pic: NetworkPic? = null,
            override val cover: NetworkCoverUrl? = null,
            override val interest: NetworkSubjectInterest? = null,
        ) : Subject()

        @Serializable
        @SerialName("tv")
        data class Tv(
            override val id: String = "",
            override val title: String = "",
            override val rating: NetworkRating? = null,
            @SerialName("null_rating_reason")
            override val nullRatingReason: String = "",
            @SerialName("card_subtitle")
            override val cardSubtitle: String = "",
            override val uri: String = "",
            @SerialName("cover_url")
            override val coverUrl: String = "",
            override val pic: NetworkPic? = null,
            override val cover: NetworkCoverUrl? = null,
            override val interest: NetworkSubjectInterest? = null,
        ) : Subject()

        @Serializable
        @SerialName("book")
        data class Book(
            override val id: String = "",
            override val title: String = "",
            @SerialName("book_subtitle")
            val subtitle: String? = null,
            override val rating: NetworkRating? = null,
            @SerialName("null_rating_reason")
            override val nullRatingReason: String = "",
            @SerialName("card_subtitle")
            override val cardSubtitle: String = "",
            override val uri: String = "",
            @SerialName("cover_url")
            override val coverUrl: String = "",
            override val pic: NetworkPic? = null,
            override val cover: NetworkCoverUrl? = null,
            override val interest: NetworkSubjectInterest? = null,
        ) : Subject()

        @Serializable
        @SerialName("music")
        data class Music(
            override val id: String = "",
            override val title: String = "",
            override val rating: NetworkRating? = null,
            @SerialName("null_rating_reason")
            override val nullRatingReason: String = "",
            @SerialName("card_subtitle")
            override val cardSubtitle: String = "",
            override val uri: String = "",
            @SerialName("cover_url")
            override val coverUrl: String = "",
            override val pic: NetworkPic? = null,
            override val cover: NetworkCoverUrl? = null,
            val singer: List<String> = emptyList(),
            override val interest: NetworkSubjectInterest? = null,
        ) : Subject()

        @Serializable
        data class UnknownSubject(
            override val id: String = "",
            override val title: String = "",
            override val rating: NetworkRating? = null,
            @SerialName("null_rating_reason")
            override val nullRatingReason: String = "",
            @SerialName("card_subtitle")
            override val cardSubtitle: String = "",
            override val uri: String = "",
            @SerialName("cover_url")
            override val coverUrl: String = "",
            override val pic: NetworkPic? = null,
            override val cover: NetworkCoverUrl? = null,
            override val interest: NetworkSubjectInterest? = null,
        ) : Subject()
    }

    @Serializable
    @SerialName("review")
    data class Review(
        val id: String = "",
        val uri: String = "",
        @SerialName("url")
        val urlField: String = "",
        @SerialName("alt")
        val altField: String = "",
        val author: NetworkUser = NetworkUser(),
        val rating: NetworkRating? = null,
        val title: String = "",
        @SerialName("abstract")
        val abstractString: String = "",
        val photos: List<NetworkPhoto> = emptyList(),
        val subject: NetworkSubject? = null,
    ) : NetworkFeedContent() {
        override val contentType: String get() = "review"
        val alt: String get() = altField.ifBlank { urlField }
    }

    @Serializable
    data class Unknown(
        val title: String? = null,
        @SerialName("abstract")
        val abstractString: String? = null,
        val photos: List<NetworkPhoto>? = null,
        val author: NetworkUser? = null,
    ) : NetworkFeedContent() {
        override val contentType: String get() = "unknown"
    }
}
