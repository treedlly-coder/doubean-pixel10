package com.github.bumblebee202111.doubean.core.network

import android.util.Base64
import com.github.bumblebee202111.doubean.security.hmacSha1
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal object FrodoApiConfig {
    const val FRODO_HOST = "frodo.douban.com"
    const val FRODO_BASE_URL = "https://frodo.douban.com/api/v2/"
    const val OAUTH_TOKEN_URL = "https://frodo.douban.com/service/auth2/token"
    const val ACCOUNTS_BASE_URL = "https://accounts.douban.com/j/app/login/"

    const val API_KEY = "0dad551ec0f84ed02907ff5c42e8ec70"
    const val API_SECRET = "9e8bb54dc3288cdf"
    const val HMAC_KEY = "bf7dddc7c9cfe6f7"
    const val REDIRECT_URI = "douban://partial/auth"
    const val CHANNEL = "Google_Play"

    fun signRequest(
        method: String,
        encodedPath: String,
        accessToken: String?,
        timestampSeconds: Long,
    ): String {
        val normalizedPath = encodedPath.trimEnd('/').ifEmpty { "/" }
        val urlEncodedPath = URLEncoder.encode(normalizedPath, StandardCharsets.UTF_8.name())
        val canonical = buildList {
            add(method.uppercase())
            add(urlEncodedPath)
            if (!accessToken.isNullOrBlank()) {
                add(accessToken)
            }
            add(timestampSeconds.toString())
        }.joinToString("&")

        val digest = canonical.toByteArray(StandardCharsets.UTF_8)
            .hmacSha1(HMAC_KEY.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}
