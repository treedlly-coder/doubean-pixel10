package com.github.bumblebee202111.doubean.data.auth

import com.github.bumblebee202111.doubean.core.network.api.NetworkAuthTokenResponse
import com.github.bumblebee202111.doubean.model.auth.AuthSession
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthSessionValidatorTest {

    @Test
    fun fromRefreshResponse_preservesExistingRefreshTokenWhenOmittedByServer() {
        val current = AuthSession(
            userId = "123456",
            accessToken = "old_access",
            refreshToken = "persisted_refresh",
            userName = "Alice",
            expiresAtEpochSeconds = 1_700_000_000L,
            lastRefreshTimeSeconds = 1_699_990_000L,
        )
        val response = NetworkAuthTokenResponse(
            accessToken = "new_access_token",
            refreshToken = "",
            doubanUserId = "",
            doubanUserName = null,
            expiresIn = 3600L,
        )

        val refreshed = AuthSessionValidator.fromRefreshResponse(
            response = response,
            current = current,
            nowEpochSeconds = 1_800_000_000L,
        )

        assertEquals("new_access_token", refreshed.accessToken)
        assertEquals("persisted_refresh", refreshed.refreshToken)
        assertEquals("123456", refreshed.userId)
        assertEquals("Alice", refreshed.userName)
        assertEquals(1_800_003_600L, refreshed.expiresAtEpochSeconds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun fromRefreshResponse_rejectsBlankAccessToken() {
        val current = AuthSession(
            userId = "123456",
            accessToken = "old_access",
            refreshToken = "persisted_refresh",
        )
        AuthSessionValidator.fromRefreshResponse(
            response = NetworkAuthTokenResponse(accessToken = "   "),
            current = current,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun fromLoginResponse_rejectsBlankRefreshToken() {
        AuthSessionValidator.fromLoginResponse(
            NetworkAuthTokenResponse(
                accessToken = "valid_access",
                refreshToken = "",
                doubanUserId = "123456",
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun fromLoginResponse_rejectsBlankUserId() {
        AuthSessionValidator.fromLoginResponse(
            NetworkAuthTokenResponse(
                accessToken = "valid_access",
                refreshToken = "valid_refresh",
                doubanUserId = "",
            )
        )
    }
}
