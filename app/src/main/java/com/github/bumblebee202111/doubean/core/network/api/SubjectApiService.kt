package com.github.bumblebee202111.doubean.core.network.api

import com.github.bumblebee202111.doubean.core.network.FrodoApiConfig
import com.github.bumblebee202111.doubean.core.network.model.NetworkBookVersionsResponse
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectCollection
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectCollectionItemsResponse
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectModules
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPhotoList
import com.github.bumblebee202111.doubean.core.network.model.search.NetworkSubjectSearchResults
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkBookDetail
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkCreditList
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkMovieDetail
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkMusicDetail
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkRecommend
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkRecommendList
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkRecommendSubject
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkReviewDetail
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkSubjectInterest
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkSubjectInterestWithSubject
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkSubjectInterestWithUserList
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkSubjectReviewList
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkTvDetail
import com.github.bumblebee202111.doubean.core.network.model.subject.elessar.NetworkElessarSubject
import com.github.bumblebee202111.doubean.core.network.util.SubjectDeserializationUtil
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SubjectApiService @Inject constructor(
    private val httpClient: HttpClient,
    private val json: Json,
) {
    private val base = FrodoApiConfig.FRODO_BASE_URL

    suspend fun getMovie(subjectId: String): NetworkMovieDetail =
        httpClient.get("${base}movie/$subjectId").body()

    suspend fun getTv(subjectId: String): NetworkTvDetail =
        httpClient.get("${base}tv/$subjectId").body()

    suspend fun getBook(subjectId: String): NetworkBookDetail =
        httpClient.get("${base}book/$subjectId").body()

    suspend fun getMusic(subjectId: String): NetworkMusicDetail =
        httpClient.get("${base}music/$subjectId").body()

    suspend fun getMoviePhotos(subjectId: String, count: Int = 20): NetworkPhotoList =
        httpClient.get("${base}movie/$subjectId/photos") {
            parameter("count", count)
        }.body()

    suspend fun getTvPhotos(subjectId: String, count: Int = 20): NetworkPhotoList =
        httpClient.get("${base}tv/$subjectId/photos") {
            parameter("count", count)
        }.body()

    suspend fun getSubjectCredits(subjectType: String, subjectId: String): NetworkCreditList =
        httpClient.get("${base}$subjectType/$subjectId/credits").body()

    suspend fun getSubjectRelatedItems(
        subjectType: String,
        subjectId: String,
    ): NetworkRecommendList {
        val rawText = httpClient.get("${base}$subjectType/$subjectId/recommendations").bodyAsText()
        val root = json.parseToJsonElement(rawText)
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["subjects"] ?: root["items"]) as? JsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        val mapped = array.map { element ->
            val obj = element as? JsonObject ?: return@map NetworkRecommend.Other
            val targetObj = obj["subject"] as? JsonObject ?: obj
            val typeStr = targetObj["type"]?.jsonPrimitive?.content
            if (SubjectDeserializationUtil.isSubjectType(typeStr)) {
                runCatching {
                    NetworkRecommend.Subject(
                        json.decodeFromJsonElement<NetworkRecommendSubject>(targetObj)
                    )
                }.getOrDefault(NetworkRecommend.Other)
            } else {
                NetworkRecommend.Other
            }
        }
        return NetworkRecommendList(subjects = mapped)
    }

    suspend fun getSubjectReviews(
        subjectType: String,
        subjectId: String,
        count: Int = 20,
    ): NetworkSubjectReviewList =
        httpClient.get("${base}$subjectType/$subjectId/reviews") {
            parameter("count", count)
        }.body()

    suspend fun getSubjectModules(subjectType: String): NetworkSubjectModules =
        httpClient.get("${base}$subjectType/modules").body()

    suspend fun getBookVersions(subjectId: String, count: Int = 20): NetworkBookVersionsResponse =
        httpClient.get("${base}book/$subjectId/versions") {
            parameter("count", count)
        }.body()

    suspend fun getReview(reviewId: String): NetworkReviewDetail =
        httpClient.get("${base}review/$reviewId").body()

    suspend fun getElessarSubject(subjectId: String): NetworkElessarSubject =
        httpClient.get("${base}elessar/subject/$subjectId").body()

    suspend fun getSubjectCollection(id: String): NetworkSubjectCollection =
        httpClient.get("${base}subject_collection/$id").body()

    suspend fun getSubjectCollectionItems(
        collectionId: String,
        start: Int,
        count: Int,
    ): NetworkSubjectCollectionItemsResponse =
        httpClient.get("${base}subject_collection/$collectionId/items") {
            parameter("start", start)
            parameter("count", count)
        }.body()

    suspend fun searchSubjects(
        q: String,
        type: String? = null,
    ): NetworkSubjectSearchResults {
        val result: NetworkSubjectSearchResults = httpClient.get("${base}search/subjects") {
            parameter("q", q)
            if (!type.isNullOrBlank()) {
                parameter("type", type)
            }
        }.body()
        return if (result.subjects.items.isEmpty() && result.items.isNotEmpty()) {
            result.copy(subjects = NetworkSubjectSearchResults.SubjectsContainer(items = result.items))
        } else {
            result
        }
    }

    suspend fun addSubjectToInterests(
        type: String,
        id: String,
        newStatus: String,
        rating: Int? = null,
    ): NetworkSubjectInterestWithSubject =
        httpClient.submitForm(
            url = "${base}$type/$id/$newStatus",
            formParameters = parameters {
                if (rating != null && rating > 0) {
                    append("rating", rating.toString())
                }
                append("sync_douban", "0")
            }
        ).body()

    suspend fun unmarkSubject(
        type: String,
        id: String,
    ): NetworkSubjectInterest =
        httpClient.submitForm(
            url = "${base}$type/$id/unmark",
            formParameters = parameters {}
        ).body()

    suspend fun getSubjectFollowingHotInterests(
        type: String,
        id: String,
        status: String,
        count: Int = 10,
    ): NetworkSubjectInterestWithUserList =
        httpClient.get("${base}$type/$id/interests") {
            parameter("status", status)
            parameter("following", 1)
            parameter("count", count)
        }.body()

    suspend fun getSubjectHotInterests(
        type: String,
        id: String,
        status: String,
        count: Int = 10,
    ): NetworkSubjectInterestWithUserList =
        httpClient.get("${base}$type/$id/interests") {
            parameter("status", status)
            parameter("order_by", "hot")
            parameter("count", count)
        }.body()
}
