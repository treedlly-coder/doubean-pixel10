package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Opt-in public read test. Does not install the app or access any login state. */
class PublicContract {
    @Test fun realSearchAndDistribution() = runBlocking {
        for ((section,id) in listOf(Section.BOOK to "2567698",Section.MOVIE to "1292052",Section.TV to "1393859")) {
            val landing=Catalog.landing(section)
            val hero=showcase(section,landing)
            check(landing.isNotEmpty() && hero.isNotEmpty())
            check((hero+(landing-hero.toSet())).map { it.page }.toSet().size==landing.size)
            println("LIVE OK showcase "+section+" featured="+hero.size+" grid="+(landing.size-hero.size))
            delay(1100)
            val type=section.name.lowercase()
            val title=Title(id,"",null,"",section)
            val info=DetailsSource.structured(Catalog.get("https://m.douban.com/rexxar/api/v2/$type/$id",
                "https://m.douban.com/$type/"),title)
            check(info.facts.isNotEmpty() && info.artwork.isNotEmpty() && info.score.isNotEmpty())
            check(Companions.creator(title,info).isNotBlank())
            if (section==Section.BOOK) check(info.contents.isNotBlank() && info.authorIntro.isNotBlank())
            println("LIVE OK details $section facts="+info.facts.size+" backdrop="+(info.backdrop!=null))
            delay(1000)
            if (section!=Section.BOOK) {
                val still=DetailsSource.featureStill(title)
                check(still==info.backdrop)
                println("LIVE OK featureStill "+section+" available="+(still!=null))
                delay(1100)
            }
            val comments=Comments.load(title,0)
            val recent=Comments.filtered(comments.rows,0,true)
            check(recent.isNotEmpty() && recent.zipWithNext().all { it.first.time>=it.second.time })
            check((1..5).any { Comments.filtered(recent,it,false).isNotEmpty() })
            println("LIVE OK comments $section rows="+recent.size)
            delay(1100)
            val latest=Comments.load(title,0,true)
            check(latest.rows.isNotEmpty())
            println("LIVE OK latest $section count="+latest.rows.size+" chronological="+Comments.newestFirst(latest.rows)+" changed="+(latest.rows.map{it.id}!=comments.rows.map{it.id})+" portraits="+latest.rows.count{it.avatar!=null})
            delay(1000)
        }
        for (year in Annual.years) {
            val tables=Annual.fetch(year)
            check(tables.size==5 && tables.all { it.prizes.size>=5 })
            println("LIVE OK annual $year "+tables.map { it.prizes.size })
            delay(900)
        }
        for ((type,f) in listOf(Section.BOOK to Facets(topic="历史",order=Order.SCORE),
            Section.BOOK to Facets(topic="考古",min=8.5f,order=Order.POPULAR),
            Section.BOOK to Facets(period="1990年代",order=Order.POPULAR),
            Section.MOVIE to Facets("剧情","美国","1990年代",8.5f,order=Order.POPULAR),
            Section.MOVIE to Facets(period="2010年代",order=Order.NEWEST),
            Section.TV to Facets(period="2023",order=Order.POPULAR),
            Section.TV to Facets("剧情","英国",order=Order.SCORE))) {
            val page=Explore.page(type,f,0)
            val rows=f.applyTo(page.rows,false)
            check(rows.isNotEmpty() && rows.any { it.image!=null } && rows.all { it.section==type })
            println("LIVE OK discovery $type ${f.label} ${rows.size} cursor=${page.next}")
            delay(900)
            if (f.topic=="历史") {
                val second=Explore.page(type,f,checkNotNull(page.next))
                check(second.rows.any { t -> page.rows.none { it.id==t.id } })
                println("LIVE OK next book ${second.rows.size}")
                delay(900)
            }
        }
        for (type in Section.entries) {
            val f=Facets(rare=true,order=Order.SCORE)
            var requests=0
            val feed=Explore.batch(f,SearchFeed()) { offset ->
                requests++
                Explore.page(type,f,offset)
            }
            val visible=f.applyTo(feed.rows,false)
            println("LIVE OK sample $type rare count="+visible.size+" requests="+requests+" failure="+feed.failure)
            check(feed.failure==null && requests in 1..3 && visible.isNotEmpty() && visible.all { it.votes in 50..9999 })
            delay(1000)
        }
        for ((book,term) in listOf(true to "鲁迅",false to "诺兰",false to "张曼玉")) {
            val tips=Hints.load(book,term)
            check(tips.any { it.person })
            println("LIVE OK person "+tips.count { it.person })
            val hint=tips.first { it.person }
            delay(1100)
            val profile=People.biography(PersonRef(hint.label,if(book) "作者" else "影人",hint=hint))
            println("LIVE OK profile book="+book+" intro="+profile.bio.length+" fields="+profile.info.length+" portrait="+(profile.portrait!=null))
            delay(1000)
        }
        suspend fun checkSearch(q:String, books:Boolean, expected:Section, paginate:Boolean=false) {
            val term = SubjectSearch.normalize(q)
            val data = SubjectSearch.page(books,term,0)
            check(!data.limited && data.rows.any { it.section == expected && it.image != null })
            check(data.rows.all { it.title.isNotBlank() && it.id.matches(Regex("[0-9]{1,16}")) })
            if (term == "三体") {
                check(data.rows.any { it.title == term && it.score.isNotEmpty() && it.votes>0 })
                if (!books) check(data.rows.any { it.section==Section.MOVIE })
                else {
                    val first=data.rows.first { it.title==term }
                    val others=Companions.candidates(first,"刘慈欣",true,data.rows)
                    println("LIVE OK edition candidates="+others.size)
                }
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
        for ((isBook,name) in listOf(true to "鲁迅",false to "克里斯托弗·诺兰")) {
            val set=SubjectSearch.page(isBook,name,0)
            val source=Title("1","",null,"",if (isBook) Section.BOOK else Section.MOVIE)
            val picks=Companions.candidates(source,name,false,set.rows)
            println("LIVE OK sample credits "+source.section+" matches="+picks.size+" rows="+set.rows.size+" sample="+set.rows.firstOrNull()?.subtitle?.take(66))
            check(picks.isNotEmpty())
            println("LIVE OK creator "+source.section+" count="+picks.size)
            delay(1100)
        }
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
