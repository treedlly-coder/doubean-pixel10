package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.json.JSONObject
import org.json.JSONArray
import org.json.JSONException
import kotlinx.coroutines.CancellationException
import java.io.IOException

data class Review(val id: String, val heading: String, val author: String)
data class Credit(val name: String, val role: String, val avatar: String?)
data class Details(
    val score: String, val description: String, val facts: List<String>,
    val comments: List<String>, val reviews: List<Review>, val artwork: List<String> = emptyList(), val votes: Int = 0,
    val cast: List<Credit> = emptyList()
)

internal object DetailsSource {
    suspend fun load(item: Title, partial: (Details) -> Unit): Details {
        val type = item.section.name.lowercase()
        val url = "https://m.douban.com/rexxar/api/v2/$type/${item.id}"
        val mobile = try {
            withContext(Dispatchers.IO) {
                structured(Catalog.get(url, "https://m.douban.com/$type/"), item)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            if (e is CatalogHttp && e.status == 429) throw e
            null
        }
        if (mobile != null) partial(mobile)
        // The desktop page may have additional reviews, but never discard working mobile data.
        val web = try {
            withContext(Dispatchers.IO) {
                parse(Catalog.get(item.page, "https://${item.section.site}.douban.com/"), item)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            return mobile ?: throw e
        }
        return mobile?.copy(
            score = mobile.score.ifBlank { web.score },
            description = mobile.description.ifBlank { web.description },
            facts = mobile.facts.ifEmpty { web.facts },
            cast = mobile.cast.ifEmpty { web.cast },
            comments = web.comments, reviews = web.reviews, votes = mobile.votes.takeIf { it > 0 } ?: web.votes
        ) ?: web
    }

    fun structured(raw: String, item: Title): Details {
        val row = try { JSONObject(raw) } catch (e: JSONException) { throw IOException("Not JSON", e) }
        if (row.optString("id") != item.id) throw IOException("Wrong subject")
        fun value(key: String): String {
            val field = row.opt(key)
            if (field is JSONArray) return (0 until minOf(10, field.length())).mapNotNull { i ->
                when (val part = field.opt(i)) {
                    is JSONObject -> part.field("name")
                    is String -> part.trim()
                    else -> null
                }
            }.filter(String::isNotEmpty).distinct().joinToString(" / ")
            if (field is Number) return field.toString()
            return row.field(key)
        }
        val description = row.field("intro").ifBlank { row.field("summary") }
        val score = row.publicScore()
        val facts = buildList {
            fun line(label: String, vararg keys: String) {
                keys.firstNotNullOfOrNull { value(it).takeIf(String::isNotBlank) }?.let { add("$label  $it") }
            }
            if (item.section == Section.BOOK) {
                line("作者", "author", "authors")
                line("译者", "translator", "translators")
                line("出版社", "press", "publisher")
                line("出版时间", "pubdate", "pub_date")
                line("页数", "pages")
                line("ISBN", "isbn", "isbn13")
            } else {
                line("导演", "directors")
                line("主演", "actors")
                line("类型", "genres")
                line("地区", "countries")
                line("语言", "languages")
                line("上映", "pubdate", "release_date", "year")
                line("片长", "durations")
                if (item.section == Section.TV) line("集数", "episodes_count")
            }
            if (isEmpty()) line("资料", "card_subtitle")
        }
        if (description.isBlank() && facts.isEmpty()) throw IOException("Incomplete subject")
        val cast = buildList {
            for ((key, role) in listOf("directors" to "导演", "actors" to "演员")) {
                val array = row.optJSONArray(key) ?: continue
                for (i in 0 until minOf(array.length(), 12)) {
                    val person = array.optJSONObject(i) ?: continue
                    val name = person.field("name")
                    if (name.isBlank()) continue
                    val photo = Catalog.artwork(person).firstOrNull()
                        ?: Catalog.artwork(JSONObject().put("img", person.field("avatar"))).firstOrNull()
                    add(Credit(name, role, photo))
                }
            }
        }.distinct()
        return Details(score, description, facts, emptyList(), emptyList(), Catalog.artwork(row), row.votes(), cast)
    }

    fun parse(html: String, item: Title): Details {
        val doc = Jsoup.parse(html, item.page)
        val info = doc.selectFirst("#info")
        val facts = info?.let { block ->
            block.select("br").forEach { it.before("|||") }
            block.text().split("|||").map { it.trim() }.filter { it.isNotEmpty() }
        }.orEmpty()
        val intro = doc.selectFirst("#link-report .all .intro, #link-report-intra .all .intro, #link-report .all")
            ?: doc.selectFirst("[property=v:summary], #link-report .intro, #link-report-intra .intro, .related_info .intro")
        val description = intro?.wholeText()?.lines()?.map { it.trim() }
            ?.filter { it.isNotEmpty() }?.joinToString("\n").orEmpty()
        val score = doc.selectFirst("strong.rating_num, strong[property=v:average]")?.text().orEmpty()
        if (facts.isEmpty() && description.isEmpty() && score.isBlank()) throw IOException("No subject")
        val votes = doc.selectFirst("[property=v:votes], .rating_people span")?.text()?.filter { it.isDigit() }?.toIntOrNull() ?: 0
        val comments = doc.select(".comment-item .short, .comment-item .comment-content")
            .map { it.text().trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        val reviewPath = Regex("""^https://${item.section.site}\.douban\.com/review/(\d{1,16})/?""")
        val reviews = doc.select(".review-item").mapNotNull { box ->
            val link = box.selectFirst("h2 a[href]") ?: return@mapNotNull null
            val id = reviewPath.find(link.absUrl("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            Review(id, link.text(), box.selectFirst(".name")?.text().orEmpty())
        }.distinctBy { it.id }.take(10)
        val cast = doc.select("#celebrities .celebrity").take(12).mapNotNull { box ->
            val name = box.selectFirst(".name")?.text()?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val role = box.selectFirst(".role")?.text().orEmpty()
            val uri = box.selectFirst("img")?.absUrl("src").orEmpty().ifBlank {
                box.selectFirst(".avatar")?.attr("style").orEmpty()
                    .substringAfter("url(", "").substringBefore(')').trim(' ', 39.toChar(), '"')
            }
            Credit(name, role, Catalog.artwork(JSONObject().put("img",uri)).firstOrNull())
        }
        return Details(score, description, facts, comments, reviews, votes = votes, cast = cast)
    }

    suspend fun read(item: Title, review: Review): List<String> = withContext(Dispatchers.IO) {
        val url = "https://${item.section.site}.douban.com/review/${review.id}/"
        paragraphs(Catalog.get(url, item.page))
    }

    fun paragraphs(html: String): List<String> {
        val article = Jsoup.parse(html).selectFirst(".review-content, [property=v:description]")
            ?: throw IOException("No review")
        article.select("script,style,noscript,button").remove()
        article.select("p,h1,h2,h3,h4,blockquote,li,div").forEach { it.after("<br>") }
        val lines = article.wholeText().lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) throw IOException("Empty review")
        return lines
    }
}
