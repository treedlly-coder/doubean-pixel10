package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.json.JSONObject
import org.json.JSONException
import org.json.JSONArray
import kotlinx.coroutines.CancellationException
import java.io.IOException

data class Review(val id: String, val heading: String, val author: String, val spoiler:Boolean=false)
data class Credit(val name: String, val role: String, val avatar: String?)
enum class DetailPart(val label: String) {
    RATING("评分分布"), WEB("网页补充资料（长评和相关推荐等）")
}

data class DetailLimit(val part: DetailPart, val cause: String, val blocksShort: Boolean) {
    val message get() = notice()
    fun notice(shortUnavailable: Boolean = false, longPage: Boolean = false): String {
        val missing = if (part == DetailPart.RATING && longPage) "评分分布未加载，未继续获取长评" else "${part.label}未加载"
        val next = when {
            blocksShort -> "已暂停获取本条目的其他公开资料。"
            shortUnavailable -> "短评也暂时无法加载。"
            else -> "可在评论页单独查看短评。"
        }
        return "$missing · $cause。$next"
    }
}

internal fun Exception.detailLimit(part: DetailPart): DetailLimit? = when {
    this is SiteCheck -> DetailLimit(part, "豆瓣要求验证", true)
    this is CatalogHttp && status == 429 -> DetailLimit(part, "请求过于频繁（429）", true)
    this is CatalogHttp && status == 403 -> DetailLimit(part, "访问被拒绝（403）", false)
    else -> null
}

data class Details(
    val score: String, val description: String, val facts: List<String>,
    val reviews: List<Review>, val artwork: List<String> = emptyList(), val votes: Int = 0,
    val cast: List<Credit> = emptyList(),
    val distribution: List<Double> = emptyList(),
    val authorIntro: String = "", val contents: String = "", val related: List<Title> = emptyList(), val retryAfter:Long = 0L, val limit: DetailLimit? = null,
    val backdrop:String?=null, val work:String?=null
)

internal enum class BlockKind { TEXT, HEADING, QUOTE }
internal data class ReviewBlock(val text: String, val kind: BlockKind = BlockKind.TEXT)

internal object DetailsSource {
    // A lead still and the next detail screen use the same anonymous subject endpoint.
    private val previews = PreviewCache<String, String>(2, 60_000)
    suspend fun featureStill(item:Title):String? = withContext(Dispatchers.IO) {
        if (item.section==Section.BOOK || !item.id.matches(Regex("[0-9]{1,16}"))) return@withContext null
        val kind=item.section.name.lowercase()
        val raw=Catalog.get("https://m.douban.com/rexxar/api/v2/$kind/"+item.id,"https://m.douban.com/$kind/")
        val obj=JSONObject(raw)
        obj.checkCatalogAccess()
        if (obj.optInt("code")!=0) throw CatalogHttp(obj.optInt("code"))
        if (obj.optString("id")!=item.id) return@withContext null
        if (raw.length <= 160_000) previews[kind+item.id] = raw
        obj.optJSONArray("trailers")?.optJSONObject(0)?.field("cover_url")?.let(::stillUrl)
    }

