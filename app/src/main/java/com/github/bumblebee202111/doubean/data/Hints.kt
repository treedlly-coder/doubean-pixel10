package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URLEncoder

internal data class Hint(val label:String,val alias:String,val person:Boolean,val book:Boolean,val id:String,val portrait:String?=null) {
    // Film suggestions often report type=movie even for a TV series.
    // Use the mixed results page and let subject search resolve the real section.
    val targetTab:Int get() = if (book) 1 else 0
}

internal object Hints {
    private val punctuation=Regex("[\\s·•‧・∙⋅:：.\\-—_]+")
    internal fun normalized(s:String)=SubjectSearch.normalize(s).lowercase().replace(punctuation,"")
    fun parse(book:Boolean,body:String):List<Hint> {
        if (body.trimStart().startsWith("{")) org.json.JSONObject(body).checkCatalogAccess()
        val raw=JSONArray(body)
        val host=if (book) "book" else "movie"
        return buildList {
            for (i in 0 until minOf(10,raw.length())) {
                val entry=raw.optJSONObject(i) ?: continue
                val kind=entry.field("type")
                val person=kind==if (book) "a" else "celebrity"
                if (!person && kind !in (if (book) setOf("b","book") else setOf("movie","tv"))) continue
                val path=if (!person) "subject" else if (book) "author" else "celebrity"
                val id=entry.optString("id")
                val title=entry.field("title")
                if (!id.matches(Regex("[0-9]{1,16}")) || title.isBlank()) continue
                if (entry.field("url").substringBefore('?').trimEnd('/')!="https://$host.douban.com/$path/$id") continue
                add(Hint(title.take(110),entry.field("sub_title").ifBlank { entry.field("en_name") }.take(90),person,book,id,
                    Catalog.artwork(entry).firstNotNullOfOrNull(::stillUrl)))
            }
        }.distinctBy { it.person to it.id }
    }
    suspend fun load(book:Boolean,term:String):List<Hint> = withContext(Dispatchers.IO) {
        val host=if (book) "book" else "movie"
        val base="https://$host.douban.com/"
        parse(book,Catalog.get(base+"j/subject_suggest?q="+URLEncoder.encode(term,"UTF-8"),base))
    }
    // Keep numeric titles such as "1917" and "神奇女侠 1984" searchable as written.
    private val yearSuffix=Regex("""^(.+?)\s*[(（]((?:18|19|20)\d{2})[)）]$""")
    fun keyword(query:String)=yearSuffix.matchEntire(query)?.groupValues?.get(1)?.trim() ?: query
    // Keep the explicit year while using the spelling actually sent by the search client.
    fun effective(query: String, term: String?): String {
        val base = keyword(query)
        return (term?.takeIf { it.isNotBlank() } ?: base) + query.removePrefix(base)
    }
    fun prioritize(raw:List<Title>,query:String,tips:List<Hint>):List<Title> {
        val term=keyword(query)
        val needle=normalized(term)
        val year=query.dropLast(1).takeLast(4).toIntOrNull()?.takeIf { term!=query }
        if (needle.isBlank()) return raw
        val aliases=tips.filter { !it.person && normalized(it.alias)==needle }.map { it.book to it.id }.toSet()
        // Only change the first two batches. Appending another page should not move a reader's current row.
        return raw.take(30).sortedByDescending {
            val title=normalized(it.title)
            val match=when {
                title==needle -> 5
                ((it.section==Section.BOOK) to it.id) in aliases -> 4
                normalized(it.title.substringBefore('（').substringBefore('('))==needle -> 3
                title.startsWith(needle) -> 2
                else -> 0
            }
            match + if (year!=null && it.releaseYear==year && match>0) 6 else 0
        } + raw.drop(30)
    }
}
