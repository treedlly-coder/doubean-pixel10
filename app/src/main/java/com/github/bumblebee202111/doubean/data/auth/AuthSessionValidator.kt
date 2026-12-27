package com.github.bumblebee202111.doubean.data.auth

import com.github.bumblebee202111.doubean.core.network.api.NetworkAuthTokenResponse
import com.github.bumblebee202111.doubean.model.auth.AuthSession
import java.time.Instant

internal object AuthSessionValidator {
    fun fromLoginResponse(
        response: NetworkAuthTokenResponse,
        nowEpochSeconds: Long = Instant.now().epochSecond,
    ): AuthSession {
        val accessToken = response.accessToken.trim()
        val refreshToken = response.refreshToken.trim()
        val userId = response.doubanUserId.trim()

        require(accessToken.isNotEmpty()) { "Missing access_token in login response" }
        require(refreshToken.isNotEmpty()) { "Missing refresh_token in login response" }
        require(userId.isNotEmpty()) { "Missing douban_user_id in login response" }

        return AuthSession(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            userName = response.doubanUserName?.takeIf(String::isNotBlank),
            expiresAtEpochSeconds = response.expiresIn
                .takeIf { it > 0L }
                ?.let { nowEpochSeconds + it },
            lastRefreshTimeSeconds = nowEpochSeconds,
        )
    }

    fun fromRefreshResponse(
        response: NetworkAuthTokenResponse,
        current: AuthSession,
        nowEpochSeconds: Long = Instant.now().epochSecond,
    ): AuthSession {
        val accessToken = response.accessToken.trim()
        val effectiveRefreshToken = response.refreshToken.trim().ifEmpty { current.refreshToken.trim() }
        val effectiveUserId = response.doubanUserId.trim().ifEmpty { current.userId.trim() }

        require(accessToken.isNotEmpty()) { "Missing access_token in refresh response" }
        require(effectiveRefreshToken.isNotEmpty()) { "Missing refresh_token after refresh" }
        require(effectiveUserId.isNotEmpty()) { "Missing userId after refresh" }

        return AuthSession(
            userId = effectiveUserId,
            accessToken = accessToken,
            refreshToken = effectiveRefreshToken,
            userName = response.doubanUserName?.takeIf(String::isNotBlank) ?: current.userName,
            expiresAtEpochSeconds = response.expiresIn
                .takeIf { it > 0L }
                ?.let { nowEpochSeconds + it },
            lastRefreshTimeSeconds = nowEpochSeconds,
        )
    }
}
