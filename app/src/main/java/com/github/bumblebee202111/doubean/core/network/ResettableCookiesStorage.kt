package com.github.bumblebee202111.doubean.core.network

import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.http.Cookie
import io.ktor.http.Url
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ResettableCookiesStorage @Inject constructor() : CookiesStorage {
    private val mutex = Mutex()
    private var delegate: AcceptAllCookiesStorage = AcceptAllCookiesStorage()

    override suspend fun get(requestUrl: Url): List<Cookie> =
        mutex.withLock { delegate.get(requestUrl) }

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
        mutex.withLock { delegate.addCookie(requestUrl, cookie) }
    }

    suspend fun clear() {
        mutex.withLock {
            delegate.close()
            delegate = AcceptAllCookiesStorage()
        }
    }

    override fun close() {
        delegate.close()
    }
}
