package com.github.bumblebee202111.doubean.data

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
}

data class Title(val id: String, val title: String, val image: String?, val note: String, val section: Section,
                 val subtitle: String = "", val alternatives: List<String> = emptyList(),
                 val score: String = "", val votes: Int = 0, val year: String = "",
                 val searchNames: List<String> = emptyList()) {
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

// A challenge can be returned with HTTP 200 on the original host.
internal fun rejectVerificationPage(body:String) {
    if (body.firstOrNull { !it.isWhitespace() && it!='\uFEFF' }!='<') return
    val title = Regex("""(?is)<title[^>]*>(.*?)</title>""").find(body)?.groupValues?.get(1).orEmpty()
    if (listOf("安全验证","访问验证","异常请求","禁止访问","登录豆瓣","豆瓣登录").any { it in title } ||
        Regex("""(?is)<form\b[^>]*\baction\s*=\s*["'](?:https:)?//sec\.douban\.com/""").containsMatchIn(body))
        throw SiteCheck()
}

internal fun JSONObject.checkCatalogAccess() {
    if (optString("banned","").trim().lowercase() !in listOf("","false","0","null")) throw SiteCheck()
    val code=optInt("code",0)
    if (code==403 || code==429) throw CatalogHttp(code)
}

object Catalog {
    internal val client by lazy {
        OkHttpClient.Builder().callTimeout(13, TimeUnit.SECONDS).build()
    }

    internal val userAgent = "Doubean/" + com.github.bumblebee202111.doubean.BuildConfig.VERSION_NAME + " (Android; public catalog)"

    private val requests = InFlight<Pair<String,String>,String>()
    private val cooldown = ReadCooldown()
    private val errorField = Regex(""""(?:banned|code)"\s*:""")

    internal suspend fun get(url: String, referer: String): String =
        requests.read(url to referer) {
            cooldown.check(url)
            fetch(url,referer)
        }

    private suspend fun fetch(url: String, referer: String): String =
        suspendCancellableCoroutine { result ->
            val call = client.newCall(Request.Builder().url(url).header("Referer", referer)
                .header("User-Agent", userAgent).build())
            result.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { result.resumeWithException(e) }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val body = response.use {
                            if (!it.isSuccessful) throw CatalogHttp(it.code)
                            if (it.request.url.host in setOf("sec.douban.com","accounts.douban.com")) throw SiteCheck()
                            it.body.string().also { text ->
                                rejectVerificationPage(text)
                                // A JSON denial can have a successful HTTP status.
                                if (text.firstOrNull { c -> !c.isWhitespace() } == '{' && errorField.containsMatchIn(text)) {
                                    try { JSONObject(text).checkCatalogAccess() }
                                    catch (_: org.json.JSONException) { /* handled by the endpoint parser */ }
                                }
                            }
                        }
                        result.resume(body)
                    } catch (e: IOException) {
                        cooldown.record(url, e, response.header("Retry-After"))
                        result.resumeWithException(e)
                    }
                }
            })
        }

    suspend fun landing(section: Section) = withContext(Dispatchers.IO) {
        val path = section.name.lowercase()
        val url = "https://m.douban.com/rexxar/api/v2/subject_collection/${section.listId}/items?start=0&count=36"
        val titles = try {
            collection(section, get(url, "https://m.douban.com/$path/"))
        } catch (e: Exception) {
            if (section != Section.BOOK || e is kotlinx.coroutines.CancellationException ||
                e is SiteCheck || (e is CatalogHttp && e.status in setOf(403,429))) throw e
            emptyList()
        }
        (if (section == Section.BOOK && titles.isEmpty()) books(get(section.browse, "https://book.douban.com/"))
            else titles).distinctBy { it.id }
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

    internal fun collection(section: Section, raw: String): List<Title> =
        collection(section, JSONObject(raw).apply { checkCatalogAccess() }.getJSONArray("subject_collection_items"))

    internal fun collection(section: Section, array: JSONArray): List<Title> = buildList {
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            collectionTitle(section,row)?.let { add(it) }
        }
    }

    internal fun collectionTitle(section: Section, row: JSONObject): Title? {
        val id = row.optString("id")
        val name = row.optString("title")
        if (!validId(id) || name.isBlank()) return null
        val score = row.publicScore()
        val urls = artwork(row)
        val extra = listOf(row.field("card_subtitle"), row.field("info"), row.field("description"))
            .firstOrNull(String::isNotEmpty).orEmpty()
        val note = when {
            score.isNotEmpty() -> "★ $score"
            section == Section.BOOK -> extra.substringBefore('/').substringBefore('\n').trim().take(30)
            else -> row.optString("year").takeUnless { it == "null" }.orEmpty()
        }
        return Title(id, name, urls.firstOrNull(), note, section, extra, urls.drop(1), score, row.votes(),
            row.optString("year").takeIf { it.length == 4 && it.toIntOrNull() in 1900..2099 }.orEmpty())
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
