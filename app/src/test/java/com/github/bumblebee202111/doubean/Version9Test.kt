package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import com.github.bumblebee202111.doubean.feature.login.*
import com.github.bumblebee202111.doubean.ui.Overview
import com.github.bumblebee202111.doubean.ui.copyFields
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class Version9Test {
    private val pic = "https://img1.doubanio.com/icon/test.jpg"
    private val book = Title("42","测试作品",null,"",Section.BOOK)

    @Test fun accountDoesNotNeedAShelf() {
        val raw = JSONObject("""{"owner":"108","profile":{"name":"读者","avatar":"$pic"}}""")
        assertEquals(AccountProfile("108","读者",pic),AccountData.profile(raw))
        val o=Overview()
        o.identify(AccountData.profile(raw)!!)
        assertTrue(o.shelves.isEmpty())
        assertEquals("108",o.profile?.displayId)
        o.accept(Section.BOOK,RecordPage(emptyList(),0,owner="108"))
        assertEquals(pic,o.profile?.avatar)
    }

    @Test fun individualFieldsMergeAndFreshValuesWin() {
        val o=Overview()
        o.accept(Section.BOOK,RecordPage(emptyList(),0,owner="12",name="旧名"))
        o.accept(Section.MOVIE,RecordPage(emptyList(),0,owner="12",avatar=pic))
        assertEquals(AccountProfile("12","旧名",pic),o.profile)
        o.identify(AccountProfile("12","新名"))
        o.accept(Section.MOVIE,RecordPage(emptyList(),0,owner="12",name="旧名"))
        assertEquals(AccountProfile("12","新名",pic),o.profile)
        o.saved(book,PersonalRating(3,"collect"))
        assertEquals("新名",o.profile?.name)
    }

    @Test fun avatarOnlyRefreshUsesTheMergedName() {
        val o=Overview()
        o.identify(AccountProfile("12","原昵称"))
        o.identify(AccountProfile("12",avatar=pic))
        assertEquals("原昵称",o.profile?.name)
        assertEquals(pic,o.profile?.avatar)
        assertNull(o.missingNameHint)
        o.identify(AccountProfile("13",avatar=pic))
        assertNotNull(o.missingNameHint)
        assertTrue(o.profile!!.name.isBlank())
    }

    @Test fun staleAvatarCannotCrossRetryOrReloginWithSameUrl() {
        val o=Overview()
        val shown=AccountProfile("12",avatar=pic)
        o.identify(shown)
        val first=o.avatarGeneration
        o.identify(shown.copy(name="新昵称"))
        assertEquals(first,o.avatarGeneration)
        o.retryAvatar()
        o.avatarError(shown,first)
        assertNull(o.failedAvatar)
        val refresh=o.avatarRefresh
        val beforeEviction=o.avatarGeneration
        o.evictAvatar()
        assertEquals(refresh,o.avatarRefresh)
        o.avatarError(shown,beforeEviction)
        assertNull(o.failedAvatar)
        val retry=o.avatarGeneration
        o.clear()
        o.identify(shown)
        o.avatarError(shown,retry)
        assertNull(o.failedAvatar)
        o.avatarError(shown,o.avatarGeneration)
        assertEquals(pic,o.failedAvatar)
    }

    @Test fun delayedAvatarErrorBelongsToTheOwnerAndUrl() {
        val o=Overview()
        val shown=AccountProfile("12",avatar=pic)
        o.identify(shown)
        o.identify(shown.copy(name="新昵称"))
        o.avatarError(shown,o.avatarGeneration)
        assertEquals(pic,o.failedAvatar)
        o.retryAvatar()
        assertNull(o.failedAvatar)
        o.identify(shown.copy(avatar=pic+"?v=2"))
        o.avatarError(shown,o.avatarGeneration)
        assertNull(o.failedAvatar)
        o.identify(shown.copy(owner="13"))
        o.avatarError(shown,o.avatarGeneration)
        assertNull(o.failedAvatar)
        o.clear()
        o.avatarError(shown,o.avatarGeneration)
        assertNull(o.failedAvatar)
    }

    @Test fun desktopNumericAliasIsNotAMobileIdentity() {
        val o=Overview()
        o.identify(AccountProfile("12","前一位",pic))
        o.pending[book.page]=MarkDraft("wish")
        o.saved(book,PersonalRating(2,"collect"))
        o.accept(Section.MOVIE,RecordPage(emptyList(),0,owner="uid:12",name="另一位"))
        assertEquals("12",o.profile?.displayId)
        assertEquals("另一位",o.profile?.name)
        assertNull(o.profile?.avatar)
        assertTrue(o.marks.isEmpty() && o.pending.isEmpty())
        o.clear()
        assertNull(o.profile)
    }

    @Test fun anonymousAndUntrustedImagesAreRejected() {
        val raw = JSONObject("""{"profile":{"name":"名称","avatar":"$pic"}}""")
        assertNull(AccountData.profile(raw))
        raw.put("owner","9")
        for (url in listOf("https://doubanio.com.attacker.invalid/","https://x.douban.com:8989/x",
            "https://u@x.doubanio.com/x","https://:pw@x.doubanio.com/x","file:///test.png")) {
            raw.getJSONObject("profile").put("avatar",url)
            assertNull(AccountData.profile(raw)?.avatar)
        }
    }

    @Test fun quotesAndHeadingsKeepOrderAndNestedText() {
        val result=DetailsSource.articleBlocks("""<div class="review-content"><h2>开篇</h2><p>前<b>文</b></p>
            <blockquote><p>摘录</p><p>第二<b>行</b></p></blockquote>后文<script>ignore()</script></div>""")
        assertEquals(listOf("开篇","前文","摘录","第二行","后文"),result.map { it.text })
        assertEquals(listOf(BlockKind.HEADING,BlockKind.TEXT,BlockKind.QUOTE,BlockKind.QUOTE,BlockKind.TEXT),result.map {it.kind})
    }

    @Test fun copyOnlyPresentPublicFields() {
        val details=Details("8.6","",listOf("作者  甲 / 乙","ISBN  9780000000002"),emptyList())
        val fields=copyFields(book,details).toMap()
        assertEquals("甲 / 乙",fields["复制作者"])
        assertEquals("9780000000002",fields["复制 ISBN"])
        assertTrue(fields.getValue("复制完整作品信息").endsWith(book.page))
        assertFalse(copyFields(book,null).toMap().containsKey("复制 ISBN"))
        assertFalse(copyFields(book.copy(section=Section.TV),details).toMap().containsKey("复制 ISBN"))
    }

    @Test fun subjectTitleAndYearStillDisambiguate() {
        val tv = Title("32","三体",null,"",Section.TV,subtitle="2023 / 中国")
        val other=tv.copy(id="42",section=Section.MOVIE,subtitle="2000 / 中国")
        assertEquals(tv,Hints.prioritize(listOf(other,tv),"三体(2023)",emptyList()).first())
        assertEquals(listOf(tv),Facets(period="2023").applyTo(listOf(other,tv),true))
    }
}
