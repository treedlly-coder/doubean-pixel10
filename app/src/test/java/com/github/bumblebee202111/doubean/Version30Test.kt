package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class Version30Test {
    @Test fun publicPreviewsExpireEvenAfterHits() {
        var now=42L
        val cache = PreviewCache<String,Int>(2,100) { now }
        cache["a"]=1
        now+=50
        cache["b"]=2
        assertEquals(1,cache["a"])
        cache["c"]=3
        assertNull(cache["b"])
        now+=50
        assertNull(cache["a"])
        assertEquals(3,cache["c"])
        now=0
        assertNull(cache["c"])
    }

    @Test fun neverMixDifferentTermsOrTabs() {
        val cache = PreviewCache<Pair<String,Boolean>,String>(6,90_000)
        cache["book/1" to true]="latest"
        cache["book/1" to false]="hot"
        assertEquals("hot",cache["book/1" to false])
        assertEquals("latest",cache["book/1" to true])
        assertNull(cache["movie/1" to false])
    }

    @Test fun blockedSearchMustStopEvenForNumericFlags() {
        listOf("1","true","\"1\"").forEach {
            val body="""{"banned":$it,"subjects":{"items":[]}}"""
            assertThrows(SiteCheck::class.java) { SubjectSearch.parse(false,body,0) }
            assertThrows(SiteCheck::class.java) { Hints.parse(false,body) }
        }
        for (status in listOf(403,429)) {
            val problem=assertThrows(CatalogHttp::class.java) {
                SubjectSearch.parse(true,"""{"code":$status}""",0)
            }
            assertTrue(problem.accessLimited())
            assertTrue(problem.readMessage().contains(status.toString()))
        }
        assertFalse(CatalogHttp(500).accessLimited())
        assertTrue(SubjectSearch.parse(false,"""{"banned":0,"subjects":{"items":[]}}""",0).rows.isEmpty())
    }

    @Test fun matchFullNamesOnly() {
        val hint=Hint("亚历克斯·Lee","",true,false,"11")
        val html="<h1>亚历克斯 ・ LEE</h1><div id='intro'>测试简介</div>"
        assertEquals("测试简介", People.parse(html,hint).bio)
        assertThrows(IOException::class.java) { People.parse(html,hint.copy(label="亚历克斯·Le")) }
        assertThrows(IOException::class.java) { People.parse(html,hint.copy(label="  ")) }
        val book=Title("1","书",null,"",Section.BOOK,"亚历克斯‧LEE / 出版社")
        assertTrue(Companions.creditMatch(book,listOf(hint.label),"作者"))
        assertFalse(Companions.creditMatch(book,listOf("Lee"),"作者"))
    }

    @Test fun aliasSeparatorsUseTheSameRanking() {
        for (middle in "·•‧・∙⋅") {
            assertEquals(Hints.normalized("李·安"), Hints.normalized("李"+middle+"安"))
        }
    }

    @Test fun preserveYearAfterTransliteration() {
        val typed=SubjectSearch.normalize("三體（2023）")
        val effective=Hints.effective(typed,"三体")
        assertEquals("三体(2023)", effective)
        val newer=Title("2","三体",null,"",Section.TV,year="2023")
        val older=newer.copy(id="1",year="2008")
        assertEquals(newer, Hints.prioritize(listOf(older,newer),effective,emptyList()).first())
        assertEquals("1917",Hints.effective("1917",null))
        assertEquals("误杀 1984",Hints.effective("誤殺 1984","误杀 1984"))
    }
}
