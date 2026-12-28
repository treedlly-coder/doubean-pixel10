package com.github.bumblebee202111.doubean.data

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
    BOOK("图书", "新书速递", "book", "book_latest"),
    MOVIE("电影", "正在热映", "movie", "movie_showing"),
    TV("电视剧", "热门剧集", "movie", "tv_hot");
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
data class Title(val id: String, val title: String, val image: String?, val note: String, val section: Section,
                 val subtitle: String = "", val alternatives: List<String> = emptyList(),
                 val score: String = "", val votes: Int = 0, val year: String = "") {
    val posters get() = (listOfNotNull(image) + alternatives).distinct()
    val page get() = "https://${section.site}.douban.com/subject/$id/"
}

internal class CatalogHttp(val status: Int) : IOException("HTTP $status")
internal class SiteCheck : IOException("Verification required")

internal fun JSONObject.field(key: String): String = (opt(key) as? String)?.trim().orEmpty()

internal fun JSONObject.publicScore(): String {
    val value = optJSONObject("rating")?.optDouble("value",0.0) ?: 0.0
    return if (value > 0 && value <= 10) value.toString() else ""
}

internal fun JSONObject.votes() = optJSONObject("rating")?.optInt("count",0)?.coerceAtLeast(0) ?: 0

object Catalog {
    private val client by lazy {
        OkHttpClient.Builder().callTimeout(13, TimeUnit.SECONDS).build()
    }

    internal suspend fun get(url: String, referer: String): String =
        suspendCancellableCoroutine { result ->
            val call = client.newCall(Request.Builder().url(url).header("Referer", referer)
                .header("User-Agent", "Doubean/0.22.0 (Android; public catalog)").build())
            result.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { result.resumeWithException(e) }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.use {
                            if (!it.isSuccessful) throw CatalogHttp(it.code)
                            if (it.request.url.host in setOf("sec.douban.com","accounts.douban.com")) throw SiteCheck()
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
            query.isNotEmpty() -> {
                val normal = if (section == Section.BOOK && query.matches(Regex("[0-9Xx -]{10,23}")))
                    query.replace("-", "").replace(" ", "") else query
                val url = "https://m.douban.com/rexxar/api/v2/search?type=${section.name.lowercase()}&q=${encode(normal)}&count=24"
                val results = try {
                    searchResults(section, get(url, "https://m.douban.com/search/"))
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException || e is SiteCheck ||
                        (e is CatalogHttp && e.status in setOf(403,429))) throw e
                    emptyList()
                }
                results.ifEmpty {
                    suggestions(section, get("$host/j/subject_suggest?q=" + encode(normal), "$host/"))
                }
            }
            else -> {
                val path = section.name.lowercase()
                val url = "https://m.douban.com/rexxar/api/v2/subject_collection/${section.listId}/items?start=0&count=36"
                val titles = try {
                    collection(section, get(url, "https://m.douban.com/$path/"))
                } catch (e: Exception) {
                    if (section != Section.BOOK || e is kotlinx.coroutines.CancellationException ||
                        e is SiteCheck || (e is CatalogHttp && e.status in setOf(403, 429))) throw e
                    emptyList()
                }
                if (section == Section.BOOK && titles.isEmpty()) books(get(section.browse, "$host/")) else titles
            }
        }.distinctBy { it.id }
    }

    private val idFormat = Regex("[0-9]{1,16}")
    private fun validId(id: String) = idFormat.matches(id)
    private fun image(url: String?): String? {
        val raw = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parsed = (if (raw.startsWith("//")) "https:$raw" else raw).toHttpUrlOrNull() ?: return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        if (parsed.isHttps) return parsed.toString()
        if (!parsed.host.endsWith(".doubanio.com") && !parsed.host.endsWith(".douban.com")) return null
        return parsed.newBuilder().scheme("https").port(443).build().toString()
    }

    internal fun artwork(row: JSONObject): List<String> {
        val pic = row.optJSONObject("pic")
        return listOf(row.optJSONObject("cover")?.field("url"), pic?.field("normal"),
            row.field("cover_url"), row.field("cover"), row.field("img"), pic?.field("large"),
            pic?.field("small"), row.field("pic")).mapNotNull(::image).distinct()
    }

    internal fun collection(section: Section, raw: String): List<Title> = buildList {
        val array = JSONObject(raw).getJSONArray("subject_collection_items")
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val id = row.optString("id")
            val name = row.optString("title")
            if (!validId(id) || name.isBlank()) continue
            val score = row.publicScore()
            val urls = artwork(row)
            val extra = listOf(row.field("card_subtitle"), row.field("info"), row.field("description"))
                .firstOrNull(String::isNotEmpty).orEmpty()
            val note = when {
                score.isNotEmpty() -> "★ $score"
                section == Section.BOOK -> extra.substringBefore('/').substringBefore('\n').trim().take(30)
                else -> row.optString("year").takeUnless { it == "null" }.orEmpty()
            }
            add(Title(id, name, urls.firstOrNull(), note, section, extra, urls.drop(1), score, row.votes(),
                row.optString("year").takeIf { it.length == 4 && it.toIntOrNull() in 1900..2099 }.orEmpty()))
        }
    }

    internal fun searchResults(section: Section, raw: String): List<Title> {
        val items = JSONObject(raw).optJSONObject("subjects")?.optJSONArray("items") ?: return emptyList()
        val results = JSONArray()
        for (i in 0 until minOf(items.length(),50)) {
            val entry = items.optJSONObject(i) ?: continue
            if (entry.field("layout") != "subject") continue
            val row = entry.optJSONObject("target") ?: continue
            val kind = entry.field("target_type").ifBlank { row.field("type") }
            val uri = row.field("uri")
            val fromUri = Regex("^douban://douban.com/(book|movie|tv)/").find(uri)?.groupValues?.get(1)
            if ((fromUri ?: kind) != section.name.lowercase()) continue
            results.put(row)
        }
        return collection(section,JSONObject().put("subject_collection_items",results).toString()).distinctBy { it.id }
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
            val declared = row.field("subtype").ifBlank { row.field("type").takeIf { it == "tv" }.orEmpty() }
            if ((declared == "tv" && section == Section.MOVIE) ||
                (declared == "movie" && section == Section.TV)) continue
            add(Title(id, name, artwork(row).firstOrNull(), row.field("year"), section))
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
                info.substringBefore('/').trim(), Section.BOOK, info))
        }
    }
}
