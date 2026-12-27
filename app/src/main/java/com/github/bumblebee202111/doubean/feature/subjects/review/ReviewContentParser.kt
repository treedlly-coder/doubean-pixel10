package com.github.bumblebee202111.doubean.feature.subjects.review

import com.github.bumblebee202111.doubean.model.SizedPhoto

data class ReviewLinkSpan(
    val url: String,
    val start: Int,
    val end: Int,
)

sealed interface ParsedReviewBlock {
    val id: Int

    data class Paragraph(
        override val id: Int,
        val text: String,
        val links: List<ReviewLinkSpan> = emptyList(),
    ) : ParsedReviewBlock

    data class Quote(
        override val id: Int,
        val text: String,
        val links: List<ReviewLinkSpan> = emptyList(),
    ) : ParsedReviewBlock

    data class Image(
        override val id: Int,
        val url: String,
        val largeUrl: String,
        val aspectRatio: Float,
        val caption: String?,
    ) : ParsedReviewBlock
}

internal object ReviewContentParser {
    private val TOP_BLOCK_REGEX = Regex(
        """(?is)<blockquote[^>]*>([\s\S]*?)</blockquote>|<p[^>]*>([\s\S]*?)</p>"""
    )
    private val IMG_TAG_REGEX = Regex(
        """(?is)<img[^>]*\bsrc\s*=\s*["']([^"']+)["'][^>]*>"""
    )
    private val ANCHOR_TAG_REGEX = Regex(
        """(?is)<a[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)</a>"""
    )
    private val BR_TAG_REGEX = Regex("""(?is)<br\s*/?>""")
    private val HTML_TAG_REGEX = Regex("""(?is)<[^>]+>""")
    private val NUMERIC_ENTITY_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")
    private val DOUBLE_NEWLINE_REGEX = Regex("""\r?\n{2,}""")

