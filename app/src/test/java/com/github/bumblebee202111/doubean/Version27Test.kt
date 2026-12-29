package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.SceneGate
import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException

class Version27Test {
    private val film=Title("2","三体",null,"",Section.TV,"2023 / 中国 / 科幻 / 杨磊 / 张鲁一 于和伟",year="2023")
    @Test fun stopOnRestrictionOnly() {
        val gate=SceneGate()
        gate.failed(SocketTimeoutException())
        assertFalse(gate.blocked)
        gate.failed(CatalogHttp(429))
        assertTrue(gate.blocked)
        for (raw in listOf("""{"code":"403"}""","""{"code":429}""","""{"banned":1}""")) {
            for (call in listOf<()->Any>({Distribution.json(raw)},{Comments.parse(raw,0)})) {
                val e=runCatching { call() }.exceptionOrNull()
                assertTrue(e is SiteCheck || e is CatalogHttp)
            }
        }
    }
    @Test fun reviewsAndStars() {
        val rows=(0..5).map { ShortComment("$it","","","2026-12-2$it",it,0) }
        assertEquals(listOf(5,4),Comments.filtered(rows,Comments.GOOD,true).map { it.stars })
        assertEquals(listOf(1,2),Comments.filtered(rows,Comments.POOR,false).map { it.stars })
        assertEquals(3,Comments.filtered(rows,3,true).single().stars)
        assertFalse(Comments.newestFirst(rows))
        assertTrue(Comments.newestFirst(rows.reversed()))
        assertFalse(Comments.newestFirst(listOf(rows[0].copy(date=""))))
        assertFalse(Comments.newestFirst(listOf(rows[1].copy(time="2026-12-21 13:00:00"),rows[1].copy(time="2026-12-21 16:00:00"))))
        val row=Comments.parse("""{"interests":[{"id":1,"is_spoiler":1,"comment":"不显示","user":{"avatar":"https://bad.org/a"}}]}""",0).rows.single()
        assertTrue(row.spoiler)
        assertNull(row.avatar)
        assertTrue(Comments.spoiler("Spoiler alert"))
        assertEquals(listOf("甲","乙"),DetailsSource.paragraphs("<div class='review-content'><p>甲</p><button>分享</button><p>乙</p></div>"))
    }
    @Test fun rankAndDisambiguate() {
        val old=film.copy(id="3",year="2008")
        assertEquals(film,Hints.prioritize(listOf(old,film),"三体 (2023)",emptyList()).first())
        assertEquals("神奇女侠 1984",Hints.keyword("神奇女侠 1984"))
        assertEquals("1917",Hints.keyword("1917"))
        assertEquals(listOf("张三","李四","王五"),Companions.names("[美] 张三，李四;王五"))
        assertTrue(Companions.creditMatch(film,listOf("于和伟"),"演员"))
        assertFalse(Companions.creditMatch(film,listOf("和伟"),"演员"))
        assertFalse(Companions.creditMatch(film,listOf("张鲁一"),"导演"))
        assertTrue(Companions.creditMatch(film,listOf("杨磊"),"导演"))
    }
    @Test fun rejectMismatchedBiography() {
        val hint=Hint("张三","",true,false,"123")
        val html="<h1>张三</h1><div id='intro'><div class='all'>简介</div></div>"
        assertEquals("简介",People.parse(html,hint).bio)
        val mobile="<title>张三 - 豆瓣</title><meta name='description' content='"+"资料".repeat(20)+"'>"
        assertEquals("资料".repeat(20),People.parse(mobile,hint).bio)
        val book=Hints.parse(true,"""[{"type":"a","title":"李白","en_name":"Li Bai","pic":"https://img1.doubanio.com/p.jpg","url":"https://book.douban.com/author/123/","id":"123"}]""").single()
        assertNotNull(book.portrait)
        assertEquals("Li Bai",book.alias)
        assertThrows(java.io.IOException::class.java) { People.parse(html,hint.copy(label="张")) }
        assertThrows(SiteCheck::class.java) { People.parse("<title>安全验证</title>"+html,hint) }
    }
}
