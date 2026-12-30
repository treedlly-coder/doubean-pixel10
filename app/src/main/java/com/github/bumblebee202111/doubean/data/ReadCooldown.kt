package com.github.bumblebee202111.doubean.data

import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// Only anonymous catalog reads participate. No cookies, query strings or disk state.
internal class ReadCooldown(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val denied = linkedMapOf<String,Long>()
    private var global: Long? = null
    private var challenge = false

    @Synchronized fun check(url: String) {
        val at = now()
        global?.let { until ->
            if (until > at) {
                if (challenge) throw SiteCheck()
                throw CatalogHttp(429)
            }
            global = null
        }
        val path = url.substringBefore('?')
        val until = denied[path] ?: return
        if (at < until) throw CatalogHttp(403)
        denied.remove(path)
    }

    @Synchronized fun record(url: String, error: IOException, retryAfter: String? = null) {
        if (!error.accessLimited()) return
        val at = now()
        val seconds = retryAfter?.trim()?.let { raw ->
            raw.toLongOrNull() ?: runCatching {
                ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond() -
                    System.currentTimeMillis() / 1000 + 1
            }.getOrNull()
        }
        val until = at + (seconds ?: 60L).coerceIn(30L, 86_400L) * 1000
        if (error is CatalogHttp && error.status == 403) {
            val path = url.substringBefore('?')
            denied[path] = maxOf(denied[path] ?: until, until)
            if (denied.size > 32) denied.remove(denied.keys.first())
        } else {
            if (global == null || at >= requireNotNull(global)) challenge = false
            challenge = challenge || error is SiteCheck
            global = maxOf(global ?: until, until)
        }
    }
}