    fun parse(rawContent: String, photos: List<SizedPhoto>): List<ParsedReviewBlock> {
        val blocks = mutableListOf<ParsedReviewBlock>()
        var nextId = 0

        val photosByUrl = HashMap<String, SizedPhoto>(photos.size * 2)
        for (photo in photos) {
            if (photo.image.normal.url.isNotBlank()) {
                photosByUrl.putIfAbsent(photo.image.normal.url, photo)
            }
            if (photo.image.large.url.isNotBlank()) {
                photosByUrl.putIfAbsent(photo.image.large.url, photo)
            }
        }
        val usedUrls = HashSet<String>()

        fun emitImage(imgUrl: String) {
            val matchedPhoto = photosByUrl[imgUrl]
            val aspect = matchedPhoto?.image?.normal?.let { img ->
                if (img.height > 0 && img.width > 0) img.width.toFloat() / img.height else DEFAULT_ASPECT_RATIO
            } ?: DEFAULT_ASPECT_RATIO
            val large = matchedPhoto?.image?.large?.url?.ifBlank { imgUrl } ?: imgUrl
            usedUrls.add(imgUrl)
            usedUrls.add(large)
            matchedPhoto?.image?.normal?.url?.takeIf { it.isNotBlank() }?.let { usedUrls.add(it) }
            blocks.add(
                ParsedReviewBlock.Image(
                    id = nextId++,
                    url = imgUrl,
                    largeUrl = large,
                    aspectRatio = aspect,
                    caption = matchedPhoto?.description?.takeIf { it.isNotBlank() },
                )
            )
        }

        fun emitInlineFragment(fragment: String, asQuote: Boolean) {
            val imgMatches = IMG_TAG_REGEX.findAll(fragment).toList()
            if (imgMatches.isEmpty()) {
                val (text, links) = extractTextAndLinks(fragment)
                if (text.isNotEmpty()) {
                    blocks.add(
                        if (asQuote) {
                            ParsedReviewBlock.Quote(id = nextId++, text = text, links = links)
                        } else {
                            ParsedReviewBlock.Paragraph(id = nextId++, text = text, links = links)
                        }
                    )
                }
                return
            }

            var cursor = 0
            for (imgMatch in imgMatches) {
                if (imgMatch.range.first > cursor) {
                    val before = fragment.substring(cursor, imgMatch.range.first)
                    val (text, links) = extractTextAndLinks(before)
                    if (text.isNotEmpty()) {
                        blocks.add(
                            if (asQuote) {
                                ParsedReviewBlock.Quote(id = nextId++, text = text, links = links)
                            } else {
                                ParsedReviewBlock.Paragraph(id = nextId++, text = text, links = links)
                            }
                        )
                    }
                }
                val imgUrl = decodeHtmlEntities(imgMatch.groupValues[1]).trim()
                if (imgUrl.isNotEmpty()) {
                    emitImage(imgUrl)
                }
                cursor = imgMatch.range.last + 1
            }
            if (cursor < fragment.length) {
                val after = fragment.substring(cursor)
                val (text, links) = extractTextAndLinks(after)
                if (text.isNotEmpty()) {
                    blocks.add(
                        if (asQuote) {
                            ParsedReviewBlock.Quote(id = nextId++, text = text, links = links)
                        } else {
                            ParsedReviewBlock.Paragraph(id = nextId++, text = text, links = links)
                        }
                    )
                }
            }
        }

        val topMatches = TOP_BLOCK_REGEX.findAll(rawContent).toList()
        if (topMatches.isEmpty()) {
            rawContent
                .split(DOUBLE_NEWLINE_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { para -> emitInlineFragment(para, asQuote = false) }
        } else {
            var cursor = 0
            for (match in topMatches) {
                if (match.range.first > cursor) {
                    emitInlineFragment(rawContent.substring(cursor, match.range.first), asQuote = false)
                }
                val quoteHtml = match.groupValues[1]
                val paraHtml = match.groupValues[2]
                when {
                    quoteHtml.isNotEmpty() -> emitInlineFragment(quoteHtml, asQuote = true)
                    paraHtml.isNotEmpty() -> emitInlineFragment(paraHtml, asQuote = false)
                }
                cursor = match.range.last + 1
            }
            if (cursor < rawContent.length) {
                emitInlineFragment(rawContent.substring(cursor), asQuote = false)
            }
        }

        for (photo in photos) {
            val normalUrl = photo.image.normal.url
            val largeUrl = photo.image.large.url.ifBlank { normalUrl }
            if (normalUrl.isNotBlank() && normalUrl !in usedUrls && largeUrl !in usedUrls) {
                emitImage(normalUrl)
            }
        }

        return blocks
    }

    private fun extractTextAndLinks(html: String): Pair<String, List<ReviewLinkSpan>> {
        val withLineBreaks = html.replace(BR_TAG_REGEX, "\n")
        val rawBuilder = StringBuilder()
        val rawLinks = mutableListOf<ReviewLinkSpan>()

        var cursor = 0
        for (anchor in ANCHOR_TAG_REGEX.findAll(withLineBreaks)) {
            if (anchor.range.first > cursor) {
                val plainBefore = stripTagsAndDecode(withLineBreaks.substring(cursor, anchor.range.first))
                rawBuilder.append(plainBefore)
            }
            val href = decodeHtmlEntities(anchor.groupValues[1]).trim()
            val label = stripTagsAndDecode(anchor.groupValues[2])
            val start = rawBuilder.length
            rawBuilder.append(label)
            val end = rawBuilder.length
            if (href.isNotEmpty() && end > start) {
                rawLinks.add(ReviewLinkSpan(url = href, start = start, end = end))
            }
            cursor = anchor.range.last + 1
        }
        if (cursor < withLineBreaks.length) {
            rawBuilder.append(stripTagsAndDecode(withLineBreaks.substring(cursor)))
        }

        val untrimmed = rawBuilder.toString()
        val trimmed = untrimmed.trim()
        if (trimmed.isEmpty()) return "" to emptyList()

        val leadingTrim = untrimmed.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val adjustedLinks = rawLinks.mapNotNull { span ->
            val start = (span.start - leadingTrim).coerceIn(0, trimmed.length)
            val end = (span.end - leadingTrim).coerceIn(start, trimmed.length)
            if (end > start) span.copy(start = start, end = end) else null
        }
        return trimmed to adjustedLinks
    }

    private fun stripTagsAndDecode(fragment: String): String =
        decodeHtmlEntities(fragment.replace(HTML_TAG_REGEX, ""))

    private fun decodeHtmlEntities(input: String): String {
        val decodedNamed = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")

        return NUMERIC_ENTITY_REGEX.replace(decodedNamed) { match ->
            val rawCode = match.groupValues[1]
            val codePoint = if (rawCode.startsWith("x", ignoreCase = true)) {
                rawCode.substring(1).toIntOrNull(16)
            } else {
                rawCode.toIntOrNull(10)
            }
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
    }

    private const val DEFAULT_ASPECT_RATIO = 16f / 9f
}