    suspend fun load(
        item: Title, read: suspend (String, String) -> String = Catalog::get,
        staged: PreviewCache<Pair<Section,String>, Details>? = null,
        beforeSupplement: suspend (Details) -> Unit = {},
        partial: (Details) -> Unit
    ): Details {
        val type = item.section.name.lowercase()
        val url = "https://m.douban.com/rexxar/api/v2/$type/${item.id}"
        // Only a successfully rated public response can be reused after an interrupted
        // wait. A denial or a failed rating lookup must never be treated as complete.
        val key = item.section to item.id
        val previous = staged?.get(key)
        var mobile = previous ?: try {
            withContext(Dispatchers.IO) {
                val preview = previews[type+item.id]
                structured(preview ?: read(url, "https://m.douban.com/$type/"), item)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            if (e is SiteCheck || e is CatalogHttp && e.status in listOf(403,429)) throw e
            null
        }
        mobile?.let { first ->
            partial(first)
            if (previous == null && first.score.isNotBlank()) {
                val chart = try {
                    withContext(Dispatchers.IO) {
                        Distribution.json(read("$url/rating", "https://m.douban.com/$type/subject/${item.id}/"))
                    }
                } catch (cancel: CancellationException) { throw cancel }
                  catch (e: Exception) {
                      e.detailLimit(DetailPart.RATING)?.let { return first.copy(limit = it) }
                      emptyList()
                  }
                if (chart.isNotEmpty()) {
                    val rated = first.copy(distribution = chart)
                    partial(rated)
                    mobile = rated
                }
            }
        }
        val current = mobile
        // Only the optional desktop read can yield to short comments. A fallback
        // or a request already on the wire must resolve its access limits first.
        if (current != null) {
            if (previous == null && staged != null && current.distribution.size == 5 &&
                current.score.isNotBlank() && current.limit == null) staged[key] = current
            beforeSupplement(current)
            staged?.remove(key)
        }
        // The desktop page may have additional reviews, but never discard working mobile data.
        val web = try {
            withContext(Dispatchers.IO) {
                parse(read(item.page, "https://${item.section.site}.douban.com/"), item)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            if (current == null) throw e
            e.detailLimit(DetailPart.WEB)?.let { return current.copy(limit = it) }
            return current.copy(retryAfter=android.os.SystemClock.elapsedRealtime()+30000)
        }
        return current?.copy(
            distribution = current.distribution.ifEmpty { web.distribution },
            related = web.related,
            authorIntro = current.authorIntro.ifBlank { web.authorIntro },
            contents = current.contents.ifBlank { web.contents },
            score = current.score.ifBlank { web.score },
            description = current.description.ifBlank { web.description },
            facts = mergeFacts(current.facts,web.facts), work=web.work,
            backdrop=current.backdrop ?: web.backdrop,
            cast = current.cast.ifEmpty { web.cast },
            reviews = web.reviews, votes = current.votes.takeIf { it > 0 } ?: web.votes
        ) ?: web
    }

    fun structured(raw: String, item: Title): Details {
        val row = try { JSONObject(raw) } catch (e: JSONException) { throw IOException("Not JSON", e) }
        row.checkCatalogAccess()
        if (row.optInt("code",0) != 0) throw IOException("Subject rejected")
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
                line("定价", "price")
                line("装帧","binding")
                line("ISBN", "isbn", "isbn13")
            } else {
                line("导演", "directors")
                line("编剧", "writers")
                line("主演", "actors")
                line("类型", "genres")
                line("地区", "countries")
                line("语言", "languages")
                line("上映", "pubdate", "release_date", "year")
                line("片长", "durations")
                line("又名","aka")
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
        return Details(score, description, facts, emptyList(), Catalog.artwork(row), row.votes(), cast,
            authorIntro = row.field("author_intro"), contents = row.field("catalog"),
            backdrop = if (item.section==Section.BOOK) null else
                row.optJSONArray("trailers")?.optJSONObject(0)?.field("cover_url")?.let(::stillUrl))
    }

    fun parse(html: String, item: Title): Details = parseDocument(Jsoup.parse(html, item.page), item)

    fun parseDocument(doc: org.jsoup.nodes.Document, item: Title): Details {
        if (item.section == Section.BOOK) {
            // A redirect to a different edition must not lend its ISBN or score to this one.
            for (entry in doc.select("link[rel=canonical][href], meta[property=og:url][content]")) {
                val key = if (entry.tagName() == "link") "href" else "content"
                if (entry.attr(key).isBlank()) continue
                val page = entry.absUrl(key).substringBefore('?').substringBefore('#').trimEnd('/')
                    .replaceFirst("http://", "https://")
                if (page != item.page.trimEnd('/')) throw IOException("Different edition")
            }
        }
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
        val reviewPath = Regex("""^https://${item.section.site}\.douban\.com/review/(\d{1,16})/?(?:[?#].*)?$""")
        val reviews = doc.select(".review-item").mapNotNull { box ->
            val link = box.selectFirst("h2 a[href]") ?: return@mapNotNull null
            val id = reviewPath.find(link.absUrl("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            Review(id, link.text(), box.selectFirst(".name")?.text().orEmpty(),
                box.select(".spoiler,.spoiler-tip").isNotEmpty() || Comments.spoiler(box.text()))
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
        val links = doc.select("#recommendations dl, .recommendations-bd dl, #db-rec-section dl")
        val related = links.mapNotNull { box ->
            val link = box.selectFirst("dd a[href]") ?: return@mapNotNull null
            val site = "https://${item.section.site}.douban.com/subject/"
            val uri = link.absUrl("href")
            if (!uri.startsWith(site)) return@mapNotNull null
            val id = uri.removePrefix(site).substringBefore('/').substringBefore('?')
            if (!id.matches(Regex("[0-9]{1,16}")) || id == item.id || link.text().isBlank()) return@mapNotNull null
            val img = box.selectFirst("img")?.absUrl("src")
            Title(id,link.text(),Catalog.artwork(JSONObject().put("img",img)).firstOrNull(),"",item.section)
        }.distinctBy { it.id }.take(10)
        return Details(score, description, facts, reviews, votes = votes, cast = cast,
            distribution = Distribution.html(doc), related = related,
            work = if (item.section==Section.BOOK) doc.select("a[href*=/works/]").filter { it.text().contains("版本") || it.closest("#collect-works, #db-versions")!=null }.firstNotNullOfOrNull {
                Regex("""https://book[.]douban[.]com/works/([0-9]{1,16})/?(?:[?#].*)?""")
                    .matchEntire(it.absUrl("href"))?.groupValues?.get(1)
            } else null,
            backdrop = if (item.section==Section.BOOK) null else doc.select("#related-pic img[src]")
                .firstNotNullOfOrNull { stillUrl(it.absUrl("src")) },
            authorIntro = doc.selectFirst("#author-intro .intro, #author-intro")?.wholeText()?.trim().orEmpty(),
            contents = doc.selectFirst("#dir_${item.id}_full, #dir_${item.id}_short")?.wholeText()?.trim().orEmpty())
    }

    suspend fun read(item: Title, review: Review): List<ReviewBlock> = withContext(Dispatchers.IO) {
        require(review.id.matches(Regex("[0-9]{1,16}")))
        val url = "https://${item.section.site}.douban.com/review/${review.id}/"
        articleBlocks(Catalog.get(url, item.page))
    }

    fun paragraphs(html: String) = articleBlocks(html).map { it.text }

    fun articleBlocks(html: String): List<ReviewBlock> {
        val article = Jsoup.parse(html).selectFirst(".review-content, [property=v:description]")
            ?: throw IOException("No review")
        article.select("script,style,noscript,button,.report,.copyright,.review-actions").remove()
        val result = mutableListOf<ReviewBlock>()
        val buf = StringBuilder()
        val headings = setOf("h1","h2","h3","h4","h5","h6")
        val blocks = headings + setOf("p","li","div","blockquote","br","section")
        var quote = 0
        var heading = 0
        fun flush() {
            val kind = when {
                heading>0 -> BlockKind.HEADING
                quote>0 -> BlockKind.QUOTE
                else -> BlockKind.TEXT
            }
            if (buf.isEmpty()) return
            buf.lines().map(String::trim).filter(String::isNotBlank).forEach { result.add(ReviewBlock(it,kind)) }
            buf.clear()
        }
        // A single traversal preserves text between inline tags and avoids
        // duplicating nested <p> in quotes or moving captions out of order.
        article.traverse(object : org.jsoup.select.NodeVisitor {
            override fun head(node: org.jsoup.nodes.Node, depth: Int) {
                val tag=node.nodeName()
                if (tag in blocks) flush()
                if (tag=="blockquote") quote++
                if (tag in headings) heading++
                if (node is org.jsoup.nodes.TextNode) buf.append(node.wholeText)
            }
            override fun tail(node: org.jsoup.nodes.Node, depth: Int) {
                val tag=node.nodeName()
                if (tag in blocks) flush()
                if (tag=="blockquote") quote--
                if (tag in headings) heading--
            }
        })
        flush()
        if (result.isEmpty()) throw IOException("Empty review")
        return result
    }
}
