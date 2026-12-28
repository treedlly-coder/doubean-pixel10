package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class Version26Test {
    private val book=Title("10","书","https://img1.doubanio.com/a","",Section.BOOK)
    private val movie=book.copy(section=Section.MOVIE)
    @Test fun bookLayout() {
        val rows=(1..6).map { book.copy(id=it.toString(),score=if(it==5) "8.6" else "") }
        val picks=showcase(Section.BOOK,rows)
        assertEquals(listOf("5","1","2"),picks.map { it.id })
        assertEquals(listOf("3","4","6"),(rows-picks.toSet()).map { it.id })
        assertEquals(4,showcase(Section.MOVIE,rows.map { it.copy(section=Section.MOVIE) }).size)
    }
    @Test fun fallbackLayout() {
        assertTrue(showcase(Section.BOOK,emptyList()).isEmpty())
        assertEquals(listOf(book),showcase(Section.BOOK,listOf(book,book,book.copy(id="11",image=null))))
    }
    @Test fun joinedCredits() {
        val rows=listOf("张三 李四 / 2022 / 出版社","[中] 李四、王五 / 2024","张三 / 李四 / 出版社","李四郎 / 2023")
            .mapIndexed { i,line->book.copy(id=i.toString(),subtitle=line) }
        assertEquals(rows.take(2),Companions.candidates(book,"李四",true,rows))
    }
    @Test fun directors() {
        val rows=listOf("2024 / 中国 / 剧情 / 张三 李四 / 甲","英国 / 剧情 / 李四 / 乙","2025 / 导演：李四 / 甲",
            "2024 / 中国 / 剧情 / 张三 / 李四").mapIndexed { i,line->movie.copy(id=i.toString(),subtitle=line) }
        assertEquals(rows.take(3),Companions.candidates(movie,"李四",false,rows))
    }
    @Test fun recoverableErrors() = runBlocking {
        for (e in listOf(CatalogHttp(404),CatalogHttp(502),java.net.SocketTimeoutException())) {
            assertNull(Companions.lookupVersions(book,"李四") { throw e })
        }
        assertEquals(emptyList<Title>(),Companions.lookupVersions(book,"") { "<html></html>" })
    }
    @Test fun noFallbackOnRestrictions() {
        for (e in listOf(SiteCheck(),CatalogHttp(403),CatalogHttp(429),kotlinx.coroutines.CancellationException())) {
            val thrown=runCatching { runBlocking { Companions.lookupVersions(book,"李四") { throw e } } }.exceptionOrNull()
            assertEquals(e.javaClass,thrown?.javaClass)
        }
    }
    @Test fun aliasesAndMissingFields() {
        val row=DetailsSource.parse("""<div id="info">首播: 2025-04-09<br>制片国家/地区: 英国<br>编剧: 乙<br>单集片长: 45分钟<br>IMDb: tt123</div>""",movie)
        assertEquals("英国",row.fact("地区"))
        assertEquals("2025-04-09",row.fact("上映"))
        val merged=mergeFacts(listOf("上映  2024"),row.facts)
        assertEquals(5,merged.size)
        assertEquals("乙",row.copy(facts=merged).fact("编剧"))
        assertEquals("2024",row.copy(facts=merged).fact("上映"))
    }
    @Test fun runtimeOnlyOnce() {
        assertEquals(listOf("片长  46分钟"),mergeFacts(listOf("片长  46分钟"),listOf("单集片长: 46分钟")))
    }
    @Test fun challengeCannotTriggerFallback() {
        for (html in listOf("<title>豆瓣安全验证</title>","<form action='https://sec.douban.com/verify'>")) {
            val failure=runCatching { runBlocking { Companions.lookupVersions(book,"作者") { html } } }.exceptionOrNull()
            assertTrue(failure is SiteCheck)
        }
        rejectVerificationPage("<title>三体 (豆瓣)</title><p>安全验证</p>")
        for (raw in listOf("""{"code":429}""","""{"code":403}""","""{"banned":1}""")) {
            val failure=runCatching { Catalog.collection(Section.BOOK,raw) }.exceptionOrNull()
            assertTrue(failure is SiteCheck || failure is CatalogHttp)
        }
    }
    @Test fun firstCreditFromJointByline() {
        for (byline in listOf("[美] 张三、李四","张三/李四","张三 / 李四")) {
            assertEquals("张三",Companions.creator(book,Details("","",listOf("作者  "+byline),emptyList(),emptyList())))
        }
    }
    @Test fun spoilerWords() {
        listOf("泄底","剧情剧透","剧洩","劇透").forEach { assertTrue(Comments.spoiler(it)) }
        assertFalse(Comments.spoiler("推荐阅读"))
    }
}
