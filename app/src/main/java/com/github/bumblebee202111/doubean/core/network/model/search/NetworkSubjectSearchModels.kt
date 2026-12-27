package com.github.bumblebee202111.doubean.core.network.model.search

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import com.github.bumblebee202111.doubean.core.network.model.toRating
import com.github.bumblebee202111.doubean.model.subject.SearchResultSubjectItem
import com.github.bumblebee202111.doubean.model.subject.SubjectType
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NetworkSubjectSubTag(
    @SerialName("type_name")
    @JsonNames("name")
    val name: String = "",
    val total: String = "",
    val type: String = "",
)

@Serializable
data class NetworkSearchSubjectTarget(
    val id: String = "",
    val title: String = "",
    val type: String = "",
    val uri: String = "",
    @SerialName("cover_url")
    val coverUrlField: String = "",
    val pic: NetworkPic? = null,
    val year: String? = null,
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
    val rating: NetworkRating? = null,
    @SerialName("has_linewatch")
    val hasLinewatch: Boolean? = null,
    @SerialName("controversy_reason")
    val controversyReason: String = "",
    val abstract: String? = null,
) {
    val coverUrl: String
        get() = coverUrlField.ifBlank { pic?.normal?.ifBlank { pic.large } ?: "" }
}

@Serializable
data class NetworkSearchSubjectItem(
    @SerialName("target_type")
    val targetType: String = "",
    val target: NetworkSearchSubjectTarget? = null,
    val id: String = "",
    val title: String = "",
    val type: String = "",
    val uri: String = "",
    @SerialName("cover_url")
    val coverUrlField: String = "",
    val pic: NetworkPic? = null,
    val year: String? = null,
    @SerialName("card_subtitle")
    val cardSubtitle: String = "",
    @SerialName("null_rating_reason")
    val nullRatingReason: String = "",
    val rating: NetworkRating? = null,
    @SerialName("has_linewatch")
    val hasLinewatch: Boolean? = null,
    @SerialName("controversy_reason")
    val controversyReason: String = "",
    val abstract: String? = null,
)

@Serializable
data class NetworkSubjectSearchResults(
    val banned: String = "",
    val subjects: SubjectsContainer = SubjectsContainer(),
    val items: List<NetworkSearchSubjectItem> = emptyList(),
    val types: List<NetworkSubjectSubTag>? = null,
) {
    @Serializable
    data class SubjectsContainer(
        val items: List<NetworkSearchSubjectItem> = emptyList(),
    )
}

fun List<NetworkSearchSubjectItem>.toSearchResultSubjectItems(): List<SearchResultSubjectItem> =
    mapNotNull { item ->
        val t = item.target
        val id = t?.id?.ifBlank { item.id } ?: item.id
        if (id.isBlank()) return@mapNotNull null
        val rawType = (t?.type?.ifBlank { item.targetType } ?: item.targetType.ifBlank { item.type })
        val nullReason = t?.nullRatingReason ?: item.nullRatingReason
        val rating = (t?.rating ?: item.rating).toRating(nullReason)
        val coverUrl = t?.coverUrl?.ifBlank { item.coverUrlField }
            ?: item.coverUrlField.ifBlank { item.pic?.normal?.ifBlank { item.pic.large } ?: "" }
        SearchResultSubjectItem(
            hasLinewatch = t?.hasLinewatch ?: item.hasLinewatch,
            controversyReason = t?.controversyReason ?: item.controversyReason,
            title = t?.title?.ifBlank { item.title } ?: item.title,
            abstract = t?.abstract ?: item.abstract,
            uri = t?.uri?.ifBlank { item.uri } ?: item.uri,
            coverUrl = coverUrl,
            year = t?.year ?: item.year,
            cardSubtitle = t?.cardSubtitle?.ifBlank { item.cardSubtitle } ?: item.cardSubtitle,
            id = id,
            nullRatingReason = nullReason,
            rating = rating,
            type = SubjectType.fromString(rawType),
        )
    }
