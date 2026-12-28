package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Opt-in public read test. Does not install the app or access any login state. */
class PublicContract {
    @Test fun realSearchAndDistribution() = runBlocking {
        suspend fun checkSearch(q:String, books:Boolean, expected:Section, paginate:Boolean=false) {
            val term = SubjectSearch.normalize(q)
            val data = SubjectSearch.page(books,term,0)
            check(!data.limited && data.rows.any { it.section == expected && it.image != null })
            check(data.rows.all { it.title.isNotBlank() && it.id.matches(Regex("[0-9]{1,16}")) })
            if (term == "三体") {
                check(data.rows.any { it.title == term && it.score.isNotEmpty() && it.votes>0 })
                if (!books) check(data.rows.any { it.section==Section.MOVIE })
            }
            if (SubjectSearch.isIsbn(term)) check(data.rows.any { it.title == "三体" })
            println("LIVE OK $expected first ${data.rows.size} next ${data.next}")
            delay(1000)
            if (paginate) {
                val batch = SubjectSearch.page(books,term,checkNotNull(data.next))
                val combined = SearchFeed().append(data).append(batch)
                check(combined.rows.size > data.rows.size)
                check(combined.rows.distinctBy { it.page }.size == combined.rows.size)
                println("LIVE OK $expected unique after second ${combined.rows.size}")
                delay(1000)
            }
        }
        checkSearch("《三体》",true,Section.BOOK,true)
        checkSearch("三体",false,Section.TV,true)
        checkSearch("ISBN 978-7-5366-9293-0",true,Section.BOOK)
        checkSearch("Breaking Bad",false,Section.TV)
        checkSearch("鲁迅",true,Section.BOOK)
        checkSearch("张曼玉",false,Section.MOVIE)
        val backup = Catalog.get("https://m.douban.com/rexxar/api/v2/search?q=%E4%B8%89%E4%BD%93&count=15",
            "https://m.douban.com/search/")
        check(SubjectSearch.parse(true,backup,0).rows.isNotEmpty())
        check(SubjectSearch.parse(false,backup,0).rows.isNotEmpty())
        println("LIVE OK native fallback both sources")
        delay(1000)
        for ((kind,id) in listOf("book" to "1007305","movie" to "1292052","tv" to "1393859")) {
            val raw=Catalog.get("https://m.douban.com/rexxar/api/v2/$kind/$id/rating",
                "https://m.douban.com/$kind/subject/$id/")
            check(Distribution.json(raw).size == 5)
            println("LIVE OK $kind distribution")
            delay(1000)
        }
    }
}
