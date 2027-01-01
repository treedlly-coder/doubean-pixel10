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

private val labelPattern=Regex("""^([^:：\s]{1,16})\s*(?:[:：]|\s{2})\s*(.+)$""")
private val aliases=mapOf("出版年" to "出版时间","上映日期" to "上映","首播" to "上映",
    "制片国家/地区" to "地区","制片国家／地区" to "地区")
private val supportedFacts=setOf("作者","译者","出版社","出版时间","页数","定价","装帧","ISBN","原作名",
    "丛书","副标题","出品方","导演","编剧","主演","类型","地区","语言","上映","片长","单集片长","又名","集数","IMDb")
private fun String.asFact():Pair<String,String>? {
    val parts=labelPattern.matchEntire(trim()) ?: return null
    val name=parts.groupValues[1]
    return (aliases[name] ?: name) to parts.groupValues[2].trim()
}

internal fun mergeFacts(primary:List<String>,secondary:List<String>):List<String> {
    val result=primary.toMutableList()
    val known=primary.mapNotNull { it.asFact()?.first }.toMutableSet()
    for (entry in secondary) {
        val (key,value)=entry.asFact() ?: continue
        if ((key=="单集片长" && "片长" in known) || (key=="片长" && "单集片长" in known)) continue
        if (key in supportedFacts && known.add(key)) result.add(key+"  "+value)
    }
    return result
}

internal fun Details.fact(key:String):String =
    facts.firstNotNullOfOrNull { it.asFact()?.takeIf { pair->pair.first==key }?.second }.orEmpty()

internal object Companions {
    private val editionLink=Regex("""https://book[.]douban[.]com/subject/([0-9]{1,16})/?(?:[?#].*)?""")
    private val country=Regex("""^\s*[\[【(（][^】\]）)]{1,15}[\]】)）]\s*""")
    private val separator=Regex("""[·•‧・∙⋅.\s　]+""")
    private fun clean(name:String)=name.replace(country,"").replace(separator,"").lowercase()
    fun creator(item:Title,details:Details):String = details.fact(if (item.section==Section.BOOK) "作者" else "导演")
        .let(::names).firstOrNull().orEmpty()

    fun names(credit:String) = credit.split(Regex("""[/、，;；&]+""")).map { it.replace(country,"").trim().take(70) }
        .filter { it.isNotBlank() }.distinct()

    private val peopleBreak=Regex("""[、,，;；&]+""")
    private val whitespace=Regex("""\s+""")
    private val year=Regex("""^(?:18|19|20)\d{2}.*""")
    private fun matchesCredit(credit:String,name:String):Boolean = peopleBreak.split(credit).any { part ->
        val value=part.trim().replace(country,"").trim()
        if (clean(value)==name) true else {
            val tokens=whitespace.split(value)
            // Match whole names only, including Western names spanning multiple tokens.
            tokens.indices.any token@ { i ->
                var candidate=""
                for (j in i until minOf(tokens.size,i+6)) {
                    candidate+=clean(tokens[j])
                    if (candidate==name) return@token true
                    if (candidate.length>=name.length) break
                }
                false
            }
        }
    }
    fun creditMatch(item:Title,names:List<String>,role:String):Boolean {
        val fields=item.subtitle.split('/').map(String::trim)
        val book=item.section==Section.BOOK
        val by=credit(fields,book)
        val values=when {
            book || role=="导演" -> listOf(by)
            role=="演员" -> listOfNotNull(fields.lastOrNull()?.takeIf { fields.size>=4 && it!=by })
            else -> listOfNotNull(by,fields.lastOrNull()?.takeIf { fields.size>=4 })
        }
        return names.map(::clean).filter(String::isNotBlank).any { n ->
            values.any { matchesCredit(it.removePrefix("主演：").removePrefix("主演:"),n) }
        }
    }

    private fun credit(fields:List<String>,book:Boolean):String {
        val prefix=if (book) "作者" else "导演"
        fields.firstOrNull { it.startsWith(prefix+"：") || it.startsWith(prefix+":") }?.let {
            return it.drop(prefix.length+1).trim()
        }
        if (book) return fields.firstOrNull().orEmpty()
        // Last field is usually cast. Do not scan actors for a director match.
        val parts=if (fields.firstOrNull()?.matches(year)==true) fields.drop(1) else fields
        return when {
            parts.size>=3 -> parts[2]
            parts.size==2 -> parts[1]
            else -> ""
        }
    }

    fun candidates(item:Title,author:String,editions:Boolean,rows:List<Title>):List<Title> {
        val name=clean(author)
        if (name.isBlank()) return emptyList()
        return rows.filter {
            val fields=it.subtitle.split('/').map(String::trim)
            val by=credit(fields,it.section==Section.BOOK)
            it.page!=item.page && it.section.site==item.section.site &&
                (!editions || item.section==Section.BOOK && clean(it.title.substringBefore('（').substringBefore('('))==
                    clean(item.title.substringBefore('（').substringBefore('('))) &&
                matchesCredit(by,name)
        }.distinctBy { it.page }
    }
    fun editions(item:Title,html:String):List<Title> {
        val doc=Jsoup.parse(html,"https://book.douban.com/")
        return doc.select("li.subject-item, .subject-list li, tr.item, .article .item").mapNotNull { box ->
            val link=box.selectFirst("h2 a[href], a.title[href]")
                ?: box.selectFirst("a[href*=/subject/]") ?: return@mapNotNull null
            val id=editionLink.matchEntire(link.absUrl("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            val name=link.text().ifBlank { link.attr("title") }.trim()
            if (id==item.id || name.isBlank()) return@mapNotNull null
            val info=box.selectFirst(".pub, .subject-meta, .pl")?.text().orEmpty()
            val score=box.selectFirst(".rating_nums, .rating_num")?.text().orEmpty()
            Title(id,name,box.selectFirst("img")?.absUrl("src")?.let(::stillUrl),"",Section.BOOK,info,score=score)
        }.distinctBy { it.page }.take(24)
    }
    internal suspend fun lookupVersions(item:Title,author:String,fetch:suspend ()->String):List<Title>? {
        val titles=try { editions(item,fetch().also(::rejectVerificationPage)) }
        catch (e:IOException) {
            if (e is SiteCheck || e is CatalogHttp && e.status !in 500..599 && e.status!=404 || author.isBlank()) throw e
            return null
        }
        return titles.takeIf { it.isNotEmpty() || author.isBlank() }
    }

    suspend fun load(item:Title,details:Details,versions:Boolean):Pair<Boolean,List<Title>> = withContext(Dispatchers.IO) {
        val author=creator(item,details)
        val work=details.work
        if (versions && item.section==Section.BOOK && work!=null && work.matches(Regex("[0-9]{1,16}"))) {
            val titles=lookupVersions(item,author) {
                Catalog.get("https://book.douban.com/works/"+work+"/",item.page)
            }
            if (titles!=null) return@withContext true to titles
        }
        if (author.isEmpty()) throw IOException("No credits")
        val q=if (versions) item.title.substringBefore('（').substringBefore('(').ifBlank { item.title } else author
        val batch=SubjectSearch.page(item.section==Section.BOOK,SubjectSearch.normalize(q),0)
        false to candidates(item,author,versions,batch.rows)
    }
}
