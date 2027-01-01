package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

internal data class EditionRow(val label: String, val current: String, val other: String)

internal object BookEditions {
    private val labels = listOf("作者", "译者", "出版社", "出版时间", "页数", "装帧", "定价", "ISBN", "评分", "评价人数")
    private val bookId = Regex("[0-9]{1,16}")

    // Only the selected edition needs a lookup. Its public page includes ISBN, binding
    // and price, so skip the extra chart and mobile requests used on the full detail page.
    suspend fun load(
        current: Title, selected: Title, read: suspend (String, String) -> String = Catalog::get
    ): Details = withContext(Dispatchers.IO) {
        require(current.section == Section.BOOK && selected.section == Section.BOOK &&
            current.id != selected.id && bookId.matches(current.id) && bookId.matches(selected.id))
        val raw = read(selected.page, "https://book.douban.com/")
        rejectVerificationPage(raw)
        val doc = Jsoup.parse(raw, selected.page)
        DetailsSource.parseDocument(doc, selected)
    }

    fun relation(official: Boolean, current: Details, selected: Details?): String {
        if (current.work != null && selected?.work != null && current.work != selected.work) return "作品编号不同"
        return if (official) "同一作品" else "可能相关"
    }

    fun rows(current: Title, info: Details, selected: Title, other: Details?): List<EditionRow> {
        fun value(label: String, item: Title, data: Details?): String = when (label) {
            "评分" -> data?.score?.takeIf(String::isNotBlank) ?: item.score
            "评价人数" -> (data?.votes?.takeIf { it > 0 } ?: item.votes).takeIf { it > 0 }?.let { "${it} 人" }.orEmpty()
            else -> data?.fact(label).orEmpty()
        }
        return labels.map { EditionRow(it, value(it, current, info), value(it, selected, other)) }
    }
}
