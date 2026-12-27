package com.github.bumblebee202111.doubean.model.auth

import kotlinx.serialization.Serializable

@Serializable
data class AuthSession(
    val userId: String,
    val accessToken: String,
    val refreshToken: String,
    val userName: String? = null,
    val expiresAtEpochSeconds: Long? = null,
    val lastRefreshTimeSeconds: Long = 0L,
)
