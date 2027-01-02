package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class BookEditions999Test {
    private val book = Title("7", "长安", null, "", Section.BOOK, score = "8.1", votes = 28)
    private val selected = Title("8", "长安（再版）", null, "", Section.BOOK)
    private val current = Details("", "", listOf("作者  甲", "译者  乙", "出版社  初版社"), emptyList(), work = "11")
    private val html = """
        <link rel="canonical" href="/subject/8/"><meta property="og:url" content="https://book.douban.com/subject/8">
        <div id="info">作者: 甲<br>译者：丙<br>出版社: 新版社<br>出版年: 2025-05<br>
        页数: 250<br>装帧: 精装<br>定价: 36 元<br>ISBN: 9780000000002<br></div>
        <strong class="rating_num">9.1</strong><span property="v:votes">1,203</span>
        <a href="/works/11/">全部版本</a>
    """.trimIndent()

    @Test fun singlePublicReadForSelectedEditionWithExactMetadata() = runBlocking {
        val requests = mutableListOf<String>()
        val data = BookEditions.load(book, selected) { url, _ -> requests += url; html }
        assertEquals(listOf(selected.page), requests)
        val rows = BookEditions.rows(book, current, selected, data)
        assertEquals(listOf("作者", "译者", "出版社", "出版时间", "页数", "装帧", "定价", "ISBN", "评分", "评价人数"),
            rows.map { it.label })
        assertEquals(listOf("甲", "丙", "新版社", "2025-05", "250", "精装", "36 元", "9780000000002", "9.1", "1,203 人"),
            rows.map { it.other })
        assertEquals("乙", rows[1].current)
        assertEquals("8.1", rows[8].current)
        assertEquals("28 人", rows[9].current)
        assertEquals("同一作品", BookEditions.relation(true, current, data))
        assertEquals("可能相关", BookEditions.relation(false, current, data))
        assertEquals("作品编号不同", BookEditions.relation(true, current, data.copy(work = "12")))
    }

    @Test fun missingValuesNeverBorrowedFromOtherColumnOrInvented() {
        val empty = Details("", "", emptyList(), emptyList())
        assertTrue(BookEditions.rows(book, current, selected, empty).all { it.other.isEmpty() })
        val rows = BookEditions.rows(book, current, selected.copy(votes = 54), null)
        assertEquals("54 人", rows.last().other)
        assertEquals("", rows.first { it.label == "评分" }.other)
    }

    @Test fun coverBeforeTitleAndWrongCachedEditionAreHandled() {
        val list = """<li class="subject-item"><a href="/subject/8/"><img></a>
            <h2><a href="/subject/8/">长安（再版）</a></h2></li>"""
        assertEquals("8", Companions.editions(book,list).single().id)
        assertThrows(IOException::class.java) { DetailsSource.parse(html,book) }
    }

    @Test fun rejectsCurrentMalformedAndNonBookBeforeNetwork() = runBlocking {
        var count = 0
        for (bad in listOf(book, selected.copy(id = "../9"), selected.copy(section = Section.TV))) {
            val error = runCatching { BookEditions.load(book, bad) { _, _ -> count++; html } }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException)
        }
        assertEquals(0, count)
    }

    @Test fun restrictedOrWrongEditionNeverTriggersSecondaryFetch() = runBlocking {
        for (denial in listOf(CatalogHttp(403), CatalogHttp(429), SiteCheck())) {
            var count = 0
            val error = runCatching {
                BookEditions.load(book, selected) { _, _ -> count++; throw denial }
            }.exceptionOrNull()
            // Debug coroutine stack recovery may copy an exception across Dispatchers.IO.
            assertEquals(denial.javaClass, error?.javaClass)
            assertEquals(denial.message, error?.message)
            assertEquals((denial as? CatalogHttp)?.status, (error as? CatalogHttp)?.status)
            assertEquals(1, count)
        }
        val verification = runCatching {
            BookEditions.load(book, selected) { _, _ -> "<title>安全验证</title>$html" }
        }.exceptionOrNull()
        assertTrue(verification is SiteCheck)
        val wrong = runCatching {
            BookEditions.load(book, selected) { _, _ -> html.replace("/subject/8/", "/subject/9/") }
        }.exceptionOrNull()
        assertTrue(wrong is IOException)
    }
}
