package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder

class ExploreTest {
    private val book=Title("1","南北朝",null,"",Section.BOOK,"某作者 / 1995年 / 出版社",score="8.5",votes=750)

    @Test fun topicRange() {
        val options=Facets("历史","日本","1990年代",8.5f,9.5f,Order.NEWEST)
        val url=URLDecoder.decode(Explore.url(Section.BOOK,options,24),"UTF-8")
        assertTrue(url.contains("start=24&count=24&tags=历史,日本,90年代&sort=R&score_range=8,10"))
        assertTrue(URLDecoder.decode(Explore.url(Section.TV,options.copy(period="2010年代"),0),"UTF-8").contains("2010年代"))
        assertTrue(options.accepts(book))
        assertFalse(options.accepts(book.copy(score="8.4")))
        assertFalse(options.accepts(book.copy(year="2000")))
        assertFalse(options.accepts(book.copy(score="")))
    }
    @Test fun rareBoundary() {
        val filters=Facets(rare=true)
        assertTrue(filters.accepts(book.copy(votes=50,score="8.0")))
        assertTrue(filters.accepts(book.copy(votes=9999)))
        assertFalse(filters.accepts(book.copy(votes=49)))
        assertFalse(filters.accepts(book.copy(votes=10000)))
        assertFalse(filters.accepts(book.copy(score="7.9")))
    }
    @Test fun localOrder() {
        val other=book.copy(id="2",votes=10000,score="8.1",year="2012")
        for (sort in listOf(Order.NEWEST,Order.POPULAR))
            assertEquals(other,Facets(order=sort).applyTo(listOf(book,other),true).first())
        assertEquals(book,Facets(order=Order.SCORE).applyTo(listOf(other,book),true).first())
    }
    @Test fun skipCharts() {
        val page=Explore.parse(Section.BOOK,"""{"start":0,"count":2,"total":9,"items":[
            {"type":"book","id":"1","title":"甲"},{"type":"chart","id":"2","title":"忽略"},
            {"type":"book","id":"3","title":"乙"}]}""",0)
        assertEquals(2,page.next)
        assertEquals(listOf("1","3"),page.rows.map { it.id })
    }
    @Test fun aliasesAndHints() {
        val tips=Hints.parse(false,"""[
           {"type":"movie","title":"剧集","sub_title":"Breaking Bad","id":"2","url":"https://movie.douban.com/subject/2/"},
           {"type":"celebrity","title":"导演","id":"3","url":"https://movie.douban.com/celebrity/3/"},
           {"type":"movie","title":"假","id":"4","url":"https://example.org/subject/4/"}]""")
        assertEquals(2,tips.size)
        assertTrue(tips.last().person)
        assertEquals(0,tips.first().targetTab)
        assertEquals(0,tips.last().targetTab)
        assertEquals(1,tips.last().copy(book=true).targetTab)
        val show=book.copy(id="2",section=Section.TV,title="剧集")
        assertEquals(show,Hints.prioritize(listOf(book,show),"breaking bad",tips).first())
    }
    @Test fun annualRejectsUnknownTables() {
        assertThrows(java.io.IOException::class.java) { Annual.read("<html>not available</html>") }
        val html=listOf("华语电影","外语电影","冷门佳片","华语剧集","读书榜单").mapIndexed { i,head ->
            val category=if (i==4) "图书" else "片名"
            """<p>$head</p><table><tr><td>$category</td></tr><tr><td>1、</td><td><a href="https://movie.douban.com/subject/12/">甲</a></td><td>乙</td><td>8.9</td></tr></table>"""
        }.joinToString("")
        val rows=Annual.read(html)
        assertEquals(Section.TV,rows[3].prizes.first().item?.section)
        assertNull(rows.last().prizes.first().item)
    }
    @Test fun boundedRareFetch() = kotlinx.coroutines.runBlocking {
        var count=0
        val rare=Facets(rare=true)
        val feed=Explore.batch(rare,SearchFeed()) { start ->
            count++
            SearchBatch(listOf(book.copy(id=start.toString(),votes=10001)),start+24)
        }
        assertEquals(3,count)
        assertEquals(72,feed.next)
        val found=Explore.batch(rare,feed) { start ->
            count++
            SearchBatch(listOf(book.copy(id="99")),start+24)
        }
        assertEquals(4,count)
        assertEquals(1,rare.applyTo(found.rows,false).size)
        val denied=Explore.batch(rare,found) {
            count++
            throw CatalogHttp(403)
        }
        assertEquals(5,count)
        assertEquals(found.rows,denied.rows)
        assertEquals(found.next,denied.next)
        assertTrue(denied.failure.orEmpty().contains("403"))
    }

    @Test fun challengeAndUncountedPage() {
        assertThrows(SiteCheck::class.java) {
            Explore.parse(Section.TV,"""{"banned":"验证","items":[]}""",0)
        }
        val page=Explore.parse(Section.BOOK,"""{"count":2,"items":[
            {"type":"book","id":"4","title":"甲"},{"type":"chart","id":"9","title":"乙"}]}""",0)
        assertEquals(2,page.next)
    }
}
