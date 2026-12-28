package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import com.github.bumblebee202111.doubean.ui.Overview
import org.jsoup.Jsoup
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class Version22Test {
    private val book = Title("1","甲",null,"",Section.BOOK)

    @Test fun chartAscendingAndComplete() {
        val good = Distribution.json("""{"stats":[0.0023,0.002,0.019,0.1316,0.845]}""")
        assertEquals(0.845,good.last(),0.00001)
        assertEquals(0.0023,good.first(),0.00001)
        for (stats in listOf("[]","[0,0,0,1]","[1,2,3,4,5]","[null,0,0,0,1]","[-1,1,1,0,0]","[0,0,0,0,0]")) {
            assertTrue(Distribution.json("""{"stats":$stats}""").isEmpty())
        }
        val rows = (5 downTo 1).joinToString("") {
            """<div><span class="stars$it"></span><span class="rating_per">${if (it == 5) 60 else 10}%</span></div>"""
        }
        assertEquals(listOf(.1,.1,.1,.1,.6), Distribution.html(Jsoup.parse("<div id=rating>$rows</div>")))
        assertTrue(Distribution.html(Jsoup.parse(rows)).isEmpty())
    }

    @Test fun categoryFiltersAndCache() {
        val title = book.copy(image="https://img1.doubanio.com/1.jpg",score="8.7",votes=112,note="★ 8.7")
        assertEquals(title,Catalog.collection(Section.BOOK,ShelfCache.encode(listOf(title))).single())
        val high = Section.BOOK.channels.first { it.sort == SortOrder.HIGH }
        assertEquals(listOf(title), high.arrange(listOf(book,title)))
        val latest = Section.TV.channels.first { it.sort == SortOrder.NEW }
        assertEquals("2026",latest.arrange(listOf(book.copy(subtitle="2023 / 美国"),book.copy(year="2026"))).first().year)
    }

    @Test fun bookSearchOnlyAndMetadata() {
        val json = """{"subjects":{"items":[
            {"layout":"subject","target_type":"book","target":{"id":"1","title":"甲","rating":{"value":8.4}}},
            {"layout":"subject","target_type":"movie","target":{"id":"2","title":"乙"}},
            {"layout":"ad","target_type":"book","target":{"id":"3","title":"广告"}}]}}"""
        assertEquals("8.4",Catalog.searchResults(Section.BOOK,json).single().score)
        assertEquals("乙",Catalog.searchResults(Section.MOVIE,json).single().title)
        val detail = DetailsSource.structured("""{"id":"1","intro":"书","author_intro":"甲","catalog":"序","price":"33"}""",book)
        assertEquals("甲", detail.authorIntro)
        assertEquals("序", detail.contents)
        assertTrue(detail.facts.any { it.contains("33") })
        val rows = JSONArray("""[{"id":"1","type":"book","title":"甲"},{"id":"2","type":"book","title":"乙"},{"id":"3","type":"movie","title":"丙"}]""")
        assertEquals("乙", Catalog.parseRelated(book,rows).single().title)
    }

    @Test fun marksIsolatedAfterWrite() {
        val state = Overview()
        state.accept(Section.BOOK,RecordPage(listOf(Record(book,0,status="wish")),0,owner="123"))
        assertEquals("wish",state.marks[book.page]?.status)
        state.saved(book,PersonalRating(5,"collect"))
        assertTrue(state.shelves.isEmpty())
        assertEquals(5,state.marks[book.page]?.stars)
        state.accept(Section.MOVIE,RecordPage(emptyList(),0,owner="456"))
        assertTrue(state.marks.isEmpty())
    }
}
