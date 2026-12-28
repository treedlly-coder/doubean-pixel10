package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.PersonalRating
import com.github.bumblebee202111.doubean.ui.Overview
import com.github.bumblebee202111.doubean.feature.login.AccountData
import com.github.bumblebee202111.doubean.feature.login.SessionProblem
import org.junit.Assert.*
import org.junit.Test

class SearchTest {
    private val book = Title("1","三体",null,"",Section.BOOK)
    private val sample = """{"subjects":{"start":15,"total":36,"items":[
        {"layout":"subject","target_type":"movie","target":{"uri":"douban://douban.com/tv/123","id":"123","title":"三体","card_subtitle":"中国 / 剧情","year":"2023","rating":{"count":42,"value":8.4}}},
        {"target_type":"tv","target":{"id":"123","title":"重复"}},
        {"target_type":"movie","target":{"id":"1234","title":"电影"}},
        {"layout":"chart","target_type":"movie","target":{"id":"45","title":"榜单"}},
        {"target_type":"tv","target":{"id":"../","title":"坏数据"}},
        {"target_type":"tv","target":{"id":"56","uri":"douban://douban.com/tv/78","title":"跳转"}},
        {"target_type":"music","target":{"id":"987","title":"无关"}}]}}"""

    @Test fun normalize() {
        assertEquals("三体",SubjectSearch.normalize("  《三体》 "))
        assertEquals("Breaking Bad",SubjectSearch.normalize("Ｂreaking   Bad"))
        assertEquals("9787536692930",SubjectSearch.normalize("ISBN-13：978-7-5366-9293-0"))
        assertEquals("012345678X",SubjectSearch.normalize("0-12345678-x"))
        assertEquals("2001",SubjectSearch.normalize("2001"))
    }
    @Test fun nativeTargetsAndCursor() {
        val batch=SubjectSearch.parse(false,sample,15)
        assertEquals(22,batch.next)
        assertEquals(listOf(Section.TV,Section.MOVIE),batch.rows.map { it.section })
        val row=batch.rows.first()
        assertEquals("https://movie.douban.com/subject/123/",row.page)
        assertEquals(42,row.votes)
        assertTrue(row.subtitle.startsWith("2023"))
        assertTrue(SubjectSearch.parse(true,sample,15).rows.isEmpty())
    }
    @Test fun stalledPages() {
        val first=SearchFeed().append(SearchBatch(listOf(book),15))
        val last=first.append(SearchBatch(listOf(book),30)).append(SearchBatch(listOf(book),45))
        assertEquals(1,last.rows.size)
        assertNull(last.next)
        assertTrue(last.limited)
    }
    @Test fun failClosed() {
        assertThrows(SiteCheck::class.java) { SubjectSearch.parse(true,"""{"banned":"验证"}""",0) }
        assertThrows(CatalogHttp::class.java) { SubjectSearch.parse(true,"""{"code":429}""",0) }
        assertThrows(java.io.IOException::class.java) { SubjectSearch.parse(false,sample,0) }
    }
    @Test fun ranking() {
        val tv=book.copy(section=Section.TV)
        assertEquals(tv,SubjectSearch.ranked("三体",listOf(book.copy(title="三体全集")),listOf(tv)).first())
    }
    @Test fun badgeInvalidation() {
        val summary=Overview()
        summary.observed(book,PersonalRating(4,"collect"))
        assertEquals(4,summary.marks[book.page]?.stars)
        summary.observed(book,PersonalRating(0,""))
        assertTrue(summary.marks.isEmpty())
    }

    @Test fun onlyAppendKnownSameOwner() {
        val a = AccountData.desktopOwner("book","/people/reader-1/collect","collect",0)
        val b = AccountData.desktopOwner("book","/people/reader-2/collect","collect",15)
        assertTrue(AccountData.canAppend(a,AccountData.desktopOwner("book","/people/reader-1/collect","collect",15)))
        assertFalse(AccountData.canAppend(a,b))
        assertFalse(AccountData.canAppend("",""))
        assertFalse(AccountData.canAppend(a,""))
        assertFalse(AccountData.canAppend("123","uid:123"))
        assertThrows(SessionProblem::class.java) { AccountData.desktopOwner("movie","/people/../collect","collect",0) }
    }
    @Test fun normalizedQuerySurvivesPaging() {
        val tv = book.copy(section=Section.TV,title="三体")
        val first = SearchFeed().append(SearchBatch(listOf(tv),15,term="三体"))
        val second = first.append(SearchBatch(emptyList()))
        assertEquals("三体",second.term)
        assertEquals(tv,SubjectSearch.ranked(requireNotNull(second.term),listOf(book.copy(title="三体全集")),second.rows).first())
    }
}
