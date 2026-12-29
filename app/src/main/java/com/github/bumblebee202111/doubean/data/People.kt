package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.IOException

internal data class PersonRef(val name:String,val role:String,val avatar:String?=null,
    val hint:Hint?=null,val intro:String="",val origin:Title?=null) {
    val book get()=role=="作者"
}
internal data class Biography(val alias:String="",val portrait:String?=null,val info:String="",val bio:String="")

internal object People {
    private val dots = Regex("""\s*[•‧・·∙⋅]\s*""")
    private val spaces = Regex("""\s+""")
    internal fun nameKey(text: String) =
        java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
            .trim().lowercase().replace(dots,"·").replace(spaces," ")

    private fun matchesHeading(title: String, name: String): Boolean {
        val key = nameKey(name)
        return key.isNotEmpty() && (title == key || title.startsWith("$key ") || title.endsWith(" $key"))
    }

    fun parse(html:String,hint:Hint):Biography {
        rejectVerificationPage(html)
        val doc=Jsoup.parse(html)
        val heading=doc.selectFirst("h1, .personage-name, .celebrity-info .name")?.text().orEmpty().trim()
            .ifBlank { doc.title().substringBefore(" - ").substringBefore(" (豆瓣").substringBefore("｜").trim() }
        val labels=listOf(hint.label,hint.alias).filter(String::isNotBlank)
        val normalized = nameKey(heading)
        if (labels.none { matchesHeading(normalized,it) })
            throw IOException("Unconfirmed person")
        val intro=doc.selectFirst("#intro .all, #intro .bd, #intro .intro, .personage-intro, #intro, .celebrity-intro")
        intro?.select("script,style,button,.short,.more,.report")?.remove()
        val photo=doc.selectFirst("#headline .pic img, #headline img, .personage-photo img, .celebrity-info img")
        val fields=doc.select("#headline .info li, .personage-info li").map { it.text() }
            .filter { it.substringBefore("：").substringBefore(":").trim() in setOf("职业","出生地","出生日期","生卒日期","国籍","外文名") }
            .distinct().take(5)
        val preview=doc.selectFirst("meta[property=og:description], meta[name=description]")?.attr("content").orEmpty().trim()
        val image=doc.selectFirst("meta[property=og:image]")?.attr("content")?.let(::stillUrl)
        val description=intro?.wholeText()?.trim().orEmpty().ifBlank {
            preview.takeIf { it.length>=25 && "下载豆瓣" !in it && "打开App" !in it }.orEmpty()
        }
        return Biography(hint.alias,photo?.attr("src")?.let(::stillUrl) ?: hint.portrait ?: image,
            fields.joinToString("\n"),description.take(6000))
    }

    suspend fun biography(who:PersonRef):Biography = withContext(Dispatchers.IO) {
        val hint=who.hint ?: Hints.load(who.book,who.name).filter {
            it.person && (nameKey(it.label)==nameKey(who.name) || nameKey(it.alias)==nameKey(who.name))
        }.singleOrNull() ?: return@withContext Biography()
        require(hint.person && hint.book==who.book && hint.id.matches(Regex("[0-9]{1,16}")))
        val base=if (who.book) "https://book.douban.com/" else "https://movie.douban.com/"
        val path=if (who.book) "author" else "celebrity"
        try {
            parse(Catalog.get("$base$path/${hint.id}/",base),hint)
        } catch (e:IOException) {
            if (e is SiteCheck || e is CatalogHttp && e.status in listOf(403,429)) throw e
            Biography(hint.alias,hint.portrait)
        }
    }
}
