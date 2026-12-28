package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AccountDataTest {
    @Test fun scoreAndVotesAreSeparateFromPersonalStars() {
        val subject = Catalog.collection(Section.TV, """{"subject_collection_items":[{"id":5,"title":"甲","rating":{"value":8.9,"count":42909}}]}""").single()
        assertEquals("8.9",subject.score)
        assertEquals(42909,subject.votes)
        val detail = DetailsSource.structured("""{"id":5,"intro":"乙","rating":{"value":8.8,"count":43010}}""",subject)
        assertEquals(43010,detail.votes)
        assertEquals("8.8",detail.score)
    }
    @Test fun unratedSubjectDoesNotGetZero() {
        assertEquals("",JSONObject("""{"rating":{"value":0}}""").publicScore())
        assertEquals("",JSONObject("""{"rating":null}""").publicScore())
    }
    @Test fun libraryPageIsDeduplicatedAndLimited() {
        val json = JSONObject("""{"rows":[{"id":"12","title":"书","stars":4,"image":"https://example.org/x"},
            {"id":"12","title":"书"},{"id":"xyz","title":"无效"}],"next":15}""")
        val page = AccountData.rows(json,Section.BOOK,0)
        assertEquals(15,page.next)
        val record = page.rows.single()
        assertNull(record.title.image)
        assertEquals("https://book.douban.com/subject/12/",record.title.page)
        assertEquals("",record.title.score)
        assertEquals(4,record.stars)
        assertEquals(0,AccountData.rows(json,Section.BOOK,15).next)
    }
    @Test fun confirmedSave() {
        assertEquals(4,AccountData.decode(JSONObject("""{"stars":4,"status":"collect"}"""),4).stars)
    }
    @Test(expected=SessionProblem::class) fun wrongStarsAreNotSuccess() {
        AccountData.decode(JSONObject("""{"stars":3,"status":"collect"}"""),4)
    }
    @Test(expected=SessionProblem::class) fun wrongStatusIsNotSuccess() {
        AccountData.decode(JSONObject("""{"stars":4,"status":"wish"}"""),4)
    }

    @Test fun marksWithoutStars() {
        for (state in listOf("wish","do","collect")) {
            assertTrue(MarkDraft(state).matches(PersonalRating(0,state)))
            assertFalse(MarkDraft(state).matches(PersonalRating(0,"")))
        }
        assertTrue(MarkDraft("collect",4).matches(PersonalRating(4,"collect")))
        assertFalse(MarkDraft("collect",4).matches(PersonalRating(3,"collect")))
        assertFalse(MarkDraft("collect",4).matches(PersonalRating(4,"wish")))
        assertEquals("在看",MarkDraft("do").describe(false))
        assertEquals("在读",MarkDraft("do").describe(true))
    }
    @Test(expected=IllegalArgumentException::class) fun noStarsForWish() {
        MarkDraft("wish",3)
    }
}
