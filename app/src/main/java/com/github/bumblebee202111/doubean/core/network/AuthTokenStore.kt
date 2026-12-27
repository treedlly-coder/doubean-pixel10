package com.github.bumblebee202111.doubean.core.network

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthTokenStore @Inject constructor() {
    @Volatile
    var accessToken: String? = null
        private set

    @Volatile
    var onUnauthorized: (suspend (failedToken: String) -> String?)? = null

    fun updateToken(token: String?) {
        accessToken = token?.takeIf { it.isNotBlank() }
    }
}
