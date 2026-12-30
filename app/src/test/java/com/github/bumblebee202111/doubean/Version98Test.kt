package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.ui.Overview
import com.github.bumblebee202111.doubean.feature.login.AccountProfile
import org.junit.Assert.*
import org.junit.Test

class Version98Test {
    private val item=Title("1","三国演义",null,"",Section.TV,year="1994")
    private val path="https://m.douban.com/movie/1"
    @Test fun cooldownLocalDenialDoesNotStopOtherResources() {
        var now = 0L
        val pause=ReadCooldown { now }
        pause.record("$path?start=0",CatalogHttp(403))
        assertEquals(403,assertThrows(CatalogHttp::class.java) { pause.check("$path?start=10") }.status)
        pause.check("$path/comments")
        pause.check(item.page)
        now=60_000
        pause.check(path)
    }
    @Test fun throttleAcrossEndpointsAndRespectRetryAfter() {
        var now=1L
        val pause=ReadCooldown { now }
        pause.record(path,CatalogHttp(429),"120")
        pause.record(item.page,CatalogHttp(429))
        now=120_000
        assertEquals(429,assertThrows(CatalogHttp::class.java) { pause.check(item.page) }.status)
        now++
        pause.check(item.page)
    }
    @Test fun verificationNotConfusedWithOrdinaryErrors() {
        var now=0L
        val pause=ReadCooldown { now }
        pause.record(path,CatalogHttp(500))
        pause.check(path)
        pause.record(path,SiteCheck(),"invalid date")
        assertThrows(SiteCheck::class.java) { pause.check(item.page) }
        now=60_000
        pause.check(item.page)
    }
    @Test fun deniedTwiceNeverPromisesAvailableShorts() {
        for (part in DetailPart.entries) {
            val error=requireNotNull(CatalogHttp(403).detailLimit(part))
            assertTrue("单独查看短评" in error.message)
            assertFalse("单独查看短评" in error.notice(true))
            assertTrue("长评" in error.notice(true,true))
            assertTrue("短评也暂时无法加载" in error.notice(true,true))
        }
    }
    @Test fun originalNamesCreditsAndWireCursor() {
        val page=SubjectSearch.parse(false,"""{"subjects":{"total":10,"items":[
           {"type":"tv","id":"21","title":"大明","year":"2020"},
           {"type":"tv","id":"22","title":"纸牌屋","year":"2013","directors":[{"name":"导演甲"}],
            "original_title":"House of Cards","aka":["纸牌人生","纸牌风云"]},
           {"type":"tv","id":"22","title":"重复"}]}}""",0)
        assertEquals(3,page.next)
        assertEquals(2,page.rows.size)
        assertTrue("导演甲" in page.rows.last().subtitle)
        for (name in listOf("House of Cards (2013)","纸牌风云")) {
            assertEquals("22",Hints.prioritize(page.rows,name,emptyList()).first().id)
        }
    }
    @Test fun authorsAndPublishersOnlyFromPublicResponse() {
        val page=SubjectSearch.parse(true,"""{"subjects":{"items":[
            {"type":"book","id":"12","title":"好书","author":["作者甲"],"publisher":"某出版社"}]}}""",0)
        assertEquals("作者甲 / 某出版社",page.rows.single().subtitle)
    }
    @Test fun literalNumericTitleAndDisambiguation() {
        val list=listOf(item.copy(id="2",year="2010"),item)
        for (q in listOf("三国演义 1994","三国演义（1994）")) {
            assertEquals(item,Hints.prioritize(list,q,emptyList()).first())
        }
        val literal=item.copy(title="神奇女侠 1984",year="2020")
        assertEquals(literal,Hints.prioritize(listOf(item.copy(title="神奇女侠",year="1984"),literal),
            "神奇女侠 1984",emptyList()).first())
        assertEquals("1984",Hints.keyword("1984"))
    }
    @Test fun paragraphWhitespaceIsBounded() {
        assertEquals("第一行\n第二行\n\n最后一段",Comments.paragraphs("第一行\r\n第二行\n \n\n\t\n最后一段"))
    }
    @Test fun expiredOrEvictedDetailsAreNotReplayed() {
        var time=0L
        val cache=PreviewCache<String,Title>(2,300_000) { time }
        cache["a"]=item
        cache["b"]=item
        cache.remove("b")
        assertNull(cache["b"])
        time=299_999
        assertEquals(item,cache["a"])
        time++
        assertNull(cache["a"])
    }
    @Test fun clearingAnAvatarDoesNotSuppressSameAddressRetry() {
        val state=Overview()
        val photo=AccountProfile("123","小明","https://img.doubanio.com/portrait.jpg")
        state.identify(photo)
        val start=state.avatarRefresh
        val token=state.avatarGeneration
        state.avatarError(photo,token)
        state.evictAvatar()
        assertEquals(start,state.avatarRefresh)
        assertNotEquals(token,state.avatarGeneration)
        if (state.avatarRefresh==start) state.retryAvatar()
        state.avatarError(photo,token)
        assertNull(state.failedAvatar)
        assertEquals(start+1,state.avatarRefresh)
    }
}
