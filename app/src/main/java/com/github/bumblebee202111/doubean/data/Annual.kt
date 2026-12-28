package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.IOException

internal data class Prize(val rank:Int, val title:String, val credit:String, val score:String, val item:Title?)
internal data class AnnualList(val section:Section, val name:String, val prizes:List<Prize>)

internal object Annual {
    private val pages = linkedMapOf(2025 to "2026/01/15/4382",2024 to "2025/01/07/4363",
        2023 to "2024/01/10/4324",2022 to "2023/02/07/4297")
    val years get() = pages.keys.toList()
    private val link = Regex("""^https://(book|movie)\.douban\.com/subject/([0-9]{1,16})/?(?:[?#].*)?$""")
    private val boards = listOf("高分华语电影","高分外语电影","年度冷门佳片","高分华语剧集","年度图书")

    fun read(html:String):List<AnnualList> {
        val doc = Jsoup.parse(html)
        val tables = doc.select("table").take(5)
        // These four editions have the same order. Reject a changed page instead of
        // inferring a movie, series or book from an untrusted link.
        val body = doc.text()
        val tokens = listOf("华语电影","外语电影","冷门佳片","华语剧集","读书榜单")
        var pos = -1
        for (marker in tokens) {
            pos = body.indexOf(marker,pos+1)
            if (pos < 0) throw IOException("Unknown annual edition")
        }
        if (tables.size != 5) throw IOException("Missing annual table")
        return tables.mapIndexed { index, table ->
            val section = when (index) { 4 -> Section.BOOK; 3 -> Section.TV; else -> Section.MOVIE }
            val rows = table.select("tr")
            if (rows.firstOrNull()?.text()?.contains(if (index == 4) "图书" else "片名") != true)
                throw IOException("Unknown annual group")
            val entries = rows.drop(1).mapNotNull { row ->
                val cells = row.select("td")
                val rank = cells.firstOrNull()?.text()?.trim()?.takeWhile { it.isDigit() }?.toIntOrNull()
                    ?.takeIf { it in 1..10 } ?: return@mapNotNull null
                if (cells.size < 4) return@mapNotNull null
                val name = cells[1].text().trim().removeSurrounding("《","》")
                if (name.isBlank() || name == "空缺") return@mapNotNull null
                val credit = cells[2].text().trim()
                val stars = cells[3].text().trim().takeIf { (it.toDoubleOrNull() ?: -1.0) in 0.0..10.0 }.orEmpty()
                val id = link.matchEntire(cells[1].selectFirst("a[href]")?.attr("href").orEmpty())
                    ?.takeIf { it.groupValues[1] == section.site }?.groupValues?.get(2)
                Prize(rank,name,credit,stars,id?.let { Title(it,name,null,"",section,credit) })
            }.distinctBy { it.rank }
            if (entries.isEmpty()) throw IOException("Missing ranked items")
            AnnualList(section,boards[index],entries)
        }
    }

    suspend fun fetch(year:Int):List<AnnualList> = withContext(Dispatchers.IO) {
        read(Catalog.get("https://blog.douban.com/douban/${pages.getValue(year)}/","https://blog.douban.com/"))
    }
}
