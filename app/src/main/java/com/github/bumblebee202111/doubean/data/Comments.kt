package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

internal data class ShortComment(
    val id: String, val author: String, val body: String, val date: String, val stars: Int, val votes: Int, val time:String="", val spoiler:Boolean=false, val avatar:String?=null
)
internal data class CommentPage(val rows: List<ShortComment>, val next: Int?)

internal object Comments {
    suspend fun load(title: Title, start: Int, latest:Boolean=false): CommentPage = withContext(Dispatchers.IO) {
        require(title.id.matches(Regex("[0-9]{1,16}")) && start >= 0)
        val kind = title.section.name.lowercase()
        val url = "https://m.douban.com/rexxar/api/v2/$kind/${title.id}/interests?start=$start&count=20&order_by=${if(latest) "latest" else "hot"}"
        parse(Catalog.get(url, "https://m.douban.com/$kind/subject/${title.id}/"), start)
    }

    const val GOOD=6
    const val POOR=7
    private val blankLines = Regex("""\n[ \t]*(?:\n[ \t]*)+""")
    internal fun paragraphs(text: String): String =
        text.replace("\r\n","\n").replace('\r','\n').replace(blankLines,"\n\n").trim()

    private val warnings = listOf("剧透","剧洩","剧泄","泄底","劇透","剧 透","涉及结局","结局是","透露关键情节","spoiler")
    fun spoiler(body: String) = warnings.any { body.contains(it, ignoreCase = true) }

    private val ShortComment.stamp get()=time.ifBlank { date }.replace('T',' ')
    fun newestFirst(rows: List<ShortComment>): Boolean {
        var previous: String? = null
        for (row in rows) {
            val stamp = row.stamp
            if (stamp.length < 10 || (previous != null && previous < stamp)) return false
            previous = stamp
        }
        return previous != null
    }

    // A moving page boundary may repeat an edited comment. Preserve its position
    // but replace its text and spoiler flag rather than reusing stale consent.
    fun merge(existing: List<ShortComment>, incoming: List<ShortComment>): List<ShortComment> {
        if (incoming.isEmpty()) return existing
        val rows = LinkedHashMap<String, ShortComment>(existing.size + incoming.size)
        for (row in existing) rows[row.id] = row
        for (row in incoming) rows[row.id] = row
        return rows.values.toList()
    }

    // Only the active tab's loaded, de-duplicated rows contribute to these counts.
    fun counts(rows: List<ShortComment>): IntArray {
        val result = IntArray(POOR + 1)
        result[0] = rows.size
        for (row in rows) if (row.stars in 1..5) result[row.stars]++
        result[GOOD] = result[4] + result[5]
        result[POOR] = result[1] + result[2]
        return result
    }

    fun filtered(rows:List<ShortComment>,stars:Int,recent:Boolean):List<ShortComment> {
        val selected=when(stars) {
            0 -> rows
            GOOD -> rows.filter { it.stars in 4..5 }
            POOR -> rows.filter { it.stars in 1..2 }
            else -> rows.filter { it.stars==stars }
        }
        return if (recent) selected.sortedByDescending { it.stamp } else selected
    }

    fun parse(raw: String, start: Int): CommentPage {
        require(start >= 0)
        val data = JSONObject(raw)
        data.checkCatalogAccess()
        if (data.optInt("code",0)!=0) throw CatalogHttp(data.optInt("code"))
        val source = data.optJSONArray("interests") ?: throw IOException("Missing interests")
        if (data.optInt("start", start) != start) throw IOException("Unexpected offset")
        val rows = buildList {
            for (i in 0 until source.length()) {
                val row = source.optJSONObject(i) ?: continue
                val body = paragraphs(row.field("comment"))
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
                    body, row.field("create_time").take(10), stars, row.optInt("vote_count",0).coerceAtLeast(0),
                    row.field("create_time").take(19),row.optBoolean("is_spoiler") || row.optBoolean("spoiler") ||
                        row.optInt("is_spoiler")==1 || row.optInt("spoiler")==1 || spoiler(body),
                    row.optJSONObject("user")?.let { user ->
                        stillUrl(user.field("avatar")) ?: stillUrl(user.field("large_avatar"))
                    }))
            }
        }.distinctBy { it.id }
        if (source.length() > Int.MAX_VALUE - start) throw IOException("Invalid comment offset")
        val end = start + source.length()
        val total = data.optInt("total", -1)
        val more = if (total >= 0) end < total else source.length() >= 20
        if (source.length() > 0 && rows.isEmpty()) throw IOException("Missing comments")
        return CommentPage(rows, end.takeIf { more && it > start })
    }
}
