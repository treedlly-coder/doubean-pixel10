package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.Catalog
import com.github.bumblebee202111.doubean.data.Hints
import com.github.bumblebee202111.doubean.data.DetailsSource
import com.github.bumblebee202111.doubean.data.Title
import java.io.IOException
import com.github.bumblebee202111.doubean.data.Section
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    @Test fun webPolicy() = PolicyChecks.main(emptyArray())

    @Test fun onlyThreeSections() {
        assertEquals(listOf("图书", "电影", "电视剧"), Section.entries.map { it.title })
    }
    @Test fun movieWithoutRating() {
        val json = """{"subject_collection_items":[{"id":"5","title":"甲","rating":null,"cover":{"url":"https://example.org/m.jpg"}},{"id":"x","title":"乙"}]}"""
        val one = Catalog.collection(Section.MOVIE, json).single()
        assertEquals("https://movie.douban.com/subject/5/", one.page)
        assertEquals("https://example.org/m.jpg", one.image)
        assertFalse(one.note.contains("NaN"))
    }
    @Test fun bookLayout() {
        val html = """<li><img src="https://example.org/b"><h2><a href="/subject/9/">乙</a></h2><p class="pub">作者 / 出版社</p></li>"""
        val book = Catalog.books(html).single()
        assertEquals("作者", book.note)
        assertEquals("乙", book.title)
        assertEquals("https://book.douban.com/subject/9/", book.page)
    }
    @Test fun excludesNonSubjectsAndOtherSites() {
        val json = """[{"id":"1","title":"甲","type":"movie","url":"https://movie.douban.com/subject/1/"},
            {"id":"2","title":"乙","type":"movie","url":"https://movie.douban.com/celebrity/2/"},
            {"id":"3","title":"丙","type":"movie","url":"https://music.douban.com/subject/3/"}]"""
        assertEquals("甲", Hints.parse(false, json).single().label)
        assertTrue(Hints.parse(true, json).isEmpty())
    }
    @Test fun queryEncoding() {
        assertTrue(com.github.bumblebee202111.doubean.data.SubjectSearch.url(true,"a&b",0).contains("q=a%26b&"))
    }
    @Test fun parsesDetailsWithoutReviews() {
        val subject = Title("10", "示例", null, "", Section.BOOK)
        val details = DetailsSource.parse("""<div id="info">作者 甲<br>出版社 乙</div>""", subject)
        assertEquals(2, details.facts.size)
        assertTrue(details.reviews.isEmpty())
    }
    @Test fun parsesReviewLink() {
        val subject = Title("11", "示例", null, "", Section.TV)
        val details = DetailsSource.parse("""<div id="info">导演 甲</div>
            <div class="review-item"><h2><a href="/review/18/">长评</a></h2></div>""", subject)
        assertEquals("18", details.reviews.single().id)
    }
    @Test fun ignoresScriptsWhenReadingReviews() {
        val html = """<article class="review-content"><p>第一段</p><script>bad()</script><p>第二段</p></article>"""
        assertEquals(listOf("第一段","第二段"), DetailsSource.paragraphs(html))
    }
    @Test(expected = IOException::class)
    fun loginWallIsNotADetail() {
        DetailsSource.parse("<form>登录</form>", Title("12", "示例", null, "", Section.MOVIE))
    }

    @Test fun posterAndSubtitleSurvivePartialFeed() {
        val subject = Catalog.collection(Section.MOVIE, """{"subject_collection_items":[{
            "id":"101","title":"甲","card_subtitle":"2026 / 科幻",
            "cover":{"url":"http://img9.doubanio.com/view/photo/a.jpg"},
            "pic":{"normal":"//img9.doubanio.com/view/photo/a.jpg","large":"https://img2.doubanio.com/b.jpg"}
        }]}""").single()
        assertEquals("2026 / 科幻", subject.subtitle)
        assertEquals(listOf("https://img9.doubanio.com/view/photo/a.jpg", "https://img2.doubanio.com/b.jpg"), subject.posters)
    }
    @Test fun newBookCollection() {
        val row = Catalog.collection(Section.BOOK, """{"subject_collection_items":[{"id":"421","title":"书",
            "card_subtitle":"某作者 / 出版社","cover":{"url":"https://img2.doubanio.com/view/book/a.jpg"}}]}""").single()
        assertEquals("https://book.douban.com/subject/421/", row.page)
        assertEquals("某作者", row.note)
        assertEquals("book_latest", row.section.listId)
    }
    @Test fun movieFromMobile() {
        val data = DetailsSource.structured("""{"id":"7","rating":{"value":5.7},"intro":"简介",
            "directors":[{"name":"甲"}],"genres":["动作","科幻"],"actors":[{"name":"乙"}],
            "cover_url":"https://img1.doubanio.com/a.jpg"}""", Title("7","甲",null,"",Section.MOVIE))
        assertEquals("5.7",data.score)
        assertEquals("简介",data.description)
        assertEquals(3,data.facts.size)
        assertEquals(1,data.artwork.size)
    }
    @Test fun tvFromMobile() {
        val data = DetailsSource.structured("""{"id":8,"intro":null,"episodes_count":12}""",
            Title("8","乙",null,"",Section.TV))
        assertTrue(data.description.isBlank())
        assertEquals("集数  12",data.facts.single())
    }
    @Test fun bookFromMobile() {
        val data = DetailsSource.structured("""{"id":"9","author":["甲","乙"],"press":["出版社"],"pages":"45"}""",
            Title("9","丙",null,"",Section.BOOK))
        assertEquals("作者  甲 / 乙",data.facts.first())
        assertEquals(3,data.facts.size)
    }
    @Test(expected = IOException::class) fun rejectWrongSubject() {
        DetailsSource.structured("""{"id":"5","intro":"其他影片"}""",Title("8","乙",null,"",Section.TV))
    }
    @Test(expected = IOException::class) fun challengeIsNotMobileData() {
        DetailsSource.structured("<html>验证</html>",Title("8","乙",null,"",Section.MOVIE))
    }
}
