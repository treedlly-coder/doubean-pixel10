package com.github.bumblebee202111.doubean.core.network.model.doulists

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkColorScheme
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkUser
import com.github.bumblebee202111.doubean.core.network.util.DoubanLocalDateTimeSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime

@Serializable
data class NetworkDouList(
    val id: String = "",
    val title: String = "",
    val uri: String = "",
    @SerialName("url")
    val urlField: String = "",
    @SerialName("alt")
    val altField: String = "",
    val type: String = "doulist",
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    @SerialName("cover_url")
    val coverUrl: String = "",
    val intro: String = "",
    @SerialName("is_followed")
    val isFollowed: Boolean = false,
    @SerialName("playable_count")
    val playableCount: Int? = null,
    @SerialName("create_time")
    val createTime: String = "",
    val owner: NetworkUser = NetworkUser(),
    val category: String = "",
    @SerialName("is_merged_cover")
    val isMergedCover: Boolean = false,
    @SerialName("followers_count")
    val followersCount: Int = 0,
    @SerialName("is_private")
    val isPrivate: Boolean = false,
    @SerialName("update_time")
    val updateTime: String = "",
    val tags: List<String>? = null,
    @SerialName("header_bg_image")
    val headerBgImage: String? = null,
    @SerialName("doulist_type")
    val doulistType: String = "",
    @SerialName("done_count")
    val doneCount: Int = 0,
    @SerialName("color_scheme")
    val colorScheme: NetworkColorScheme? = null,
    @SerialName("items_count")
    val itemCount: Int = 0,
    @SerialName("is_sys_private")
    val isSysPrivate: Boolean = false,
    @SerialName("list_type")
    val listType: String = "",
) {
    val alt: String
        get() = altField.ifBlank { urlField }
}

@Serializable
data class NetworkDouListItem(
    val id: String = "",
    val type: String = "",
    @SerialName("create_time")
    @Serializable(with = DoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime = LocalDateTime.now(),
    val uri: String = "",
    @SerialName("target_id")
    val targetId: String = "",
    val title: String = "",
    val subtitle: String = "",
    @SerialName("cover_url")
    val coverUrl: String = "",
    val comment: String = "",
    val rating: NetworkRating? = null,
)

@Serializable
data class NetworkDouLists(
    val count: Int = 0,
    @SerialName("has_play_lists")
    val hasPlayLists: Boolean = false,
    val start: Int = 0,
    val user: NetworkUser = NetworkUser(),
    @SerialName("doulists")
    val douLists: List<NetworkDouList> = emptyList(),
    @SerialName("has_podcast_lists")
    val hasPodcastLists: Boolean = false,
    val total: Int = 0,
    @SerialName("has_read_lists")
    val hasReadLists: Boolean = false,
)

@Serializable
data class NetworkItemDouList(
    val id: String = "",
    val title: String = "",
    val uri: String = "",
    @SerialName("url")
    val urlField: String = "",
    @SerialName("alt")
    val altField: String = "",
    val type: String = "doulist",
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    @SerialName("cover_url")
    val coverUrl: String = "",
    @SerialName("is_followed")
    val isFollowed: Boolean = false,
    @SerialName("create_time")
    val createTime: String = "",
    val owner: NetworkUser = NetworkUser(),
    val category: String = "",
    @SerialName("is_merged_cover")
    val isMergedCover: Boolean? = null,
    @SerialName("followers_count")
    val followersCount: Int = 0,
    @SerialName("is_private")
    val isPrivate: Boolean = false,
    @SerialName("update_time")
    val updateTime: String = "",
    @SerialName("doulist_type")
    val doulistType: String? = null,
    @SerialName("done_count")
    val doneCount: Int? = null,
    @SerialName("items_count")
    val itemCount: Int = 0,
    @SerialName("is_sys_private")
    val isSysPrivate: Boolean? = null,
    @SerialName("list_type")
    val listType: String? = null,
    @SerialName("is_collected")
    val isCollected: Boolean = false,
) {
    val alt: String
        get() = altField.ifBlank { urlField }
}

@Serializable
data class NetworkItemDouLists(
    val count: Int = 0,
    val start: Int = 0,
    val total: Int = 0,
    @SerialName("doulists")
    val douLists: List<NetworkItemDouList> = emptyList(),
)

@Serializable
data class NetworkMyCollectedItemDouList(
    val id: String = "",
    val title: String = "",
    val uri: String = "",
    @SerialName("url")
    val urlField: String = "",
    @SerialName("alt")
    val altField: String = "",
    val type: String = "doulist",
    @SerialName("sharing_url")
    val sharingUrl: String = "",
    val owner: NetworkUser = NetworkUser(),
    val category: String = "",
    @SerialName("doulist_type")
    val doulistType: String? = null,
    @SerialName("list_type")
    val listType: String? = null,
) {
    val alt: String
        get() = altField.ifBlank { urlField }
}
