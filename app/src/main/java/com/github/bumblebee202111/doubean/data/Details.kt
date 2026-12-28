package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.IOException

data class Review(val id: String, val heading: String, val author: String)
data class Details(
    val score: String, val description: String, val facts: List<String>,
    val comments: List<String>, val reviews: List<Review>
)

internal object DetailsSource {
    suspend fun load(item: Title) = withContext(Dispatchers.IO) {
        parse(Catalog.get(item.page, "https://${item.section.site}.douban.com/"), item)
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
        val comments = doc.select(".comment-item .short, .comment-item .comment-content")
            .map { it.text().trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        val reviewPath = Regex("""^https://${item.section.site}\.douban\.com/review/(\d{1,16})/?""")
        val reviews = doc.select(".review-item").mapNotNull { box ->
            val link = box.selectFirst("h2 a[href]") ?: return@mapNotNull null
            val id = reviewPath.find(link.absUrl("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            Review(id, link.text(), box.selectFirst(".name")?.text().orEmpty())
        }.distinctBy { it.id }.take(10)
        return Details(score, description, facts, comments, reviews)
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
