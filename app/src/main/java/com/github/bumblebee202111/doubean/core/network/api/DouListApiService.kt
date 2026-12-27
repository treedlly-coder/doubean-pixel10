package com.github.bumblebee202111.doubean.core.network.api

import com.github.bumblebee202111.doubean.core.network.FrodoApiConfig
import com.github.bumblebee202111.doubean.core.network.model.common.NetworkDouLists as NetworkDouListPostsResponse
import com.github.bumblebee202111.doubean.core.network.model.doulists.NetworkDouList
import com.github.bumblebee202111.doubean.core.network.model.doulists.NetworkDouListItem
import com.github.bumblebee202111.doubean.core.network.model.doulists.NetworkDouLists
import com.github.bumblebee202111.doubean.core.network.model.doulists.NetworkItemDouLists
import com.github.bumblebee202111.doubean.core.network.model.structure.NetworkCollectionItem
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.parameters
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DouListApiService @Inject constructor(
    private val httpClient: HttpClient,
) {
    private val base = FrodoApiConfig.FRODO_BASE_URL

    suspend fun getDouList(douListId: String): NetworkDouList =
        httpClient.get("${base}doulist/$douListId").body()

    suspend fun createDouList(title: String): NetworkDouList =
        httpClient.submitForm(
            url = "${base}doulist/create",
            formParameters = parameters {
                append("title", title)
            }
        ).body()

    suspend fun updateDouList(
        douListId: String,
        title: String,
        desc: String,
        isPrivate: Boolean,
        tags: String? = null,
    ): NetworkDouList =
        httpClient.submitForm(
            url = "${base}doulist/$douListId/update",
            formParameters = parameters {
                append("title", title)
                append("desc", desc)
                append("is_private", if (isPrivate) "1" else "0")
                if (!tags.isNullOrBlank()) {
                    append("tags", tags)
                }
            }
        ).body()

    suspend fun getDouListPosts(
        douListId: String,
        count: Int = 50,
    ): NetworkDouListPostsResponse =
        httpClient.get("${base}doulist/$douListId/posts") {
            parameter("count", count)
        }.body()

    suspend fun getUserOwnedDouLists(
        userId: String,
        publicOnly: Int,
        count: Int = 50,
    ): NetworkDouLists =
        httpClient.get("${base}user/$userId/owned_doulists") {
            parameter("public_only", publicOnly)
            parameter("count", count)
        }.body()

    suspend fun getUserDouListPosts(
        userId: String,
        count: Int = 50,
    ): NetworkDouListPostsResponse =
        httpClient.get("${base}user/$userId/doulist_posts") {
            parameter("count", count)
        }.body()

    suspend fun getItemAvailableDouLists(
        type: String,
        id: String,
        count: Int = 50,
    ): NetworkItemDouLists =
        httpClient.get("${base}$type/$id/doulists") {
            parameter("count", count)
        }.body()

    suspend fun collectItem(
        type: String,
        id: String,
        douListId: String,
    ): NetworkDouListItem =
        httpClient.submitForm(
            url = "${base}doulist/$douListId/add_item",
            formParameters = parameters {
                append("type", type)
                append("id", id)
            }
        ).body()

    suspend fun uncollectItem(
        type: String,
        id: String,
        douListId: String,
    ): NetworkCollectionItem =
        httpClient.submitForm(
            url = "${base}doulist/$douListId/remove_item",
            formParameters = parameters {
                append("type", type)
                append("id", id)
            }
        ).body()
}
