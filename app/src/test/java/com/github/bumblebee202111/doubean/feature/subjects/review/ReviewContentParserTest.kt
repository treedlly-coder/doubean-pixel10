package com.github.bumblebee202111.doubean.feature.subjects.review

import com.github.bumblebee202111.doubean.model.ImageItem
import com.github.bumblebee202111.doubean.model.SizedImage
import com.github.bumblebee202111.doubean.model.SizedPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewContentParserTest {

    private fun fakePhoto(url: String, largeUrl: String = url, desc: String = ""): SizedPhoto =
        SizedPhoto(
            id = "p1",
            description = desc,
            image = SizedImage(
                large = ImageItem(height = 800, size = null, url = largeUrl, width = 1200),
                normal = ImageItem(height = 400, size = null, url = url, width = 600),
            ),
            origin = false,
            tag = "",
        )

    @Test
    fun duplicateParagraphsAndQuotesReceiveUniqueBlockIds() {
        val html = """
            <p>重复段落</p>
            <p>重复段落</p>
            <blockquote class="douban-quote">重复引用</blockquote>
            <blockquote>重复引用</blockquote>
        """.trimIndent()

        val blocks = ReviewContentParser.parse(html, emptyList())
        assertEquals(4, blocks.size)
        val ids = blocks.map { it.id }.toSet()
        assertEquals("Every block must have a unique LazyColumn key ID", blocks.size, ids.size)
        assertTrue(blocks[0] is ParsedReviewBlock.Paragraph)
        assertTrue(blocks[1] is ParsedReviewBlock.Paragraph)
        assertTrue(blocks[2] is ParsedReviewBlock.Quote)
        assertTrue(blocks[3] is ParsedReviewBlock.Quote)
    }

    @Test
    fun inlineImageInsideParagraphPreservesOrderWithoutDuplicateTailImage() {
        val normalUrl = "https://img3.doubanio.com/view/photo/m/public/p1.webp"
        val largeUrl = "https://img3.doubanio.com/view/photo/l/public/p1.webp"
        val html = """<p>前文内容<img src="$normalUrl" />后文内容</p>"""

        val blocks = ReviewContentParser.parse(
            rawContent = html,
            photos = listOf(fakePhoto(url = normalUrl, largeUrl = largeUrl, desc = "剧照说明")),
        )

        assertEquals(3, blocks.size)
        assertEquals("前文内容", (blocks[0] as ParsedReviewBlock.Paragraph).text)
        val imageBlock = blocks[1] as ParsedReviewBlock.Image
        assertEquals(normalUrl, imageBlock.url)
        assertEquals(largeUrl, imageBlock.largeUrl)
        assertEquals("剧照说明", imageBlock.caption)
        assertEquals("后文内容", (blocks[2] as ParsedReviewBlock.Paragraph).text)
    }

    @Test
    fun extractsInlineAnchorLinksWithAccurateOffsets() {
        val html = """<p>推荐看看 <a href="https://movie.douban.com/subject/1292052/">肖申克的救赎</a> 这部电影。</p>"""
        val blocks = ReviewContentParser.parse(html, emptyList())

        assertEquals(1, blocks.size)
        val para = blocks.first() as ParsedReviewBlock.Paragraph
        assertEquals("推荐看看 肖申克的救赎 这部电影。", para.text)
        assertEquals(1, para.links.size)
        val link = para.links.first()
        assertEquals("https://movie.douban.com/subject/1292052/", link.url)
        assertEquals("肖申克的救赎", para.text.substring(link.start, link.end))
    }
}
