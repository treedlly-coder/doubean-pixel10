package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import org.junit.Assert.*
import org.junit.Test

class Version25Test {
    private val book=Title("8","长安",null,"",Section.BOOK)
    @Test fun combineFactsWithoutDuplicates() {
        val info=DetailsSource.structured("""{"id":"8","author":["甲"],"pages":230,"pubdate":["2020"],"binding":"精装"}""",book)
        val merged=info.copy(facts=mergeFacts(info.facts,listOf("作者: 甲","出版年: 2021","ISBN: 9787536692930","译者：乙")))
        assertEquals("甲",merged.fact("作者"))
        assertEquals("精装",merged.fact("装帧"))
        assertEquals("2020",merged.fact("出版时间"))
        assertEquals("9787536692930",merged.fact("ISBN"))
        assertEquals("乙",merged.fact("译者"))
        assertEquals(6,merged.facts.size)
    }
    @Test fun acceptOnlySameSite() {
        val html="""<div id="info">作者: 甲</div><a href="//bad.example/works/1/">1</a><a href="/works/123/">全部版本</a>"""
        assertEquals("123",DetailsSource.parse(html,book).work)
        val editions="""<ul class="subject-list">
            <li><h2><a href="/subject/1/">新版</a></h2><div class="pub">甲 / 乙</div></li>
            <li><h2><a href="/subject/8/">当前</a></h2></li>
            <li><h2><a href="//book.douban.com.example.com/subject/9/">错误</a></h2></li></ul>"""
        assertEquals("1",Companions.editions(book,editions).single().id)
        assertNull(stillUrl("http://img1.doubanio.com/a"))
        assertNull(stillUrl("https://img1.doubanio.com.bad.example/a"))
        assertNotNull(stillUrl("https://img1.doubanio.com/a"))
    }
    @Test fun exactCandidatesOnly() {
        val v=book.copy(id="2",subtitle="[中] 甲 / 2024 / 出版社",title="长安（新版）")
        val rows=listOf(book,v,v,v.copy(id="3",subtitle="乙 / 2024 / 甲"),v.copy(id="4",title="长安城"))
        assertEquals(listOf(v),Companions.candidates(book,"甲",true,rows))
        assertTrue(Companions.candidates(book,"",true,rows).isEmpty())
        val movie=book.copy(section=Section.MOVIE)
        val show=v.copy(section=Section.TV,subtitle="2024 / 英国 / 剧情 / 甲 / 乙")
        assertEquals(listOf(show),Companions.candidates(movie,"甲",false,listOf(show,v)))
        assertTrue(Companions.candidates(movie,"乙",false,listOf(show)).isEmpty())
    }
    @Test fun filterAndTimeSort() {
        val rows=Comments.parse("""{"interests":[
            {"id":1,"comment":"甲","rating":{"value":4},"create_time":"2026-01-01 10:05:01"},
            {"id":2,"comment":"有剧透","rating":{"value":4},"create_time":"2026-01-01 10:05:03"},
            {"id":3,"comment":"丙","is_spoiler":true}]}""",0).rows
        assertTrue(rows[1].spoiler && rows[2].spoiler)
        assertEquals(listOf("2","1"),Comments.filtered(rows,4,true).map { it.id })
        assertEquals(rows,Comments.filtered(rows,0,false))
        assertTrue(Comments.filtered(rows,1,false).isEmpty())
    }
    @Test fun malformedAndBlocked() {
        assertThrows(SiteCheck::class.java) { Comments.parse("""{"banned":"verify","interests":[]}""",0) }
        assertThrows(CatalogHttp::class.java) { Comments.parse("""{"code":429,"interests":[]}""",0) }
        val html="""<div id="info">导演: 甲</div><div class="review-item"><h2><a href="/review/12x">标题</a></h2></div>"""
        assertTrue(DetailsSource.parse(html,book).reviews.isEmpty())
    }
}
