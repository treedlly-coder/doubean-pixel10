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
    private val possibleYear = Regex("""^(.+?)\s+((?:18|19|20)\d{2})$""")
    fun keyword(query:String)=yearSuffix.matchEntire(query)?.groupValues?.get(1)?.trim() ?: query
    // Keep the explicit year while using the spelling actually sent by the search client.
    fun effective(query: String, term: String?): String {
        val base = keyword(query)
        return (term?.takeIf { it.isNotBlank() } ?: base) + query.removePrefix(base)
    }
    fun prioritize(raw:List<Title>,query:String,tips:List<Hint>):List<Title> {
        val explicit=yearSuffix.matchEntire(query)
        val suffix=explicit ?: possibleYear.matchEntire(query)
        val needle=normalized(suffix?.groupValues?.get(1) ?: query)
        val literal=normalized(query)
        val year=suffix?.groupValues?.get(2)?.toIntOrNull()
        if (needle.isBlank()) return raw
        val suggestions=tips.filterNot { it.person }.groupBy { it.book to it.id }
        val ambiguous=explicit==null && suffix!=null
        // Decorate once per item. Stable sort preserves the server order for ties.
        val top=raw.take(30).map { row ->
            val title=normalized(row.title)
            val suggestionsForRow=suggestions[(row.section==Section.BOOK) to row.id].orEmpty()
            fun alsoNamed(name:String) = name in row.searchNames ||
                suggestionsForRow.any { normalized(it.alias)==name || normalized(it.label)==name }
            val match=when {
                ambiguous && title==literal -> 15
                ambiguous && alsoNamed(literal) -> 14
                title==needle -> 6
                alsoNamed(needle) -> 5
                normalized(row.title.substringBefore('（').substringBefore('('))==needle -> 4
                title.startsWith(needle) -> 2
                else -> 0
            }
            row to (match + if (year!=null && match in 4..6 && row.releaseYear==year) 7 else 0)
        }
        return top.sortedByDescending { it.second }.map { it.first } + raw.drop(30)
    }
}
