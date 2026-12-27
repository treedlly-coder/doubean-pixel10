package com.github.bumblebee202111.doubean.core.network.model.subject

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkSizedPhoto
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkUser
import com.github.bumblebee202111.doubean.core.network.util.DoubanLocalDateTimeSerializer
import com.github.bumblebee202111.doubean.core.network.util.NullableDoubanLocalDateTimeSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime

@Serializable
data class NetworkSubjectReview(
    val id: String = "",
    val rating: NetworkRating? = null,
    @SerialName("useful_count")
    val usefulCount: Int = 0,
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    val title: String = "",
    val url: String = "",
    val abstract: String = "",
    val uri: String = "",
    val photos: List<NetworkSizedPhoto> = emptyList(),
    @SerialName("reactions_count")
    val reactionsCount: Int = 0,
    @SerialName("comments_count")
    val commentsCount: Int = 0,
    val user: NetworkUser = NetworkUser(),
    @SerialName("create_time")
    @Serializable(with = DoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime = LocalDateTime.now(),
    @SerialName("reshares_count")
    val resharesCount: Int = 0,
    val subject: SubjectRef = SubjectRef(),
) {
    @Serializable
    data class SubjectRef(
        val id: String = "",
        val type: String = "",
    )
}

@Serializable
data class NetworkSubjectReviewList(
    val count: Int = 0,
    val start: Int = 0,
    val total: Int = 0,
    val reviews: List<NetworkSubjectReview> = emptyList(),
)

@Serializable
data class NetworkReviewDetail(
    val id: String = "",
    val title: String = "",
    val abstract: String = "",
    val content: String = "",
    val rtype: String? = null,
    @SerialName("type_name")
    val typeName: String? = null,
    val uri: String = "",
    val url: String = "",
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    @SerialName("create_time")
    @Serializable(with = DoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime = LocalDateTime.now(),
    @SerialName("edit_time")
    @Serializable(with = NullableDoubanLocalDateTimeSerializer::class)
    val editTime: LocalDateTime? = null,
    @SerialName("ip_location")
    val ipLocation: String? = null,
    @SerialName("updated_ip_location")
    val updatedIpLocation: String? = null,
    val activity: String? = null,
    val rating: NetworkRating? = null,
    val user: NetworkUser = NetworkUser(),
    val photos: List<NetworkSizedPhoto> = emptyList(),
    val subject: Subject? = null,
    @SerialName("useful_count")
    val usefulCount: Int = 0,
    @SerialName("useless_count")
    val uselessCount: Int = 0,
    @SerialName("reactions_count")
    val reactionsCount: Int = 0,
    @SerialName("reaction_type")
    val reactionType: Int = 0,
    @SerialName("comments_count")
    val commentsCount: Int = 0,
    @SerialName("reshares_count")
    val resharesCount: Int = 0,
    @SerialName("collections_count")
    val collectionsCount: Int = 0,
    @SerialName("read_count")
    val readCount: Int = 0,
    @SerialName("is_collected")
    val isCollected: Boolean = false,
    val spoiler: Boolean = false,
    @SerialName("is_original")
    val isOriginal: Boolean = false,
    @SerialName("is_book_jury_review")
    val isBookJuryReview: Boolean = false,
    @SerialName("total_cnt_for_author")
    val totalCntForAuthor: Int = 0,
) {
    @Serializable
    data class Subject(
        val id: String = "",
        val title: String = "",
        val type: String = "",
        val uri: String = "",
        val url: String = "",
        @SerialName("cover_url")
        val coverUrlField: String = "",
        val pic: NetworkPic? = null,
        @SerialName("card_subtitle")
        val cardSubtitle: String = "",
    ) {
        val coverUrl: String
            get() = coverUrlField.ifBlank { pic?.normal?.ifBlank { pic.large } ?: "" }
    }
}
