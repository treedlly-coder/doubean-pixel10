package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import java.io.IOException

internal fun stillUrl(value:String):String? = value.toHttpUrlOrNull()?.takeIf {
    it.isHttps && it.port==443 && it.host.endsWith(".doubanio.com") &&
        it.username.isEmpty() && it.password.isEmpty()
}?.toString()

private val labelPattern=Regex("""^([^:：\s]{1,12})\s*(?:[:：]|\s{2})\s*(.+)$""")
internal fun mergeFacts(primary:List<String>,secondary:List<String>):List<String> {
    val allowed=setOf("作者","译者","出版社","出版时间","页数","定价","装帧","ISBN","原作名","丛书","副标题","出品方")
    val result=primary.toMutableList()
    for (entry in secondary) {
        val match=labelPattern.matchEntire(entry) ?: continue
        val key=match.groupValues[1].let { if (it=="出版年") "出版时间" else it }
        if (key in allowed && result.none { it.startsWith(key+"  ") }) result.add(key+"  "+match.groupValues[2])
    }
    return result
}

internal fun Details.fact(key:String):String {
    facts.firstOrNull { it.startsWith(key+"  ") }?.let { return it.substringAfter("  ").trim() }
    return facts.firstNotNullOfOrNull { s ->
        val match=labelPattern.matchEntire(s) ?: return@firstNotNullOfOrNull null
        match.groupValues[2].takeIf { match.groupValues[1]==key || key=="出版时间" && match.groupValues[1]=="出版年" }
    }.orEmpty()
}

internal object Companions {
    private val editionLink=Regex("""https://book[.]douban[.]com/subject/([0-9]{1,16})/?(?:[?#].*)?""")
    private val country=Regex("""^\s*[\[【(（][^】\]）)]{1,15}[\]】)）]\s*""")
    private val separator=Regex("""[·•.\s　]+""")
    private fun clean(name:String)=name.replace(country,"").replace(separator,"").lowercase()
    fun creator(item:Title,details:Details):String = details.fact(if (item.section==Section.BOOK) "作者" else "导演")
        .substringBefore(" / ").replace(country,"").trim().take(70)

    fun candidates(item:Title,author:String,editions:Boolean,rows:List<Title>):List<Title> {
        val name=clean(author)
        if (name.isBlank()) return emptyList()
        return rows.filter {
            val fields=it.subtitle.split('/').map(String::trim)
            val by=if (it.section==Section.BOOK) fields.firstOrNull().orEmpty()
                else fields.getOrNull(3).orEmpty()
            it.page!=item.page && it.section.site==item.section.site &&
                (!editions || item.section==Section.BOOK && clean(it.title.substringBefore('（').substringBefore('('))==
                    clean(item.title.substringBefore('（').substringBefore('('))) &&
                (clean(by)==name || by.split('、',',','，').any { part-> clean(part)==name })
        }.distinctBy { it.page }
    }
    fun editions(item:Title,html:String):List<Title> {
        val doc=Jsoup.parse(html,"https://book.douban.com/")
        return doc.select("li.subject-item, .subject-list li, tr.item, .article .item").mapNotNull { box ->
            val link=box.selectFirst("h2 a[href], a.title[href], a[href*=/subject/]") ?: return@mapNotNull null
            val id=editionLink.matchEntire(link.absUrl("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            val name=link.text().ifBlank { link.attr("title") }.trim()
            if (id==item.id || name.isBlank()) return@mapNotNull null
            val info=box.selectFirst(".pub, .subject-meta, .pl")?.text().orEmpty()
            val score=box.selectFirst(".rating_nums, .rating_num")?.text().orEmpty()
            Title(id,name,box.selectFirst("img")?.absUrl("src")?.let(::stillUrl),"",Section.BOOK,info,score=score)
        }.distinctBy { it.page }.take(24)
    }
    suspend fun load(item:Title,details:Details,versions:Boolean):Pair<Boolean,List<Title>> = withContext(Dispatchers.IO) {
        val work=details.work
        if (versions && item.section==Section.BOOK && work!=null && work.matches(Regex("[0-9]{1,16}"))) {
            val html=Catalog.get("https://book.douban.com/works/"+work+"/",item.page)
            val titles=editions(item,html)
            if (titles.isNotEmpty()) return@withContext true to titles
        }
        val author=creator(item,details)
        if (author.isEmpty()) throw IOException("No credits")
        val q=if (versions) item.title.substringBefore('（').substringBefore('(') else author
        val batch=SubjectSearch.page(item.section==Section.BOOK,SubjectSearch.normalize(q),0)
        false to candidates(item,author,versions,batch.rows)
    }
}
