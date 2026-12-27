package com.github.bumblebee202111.doubean.core.network.model

import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import com.github.bumblebee202111.doubean.model.subject.MySubject
import com.github.bumblebee202111.doubean.model.subject.MySubjectStatus
import com.github.bumblebee202111.doubean.model.subject.SubjectType
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private fun List<JsonElement>.extractCollectionKeys(): List<String> = mapNotNull { element ->
    when (element) {
        is JsonPrimitive -> element.contentOrNull?.takeIf(String::isNotBlank)
        is JsonObject -> element["key"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        else -> null
    }
}

@Serializable
data class NetworkSubjectCollection(
    val id: String = "",
    val title: String = "",
    val name: String = "",
    @SerialName("short_name")
    val shortNameField: String = "",
    @SerialName("subject_count")
    val subjectCount: Int = 0,
    @SerialName("total")
    val totalField: Int = 0,
) {
    val total: Int
        get() = if (totalField > 0) totalField else subjectCount

    val shortName: String
        get() = shortNameField.ifBlank { name.ifBlank { title } }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NetworkSubjectCollectionWithItems(
    val id: String = "",
    val type: String = "",
    val name: String = "",
    val items: List<NetworkSubjectWithRank> = emptyList(),
    @SerialName("header_bg_image")
    val headerBgImage: String? = null,
    @SerialName("background_color_scheme")
    @JsonNames("color_scheme")
    val colorScheme: NetworkBackgroundColorScheme? = null,
)

@Serializable
data class NetworkSubjectCollectionItemsResponse(
    val count: Int = 0,
    val start: Int = 0,
    val total: Int = 0,
    @SerialName("subject_collection_items")
    val items: List<NetworkSubjectWithRankAndInterest> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NetworkBookVersionsResponse(
    val total: Int = 0,
    @SerialName("versions")
    @JsonNames("books")
    val books: List<NetworkBook> = emptyList(),
)

@Serializable
data class NetworkUserProfileSubjects(
    val subjects: List<Category> = emptyList(),
) {
    @Serializable
    data class Category(
        val type: String = "",
        val name: String = "",
        val interests: List<StatusItem> = emptyList(),
    )

    @Serializable
    data class StatusItem(
        val status: String = "unmark",
        val count: Int = 0,
        @SerialName("title_eng")
        val titleEng: String = "",
        val title: String = "",
        @SerialName("cover_url")
        val coverUrl: String? = null,
        val subject: StatusSubject? = null,
    )

    @Serializable
    data class StatusSubject(
        @SerialName("cover_url")
        val coverUrl: String? = null,
        val pic: NetworkPic? = null,
    )
}

fun NetworkUserProfileSubjects.toMySubjects(): List<MySubject> =
    subjects.mapNotNull { category ->
        val type = SubjectType.fromString(category.type)
        if (type == SubjectType.UNSUPPORTED) return@mapNotNull null
        MySubject(
            name = category.name,
            type = type,
            interests = category.interests.map { item ->
                val resolvedCover = item.coverUrl?.takeIf(String::isNotBlank)
                    ?: item.subject?.coverUrl?.takeIf(String::isNotBlank)
                    ?: item.subject?.pic?.normal?.takeIf(String::isNotBlank)
                    ?: item.subject?.pic?.large?.takeIf(String::isNotBlank)
                MySubjectStatus(
                    status = NetworkSubjectInterestStatus.of(item.status).toSubjectInterestStatus(),
                    count = item.count,
                    titleEng = item.titleEng,
                    title = item.title,
                    subjectCoverUrl = resolvedCover,
                )
            }
        )
    }

@Serializable
data class NetworkSubjectModules(
    val modules: List<NetworkSubjectModule> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("key")
sealed class NetworkSubjectModule {
    @Serializable
    @SerialName("selected_collections")
    data class SelectedCollections(
        val data: Data = Data(),
    ) : NetworkSubjectModule() {
        @Serializable
        data class Data(
            @SerialName("selected_collections")
            val selectedCollections: List<NetworkSubjectCollectionWithItems> = emptyList(),
        )
    }

    @Serializable
    @SerialName("subject_unions")
    data class SubjectUnions(
        val data: List<UnionItem> = emptyList(),
    ) : NetworkSubjectModule() {
        @Serializable
        data class UnionItem(
            val title: String = "",
            @SerialName("collections")
            @JsonNames("collection_keys")
            val rawCollections: List<JsonElement> = emptyList(),
        ) {
            val collectionKeys: List<String>
                get() = rawCollections.extractCollectionKeys()
        }
    }

    @Serializable
    @SerialName("subject_union")
    data class SubjectUnion(
        val data: UnionData = UnionData(),
    ) : NetworkSubjectModule() {
        @Serializable
        data class UnionData(
            val title: String = "",
            @SerialName("collections")
            @JsonNames("collection_keys")
            val rawCollections: List<JsonElement> = emptyList(),
        ) {
            val collectionKeys: List<String>
                get() = rawCollections.extractCollectionKeys()
        }
    }

    @Serializable
    @SerialName("subject_collection_boards")
    data class SubjectCollectionBoards(
        @SerialName("module_name")
        val moduleName: String = "",
        val data: Data = Data(),
    ) : NetworkSubjectModule() {
        @Serializable
        data class Data(
            @SerialName("subject_collection_boards")
            val subjectCollectionBoards: List<Board> = emptyList(),
        )

        @Serializable
        data class Board(
            @SerialName("subject_collection")
            val subjectCollection: NetworkSubjectCollection = NetworkSubjectCollection(),
            val items: List<NetworkSubjectWithInterest> = emptyList(),
        )
    }

    @Serializable
    data class SubjectOtherModule(
        @SerialName("module_name")
        val moduleName: String = "",
    ) : NetworkSubjectModule()
}
