package com.github.bumblebee202111.doubean.data

import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.ByteString.Companion.encodeUtf8
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// Anonymous reads only. Hold no raw search text, cookies or disk state.
internal class ReadCooldown(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val denied = linkedMapOf<String,Long>()
    private var global: Long? = null
    private var challenge = false

    // Only vary by meaningful public query fields. Pagination never clears a denial.
    private fun scope(url: String): String {
        val path = url.substringBefore('?')
        val fields = when {
            path.endsWith("/search/subjects") -> listOf("type","q")
            path.endsWith("/search") || path.endsWith("/j/subject_suggest") -> listOf("q")
            path.endsWith("/recommend") -> listOf("tags","sort","score_range")
            else -> return path
        }
        val parsed = url.toHttpUrlOrNull() ?: return path
        val values = fields.joinToString("") { name ->
            val value = parsed.queryParameter(name).orEmpty()
            "${value.length}:$value"
        }
        return path + "#" + values.encodeUtf8().sha256().hex()
    }

    @Synchronized fun check(url: String) {
        val at = now()
        global?.let { until ->
            if (until > at) {
                if (challenge) throw SiteCheck()
                throw CatalogHttp(429)
            }
            global = null
        }
        val path = scope(url)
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
            val path = scope(url)
            denied[path] = maxOf(denied[path] ?: until, until)
            if (denied.size > 32) denied.remove(denied.keys.first())
        } else {
            if (global == null || at >= requireNotNull(global)) challenge = false
            challenge = challenge || error is SiteCheck
            global = maxOf(global ?: until, until)
        }
    }
}
