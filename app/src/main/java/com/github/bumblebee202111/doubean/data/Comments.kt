package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

internal data class ShortComment(
    val id: String, val author: String, val body: String, val date: String, val stars: Int, val votes: Int
)
internal data class CommentPage(val rows: List<ShortComment>, val next: Int?)

internal object Comments {
    suspend fun load(title: Title, start: Int): CommentPage = withContext(Dispatchers.IO) {
        require(title.id.matches(Regex("[0-9]{1,16}")) && start >= 0)
        val kind = title.section.name.lowercase()
        val url = "https://m.douban.com/rexxar/api/v2/$kind/${title.id}/interests?start=$start&count=20&order_by=hot"
        parse(Catalog.get(url, "https://m.douban.com/$kind/subject/${title.id}/"), start)
    }

    fun parse(raw: String, start: Int): CommentPage {
        val data = JSONObject(raw)
        val source = data.optJSONArray("interests") ?: throw IOException("Missing interests")
        if (data.optInt("start", start) != start) throw IOException("Unexpected offset")
        val rows = buildList {
            for (i in 0 until source.length()) {
                val row = source.optJSONObject(i) ?: continue
                val body = row.field("comment")
                val id = row.optString("id", "").trim()
                if (body.isBlank() || id.isBlank() || id == "null") continue
                val rating = row.optJSONObject("rating")
                val max = rating?.optInt("max", 5) ?: 5
                val value = rating?.optInt("value", 0) ?: 0
                val stars = when {
                    max == 5 && value in 1..5 -> value
                    max == 10 && value in 2..10 && value % 2 == 0 -> value / 2
                    else -> 0
                }
                add(ShortComment(id, row.optJSONObject("user")?.field("name").orEmpty().ifBlank { "豆瓣用户" },
                    body, row.field("create_time").take(10), stars, row.optInt("vote_count",0).coerceAtLeast(0)))
            }
        }.distinctBy { it.id }
        val end = start + source.length()
        val total = data.optInt("total", -1)
        val more = if (total >= 0) end < total else source.length() >= 20
        if (source.length() > 0 && rows.isEmpty()) throw IOException("Missing comments")
        return CommentPage(rows, end.takeIf { more && it > start })
    }
}
