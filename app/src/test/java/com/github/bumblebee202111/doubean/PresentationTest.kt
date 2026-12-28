package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import com.github.bumblebee202111.doubean.ui.Overview
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*

class PresentationTest {
    @Test fun supportedTotalsAndProfileOnly() {
        val raw = JSONObject("""{"owner":"99","profile":{"name":"读者","avatar":"https://example.org/a.png"},
            "counts":{"wish":0,"do":-1,"collect":28},"rows":[{"title":"书","id":"9","updated":"2026-10-02T08:22:00"}]}""")
        val page = AccountData.rows(raw, Section.BOOK, 0)
        assertEquals(mapOf("wish" to 0,"collect" to 28),page.counts)
        assertEquals("读者",page.name)
        assertNull(page.avatar)
        assertEquals("2026-10-02 08:22:00",page.rows.single().time)
        assertTrue(AccountData.rows(JSONObject("""{"rows":[]}"""), Section.MOVIE, 0).counts.isEmpty())
    }

    @Test fun noMixingOfProfiles() {
        val overview = Overview()
        val first = RecordPage(emptyList(), 0, mapOf("wish" to 9), "123")
        overview.accept(Section.BOOK,first)
        overview.accept(Section.BOOK,first.copy(counts = mapOf("collect" to 8)))
        assertEquals(2, overview.shelves.getValue(Section.BOOK).counts.size)
        overview.accept(Section.MOVIE,first.copy(owner = "321"))
        assertFalse(overview.shelves.containsKey(Section.BOOK))
        overview.accept(Section.BOOK,first.copy(owner = ""))
        assertFalse(overview.shelves.containsKey(Section.MOVIE))
        overview.clear()
        assertTrue(overview.shelves.isEmpty())
    }

    @Test fun castAndFallback() {
        val title = Title("23", "海", null,"",Section.MOVIE)
        val detail = DetailsSource.structured("""{"id":"23","intro":"远航","actors":[{"name":"甲","pic":{"normal":"https://img1.doubanio.com/a.jpg"}},{"name":"乙"}]}""", title)
        assertEquals(listOf("甲","乙"),detail.cast.map { it.name })
        assertNotNull(detail.cast.first().avatar)
        assertNull(detail.cast.last().avatar)
        val web = DetailsSource.parse("""<div id="info">电影</div><div id="celebrities"><div class="celebrity"><div class="avatar" style="background:url('https://img1.doubanio.com/b.jpg')"></div><span class="name">丙</span></div></div>""",title)
        assertEquals("https://img1.doubanio.com/b.jpg",web.cast.single().avatar)
    }
}
