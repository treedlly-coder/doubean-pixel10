package com.github.bumblebee202111.doubean.core.network.api

import com.github.bumblebee202111.doubean.core.network.FrodoApiConfig
import com.github.bumblebee202111.doubean.core.network.model.NetworkUserProfileSubjects
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkUser
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkUserDetail
import com.github.bumblebee202111.doubean.core.network.model.profile.NetworkProfileCommunityContribution
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkUserSubjectInterestsResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserApiService @Inject constructor(
    private val httpClient: HttpClient,
) {
    private val base = FrodoApiConfig.FRODO_BASE_URL

    suspend fun getUserBasicOnly(userId: String): NetworkUser =
        httpClient.get("${base}user/$userId").body()

    suspend fun getUser(userId: String): NetworkUserDetail =
        httpClient.get("${base}user/$userId").body()

    suspend fun getUserCommunityContribution(userId: String): NetworkProfileCommunityContribution =
        httpClient.get("${base}user/$userId/community_contribution").body()

    suspend fun getUserProfileSubjects(userId: String): NetworkUserProfileSubjects =
        httpClient.get("${base}user/$userId/profile_subjects").body()

    suspend fun getUserSubjectInterests(
        userId: String,
        type: String,
        status: String?,
        start: Int,
        count: Int,
    ): NetworkUserSubjectInterestsResponse =
        httpClient.get("${base}user/$userId/interests") {
            parameter("type", type)
            if (!status.isNullOrBlank()) {
                parameter("status", status)
            }
            parameter("start", start)
            parameter("count", count)
        }.body()
}
