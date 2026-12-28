package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CommentsTest {
    @Test fun offsetsCountRawRowsAndIgnoreNonComments() {
        val p = Comments.parse("""{"start":0,"total":8,"interests":[
            {"id":123,"comment":"  短评 ","rating":{"value":4,"max":5},"user":{"name":"甲"},"vote_count":15,"create_time":"2026-01-02 01:02:03"},
            {"id":"123","comment":"重复"},{"id":"4","comment":" "},
            {"id":5,"comment":"没有评分","rating":null}]}""",0)
        assertEquals(4,p.next)
        assertEquals(2,p.rows.size)
        assertEquals(ShortComment("123","甲","短评","2026-01-02",4,15,time="2026-01-02 01:02:03"),p.rows.first())
        assertEquals(0,p.rows.last().stars)
    }

    @Test fun endOfListAndEmptyPage() {
        val p = Comments.parse("""{"start":20,"total":21,"interests":[{"id":"32","comment":"尾页","rating":{"max":10,"value":6}}]}""",20)
        assertNull(p.next)
        assertEquals(3,p.rows.single().stars)
        assertNull(Comments.parse("""{"start":0,"total":0,"interests":[]}""",0).next)
    }

    @Test(expected=IOException::class) fun badResponseDoesNotMasqueradeAsEmpty() {
        Comments.parse("""{"error":"check"}""",0)
    }

    @Test(expected=IOException::class) fun rejectRepeatedPage() {
        Comments.parse("""{"start":0,"interests":[]}""",20)
    }

    @Test fun singleSubtitle() {
        val json = """{"subject_collection_items":[{"id":"8","title":"书","card_subtitle":"作者 / 年份","info":"作者/年份"}]}"""
        assertEquals("作者 / 年份",Catalog.collection(Section.BOOK,json).single().subtitle)
    }
}
