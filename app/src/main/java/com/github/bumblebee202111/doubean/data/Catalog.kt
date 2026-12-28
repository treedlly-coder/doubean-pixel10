package com.github.bumblebee202111.doubean.data

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.json.JSONArray
import org.jsoup.Jsoup
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class Section(val title: String, val label: String, val site: String, val listId: String) {
    MOVIE("电影", "正在热映", "movie", "movie_showing"),
    TV("电视剧", "热门剧集", "movie", "tv_hot"),
    BOOK("图书", "新书速递", "book", "");
    val browse get() = when (this) {
        MOVIE -> "https://movie.douban.com/explore"
        TV -> "https://movie.douban.com/tv/"
        BOOK -> "https://book.douban.com/latest"
    }
    fun searchPage(query: String): String {
        val cat = if (this == BOOK) "1001" else "1002"
        return "https://www.douban.com/search?cat=$cat&q=" + encode(query)
    }
}

private fun encode(q: String): String = URLEncoder.encode(q, "UTF-8")
data class Title(val id: String, val title: String, val image: String?, val note: String, val section: Section) {
    val page get() = "https://${section.site}.douban.com/subject/$id/"
}

object Catalog {
    private val client by lazy {
        OkHttpClient.Builder().callTimeout(13, TimeUnit.SECONDS).build()
    }

    internal suspend fun get(url: String, referer: String): String =
        suspendCancellableCoroutine { result ->
            val call = client.newCall(Request.Builder().url(url).header("Referer", referer).build())
            result.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { result.resumeWithException(e) }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.use {
                            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                            it.body.string()
                        }
                        result.resume(body)
                    } catch (e: IOException) {
                        result.resumeWithException(e)
                    }
                }
            })
        }

    suspend fun fetch(section: Section, query: String) = withContext(Dispatchers.IO) {
        val host = "https://${section.site}.douban.com"
        when {
            query.isNotEmpty() -> suggestions(section, get("$host/j/subject_suggest?q=" + encode(query), "$host/"))
            section == Section.BOOK -> books(get(section.browse, "$host/"))
            else -> {
                val path = if (section == Section.TV) "tv" else "movie"
                val url = "https://m.douban.com/rexxar/api/v2/subject_collection/${section.listId}/items?start=0&count=36"
                films(section, get(url, "https://m.douban.com/$path/"))
            }
        }.distinctBy { it.id }
    }

    private val idFormat = Regex("[0-9]{1,16}")
    private fun validId(id: String) = idFormat.matches(id)
    private fun image(url: String?) = url?.takeIf { it.startsWith("https://") }

    internal fun films(section: Section, raw: String): List<Title> = buildList {
        val array = JSONObject(raw).getJSONArray("subject_collection_items")
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val id = row.optString("id")
            val name = row.optString("title")
            if (!validId(id) || name.isBlank()) continue
            val score = row.optJSONObject("rating")?.optDouble("value", 0.0) ?: 0.0
            val pic = row.optJSONObject("pic")
            val cover = row.optJSONObject("cover")?.optString("url")
            add(Title(id, name, image(pic?.optString("normal")) ?: image(cover) ?: image(pic?.optString("large")),
                if (score > 0) "★ $score" else row.optString("year").takeUnless { it == "null" }.orEmpty(), section))
        }
    }

    internal fun suggestions(section: Section, raw: String): List<Title> = buildList {
        val array = JSONArray(raw)
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val url = row.optString("url")
            val id = row.optString("id")
            val name = row.optString("title")
            if (!validId(id) || name.isBlank()) continue
            val canonical = "https://${section.site}.douban.com/subject/$id"
            if (url.substringBefore('?').trimEnd('/') != canonical) continue
            val declared = row.optString("subtype")
            if ((declared == "tv" && section == Section.MOVIE) ||
                (declared == "movie" && section == Section.TV)) continue
            add(Title(id, name, image(row.optString("img")), row.optString("year"), section))
        }
    }

    internal fun books(raw: String): List<Title> = buildList {
        val doc = Jsoup.parse(raw, "https://book.douban.com/latest")
        val idPattern = Regex("""^https://book\.douban\.com/subject/(\d{1,16})/""")
        for (link in doc.select("li h2 a[href],li h3 a[href]")) {
            val id = idPattern.find(link.absUrl("href"))?.groupValues?.get(1) ?: continue
            val box = link.closest("li") ?: continue
            val img = box.selectFirst("img")
            val title = link.text().trim()
            if (title.isBlank()) continue
            val info = box.selectFirst(".color-lightgray, .pub, .subject-abstract")?.text().orEmpty()
            add(Title(id, title, image(img?.absUrl("data-original")) ?: image(img?.absUrl("src")),
                info.substringBefore('/').trim(), Section.BOOK))
        }
    }
}
