package com.github.bumblebee202111.doubean.core.network.api

import com.github.bumblebee202111.doubean.core.network.FrodoApiConfig
import com.github.bumblebee202111.doubean.model.auth.CaptchaSolution
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.http.parameters
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class NetworkAuthTokenResponse(
    @SerialName("access_token")
    val accessToken: String = "",
    @SerialName("refresh_token")
    val refreshToken: String = "",
    @SerialName("douban_user_id")
    val doubanUserId: String = "",
    @SerialName("douban_user_name")
    val doubanUserName: String? = null,
    @SerialName("expires_in")
    val expiresIn: Long = 0L,
)

@Serializable
data class NetworkPhoneVerificationResponse(
    val status: String = "",
    val message: String = "",
    val description: String = "",
    val payload: Payload? = null,
) {
    @Serializable
    data class Payload(
        @SerialName("tc_app_id")
        val tcAppId: String? = null,
        @SerialName("touch_cap_url")
        val touchCapUrl: String? = null,
    )

    val effectiveDescription: String
        get() = description.ifBlank { message }
}

@Singleton
class AuthApiService @Inject constructor(
    private val httpClient: HttpClient,
) {
    suspend fun loginWithPassword(
        username: String,
        password: String,
    ): NetworkAuthTokenResponse =
        httpClient.submitForm(
            url = FrodoApiConfig.OAUTH_TOKEN_URL,
            formParameters = parameters {
                append("client_id", FrodoApiConfig.API_KEY)
                append("client_secret", FrodoApiConfig.API_SECRET)
                append("redirect_uri", FrodoApiConfig.REDIRECT_URI)
                append("grant_type", "password")
                append("username", username)
                append("password", password)
            }
        ).body()

    suspend fun refreshToken(
        refreshToken: String,
    ): NetworkAuthTokenResponse =
        httpClient.submitForm(
            url = FrodoApiConfig.OAUTH_TOKEN_URL,
            formParameters = parameters {
                append("client_id", FrodoApiConfig.API_KEY)
                append("client_secret", FrodoApiConfig.API_SECRET)
                append("redirect_uri", FrodoApiConfig.REDIRECT_URI)
                append("grant_type", "refresh_token")
                append("refresh_token", refreshToken)
            }
        ).body()

    suspend fun requestPhoneCode(
        userId: String,
        captchaSolution: CaptchaSolution?,
    ): NetworkPhoneVerificationResponse =
        httpClient.submitForm(
            url = "${FrodoApiConfig.ACCOUNTS_BASE_URL}request_phone_code",
            formParameters = parameters {
                append("user_id", userId)
                if (captchaSolution != null) {
                    append("ticket", captchaSolution.ticket)
                    append("randstr", captchaSolution.randstr)
                    append("tc_app_id", captchaSolution.tcAppId)
                }
            }
        ).body()

    suspend fun verifyPhoneCode(
        userId: String,
        phoneCode: String,
        captchaSolution: CaptchaSolution?,
    ): NetworkPhoneVerificationResponse =
        httpClient.submitForm(
            url = "${FrodoApiConfig.ACCOUNTS_BASE_URL}verify_phone_code",
            formParameters = parameters {
                append("user_id", userId)
                append("code", phoneCode)
                if (captchaSolution != null) {
                    append("ticket", captchaSolution.ticket)
                    append("randstr", captchaSolution.randstr)
                    append("tc_app_id", captchaSolution.tcAppId)
                }
            }
        ).body()
}
