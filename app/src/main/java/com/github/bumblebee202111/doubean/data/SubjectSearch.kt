package com.github.bumblebee202111.doubean.data

import android.icu.text.Transliterator
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.text.Normalizer

internal data class SearchBatch(val rows: List<Title>, val next: Int? = null, val limited: Boolean = false, val term:String? = null)
internal data class SearchFeed(val rows: List<Title> = emptyList(), val next: Int? = 0,
    val failure: String? = null, val limited: Boolean = false, val repeats: Int = 0, val term:String? = null) {
    fun append(batch: SearchBatch): SearchFeed {
        val combined = (rows + batch.rows).distinctBy { it.page }
        val stalled = if (combined.size == rows.size && batch.next != null) repeats + 1 else 0
        return SearchFeed(combined, batch.next?.takeIf { it > (next ?: -1) && stalled < 2 },
            limited = batch.limited || stalled >= 2, repeats = stalled, term = batch.term ?: term)
    }
}
internal fun Exception.accessLimited() = this is SiteCheck ||
    this is CatalogHttp && (status == 403 || status == 429)

internal fun Exception.readMessage() = when (this) {
    is SiteCheck -> "豆瓣需要验证，可在「我的」检查登录"
    is CatalogHttp -> when (status) {
        403 -> "豆瓣暂时拒绝访问，请稍后再试（403）"
        429 -> "请求过于频繁，请稍后再试（429）"
        else -> "豆瓣暂时不可用（$status）"
    }
    is java.net.SocketTimeoutException -> "网络超时，请检查连接"
    is java.net.UnknownHostException -> "无法连接豆瓣，请检查网络"
    else -> "暂时无法读取数据，请稍后重试"
}

internal object SubjectSearch {
    private const val PAGE = 15
    private val uriKind = Regex("^douban://douban[.]com/(book|movie|tv)/([0-9]{1,16})(?:[/?#]|$)")
    private val spaces = Regex("[\\s\\p{Z}]+")
    private val isbn = Regex("(?:97[89][0-9]{10}|[0-9]{9}[0-9Xx])")
    private val traditional by lazy {
        runCatching { Transliterator.getInstance("Traditional-Simplified") }.getOrNull()
    }

    private val isbnPrefix = Regex("""(?i)^ISBN(?:-1[03])?\s*:?\s*""")
    private val delimiters = Regex("[ ‐‑–—-]")
    fun normalize(raw: String): String {
        val text = Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().trim('《','》','“','”','"')
            .replace(spaces," ").trim()
        val digits = text.replace(isbnPrefix,"").replace(delimiters,"")
        return if (digits.matches(isbn)) digits.uppercase() else text
    }

    fun isIsbn(text: String) = text.matches(isbn)
    fun url(books: Boolean, text: String, start: Int): String {
        val type = if (books) "book" else "movie"
        return "https://m.douban.com/rexxar/api/v2/search/subjects?type=$type&q=" +
            URLEncoder.encode(text,"UTF-8") + "&start=$start&count=$PAGE"
    }

    private fun simple(name: String): String =
        if (name.any { it.code in 0x3400..0x9fff })
            traditional?.let { synchronized(it) { it.transliterate(name) } } ?: name
        else name

    // Only use fields already returned by subject search. Do not fan out into details.
    private fun JSONObject.names(vararg keys: String): List<String> = buildList {
        fun addName(value: Any?) {
            val text = when (value) {
                is JSONObject -> value.field("name")
                is String -> value.trim()
                else -> return
            }
            if (text.isNotEmpty()) add(text.take(120))
        }
        for (key in keys) {
            val list=optJSONArray(key)
            if (list==null) addName(opt(key))
            else for (i in 0 until minOf(list.length(),6)) addName(list.opt(i))
        }
    }.distinct()

    // A movie response contains movies AND television. Keep the wire order and
    // advance by all returned entries including collection charts and duplicates.
    fun parse(books: Boolean, raw: String, start: Int): SearchBatch {
        val root = JSONObject(raw)
        root.checkCatalogAccess()
        if (root.optInt("code",0) != 0) throw IOException("Search rejected")
        val page = root.getJSONObject("subjects")
        if (page.optInt("start",start) != start) throw IOException("Incorrect offset")
        val items = page.getJSONArray("items")
        val parsed = mutableListOf<Title>()
        for (i in 0 until items.length()) {
            val entry = items.optJSONObject(i) ?: continue
            val row = entry.optJSONObject("target") ?: entry
            val uri = uriKind.find(row.field("uri"))
            val kind = uri?.groupValues?.get(1) ?: entry.field("target_type").ifBlank { row.field("type") }
            val type = Section.entries.firstOrNull { it.name.equals(kind,true) } ?: continue
            if (books != (type == Section.BOOK)) continue
            if (entry.field("layout") !in setOf("", "subject")) continue
            val id = row.optString("id","").ifBlank { uri?.groupValues?.get(2) ?: entry.optString("target_id","") }
            if (uri != null && uri.groupValues[2] != id) continue
            if (row.field("title").isBlank()) continue
            row.put("id",id)
            val title = Catalog.collectionTitle(type,row) ?: continue
            val info = title.subtitle.ifBlank { row.field("abstract") }
            val aliases = row.names("original_title","aka","aka_cn","other_title","alt_title")
            val credits = if (books) row.names("author","authors").take(2) + row.names("publisher").take(1)
                          else row.names("directors","director").take(2)
            val desc = buildList {
                if (title.year.isNotBlank() && title.year !in info) add(title.year)
                addAll(credits.filterNot { it in info })
                if (info.isNotBlank()) add(info)
            }.distinct().joinToString(" / ")
            val names = (listOf(title.title)+aliases).asSequence().take(10)
                .map { Hints.normalized(simple(it)) }.filter { it.isNotBlank() }.distinct().toList()
            parsed.add(title.copy(subtitle = desc, searchNames = names))
        }
        val next = start + items.length()
        val total = page.optInt("total",-1)
        val more = items.length() > 0 && (if (total >= 0) next < total else items.length() >= PAGE)
        return SearchBatch(parsed.distinctBy { it.page }, next.takeIf { more })
    }

    suspend fun page(books: Boolean, query: String, start: Int): SearchBatch = withContext(Dispatchers.IO) {
        val raw = simple(query)
        try {
            parse(books,Catalog.get(url(books,raw,start),"https://m.douban.com/search/"),start).copy(term=raw)
        } catch (e: Exception) {
            if (start > 0 || e !is CatalogHttp || e.status !in 500..599) throw e
            // Only a read-only, native fallback for an unavailable first page.
            val text = URLEncoder.encode(raw,"UTF-8")
            val source = Catalog.get("https://m.douban.com/rexxar/api/v2/search?q=$text&count=15",
                "https://m.douban.com/search/")
            val fallback = parse(books,source,0)
            if (fallback.rows.isEmpty()) throw e
            SearchBatch(fallback.rows, limited = true, term=raw)
        }
    }

    fun ranked(query: String, books: List<Title>, screen: List<Title>, tips: List<Hint> = emptyList()): List<Title> {
        val fifo = buildList<Title> {
            for (i in 0 until maxOf(books.size,screen.size)) {
                books.getOrNull(i)?.let { add(it) }
                screen.getOrNull(i)?.let { add(it) }
            }
        }
        return Hints.prioritize(fifo,query,tips)
    }
}
