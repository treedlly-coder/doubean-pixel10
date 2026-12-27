package com.github.bumblebee202111.doubean.feature.subjects.review

import android.text.Spanned
import android.text.style.URLSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.bumblebee202111.doubean.R
import com.github.bumblebee202111.doubean.model.SizedPhoto
import com.github.bumblebee202111.doubean.model.subject.ReviewDetail
import com.github.bumblebee202111.doubean.model.subject.ReviewSubject
import com.github.bumblebee202111.doubean.ui.component.DoubeanHorizontalDivider
import com.github.bumblebee202111.doubean.ui.component.DoubeanRatingBar
import com.github.bumblebee202111.doubean.ui.component.DoubeanRatingBarSize
import com.github.bumblebee202111.doubean.util.DateTimeStyle
import com.github.bumblebee202111.doubean.util.OpenInUtils
import com.github.bumblebee202111.doubean.util.toRelativeString

private sealed interface ReviewBlock {
    data class Paragraph(val text: AnnotatedString) : ReviewBlock
    data class Quote(val text: AnnotatedString) : ReviewBlock
    data class Image(val url: String, val largeUrl: String, val aspectRatio: Float, val caption: String?) : ReviewBlock
}

private val BLOCK_SPLIT_REGEX = Regex(
    """(?is)<img[^>]*src=["']([^"']+)["'][^>]*>|<blockquote>([\s\S]*?)</blockquote>|<p[^>]*>([\s\S]*?)</p>"""
)

@Composable
internal fun ReviewNativeContent(
    review: ReviewDetail,
    innerPadding: PaddingValues,
    displayInvalidImageUrl: () -> Unit,
    onImageClick: (String) -> Unit,
    onOpenDeepLinkUrl: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary

    val handleLink: (String) -> Unit = remember(context, onOpenDeepLinkUrl) {
        { url ->
            if (!onOpenDeepLinkUrl(url)) {
                OpenInUtils.openInBrowser(context, url)
            }
        }
    }

    val blocks = remember(review.id, review.content, review.photos, linkColor) {
        parseReviewBlocks(
            rawContent = review.content.ifBlank { review.abstract },
            photos = review.photos,
            linkColor = linkColor,
            onLinkClick = handleLink,
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (review.title.isNotBlank()) {
            item(key = "title") {
                Text(
                    text = review.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        if (review.spoiler || review.isOriginal) {
            item(key = "badges") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (review.spoiler) {
                        ReviewBadge(
                            text = stringResource(R.string.review_spoiler_badge),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    if (review.isOriginal) {
                        ReviewBadge(
                            text = stringResource(R.string.review_original_badge),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        item(key = "author") {
            ReviewAuthorHeader(
                review = review,
                onUserClick = {
                    val uri = review.user.uri.ifBlank { "douban://douban.com/user/${review.user.id}" }
                    onOpenDeepLinkUrl(uri)
                },
            )
        }

        review.subject?.let { subject ->
            item(key = "subject_card") {
                ReviewSubjectCard(
                    subject = subject,
                    onClick = {
                        val target = subject.uri.ifBlank { subject.url }
                        if (!onOpenDeepLinkUrl(target) && subject.url.isNotBlank()) {
                            OpenInUtils.openInBrowser(context, subject.url)
                        }
                    },
                )
            }
        }

        item(key = "header_divider") {
            DoubeanHorizontalDivider()
        }

        items(
            items = blocks,
            key = { block -> block.hashCode() },
        ) { block ->
            when (block) {
                is ReviewBlock.Paragraph -> {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                is ReviewBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is ReviewBlock.Image -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(block.url)
                                .crossfade(true)
                                .build(),
                            contentDescription = block.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(block.aspectRatio.coerceIn(0.6f, 2.4f))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val target = block.largeUrl.ifBlank { block.url }
                                    if (target.isBlank()) {
                                        displayInvalidImageUrl()
                                    } else {
                                        onImageClick(target)
                                    }
                                },
                        )
                        if (!block.caption.isNullOrBlank()) {
                            Text(
                                text = block.caption,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DoubeanHorizontalDivider()
                val stats = buildList {
                    if (review.usefulCount > 0) {
                        add(stringResource(R.string.review_useful_count, review.usefulCount))
                    }
                    if (review.commentsCount > 0) {
                        add(stringResource(R.string.review_comments_count, review.commentsCount))
                    }
                    if (review.readCount > 0) {
                        add(stringResource(R.string.review_read_count, review.readCount))
                    }
                }
                if (stats.isNotEmpty()) {
                    Text(
                        text = stats.joinToString(" · "),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ReviewAuthorHeader(
    review: ReviewDetail,
    onUserClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(review.user.avatar)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onUserClick),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = review.user.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onUserClick),
                )
                review.rating?.let { rating ->
                    val starRating = if (rating.max > 0) {
                        rating.value * 5f / rating.max
                    } else {
                        rating.value
                    }
                    DoubeanRatingBar(
                        rating = starRating,
                        size = DoubeanRatingBarSize.Small,
                    )
                }
            }
            val meta = buildList {
                add(review.createTime.toRelativeString(DateTimeStyle.INTERMEDIATE))
                review.ipLocation?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReviewSubjectCard(
    subject: ReviewSubject,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (subject.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(subject.coverUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = subject.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 48.dp, height = 68.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = subject.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subject.cardSubtitle.isNotBlank()) {
                    Text(
                        text = subject.cardSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun parseReviewBlocks(
    rawContent: String,
    photos: List<SizedPhoto>,
    linkColor: androidx.compose.ui.graphics.Color,
    onLinkClick: (String) -> Unit,
): List<ReviewBlock> {
    val result = mutableListOf<ReviewBlock>()
    val usedUrls = mutableSetOf<String>()

    val matches = BLOCK_SPLIT_REGEX.findAll(rawContent).toList()
    if (matches.isEmpty()) {
        rawContent
            .split(Regex("""\n{2,}"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { para ->
                val annotated = htmlToAnnotatedString(para, linkColor, onLinkClick)
                if (annotated.text.isNotBlank()) {
                    result.add(ReviewBlock.Paragraph(annotated))
                }
            }
    } else {
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                val between = rawContent.substring(cursor, match.range.first)
                val annotated = htmlToAnnotatedString(between, linkColor, onLinkClick)
                if (annotated.text.isNotBlank()) {
                    result.add(ReviewBlock.Paragraph(annotated))
                }
            }
            val imgUrl = match.groupValues[1]
            val quoteHtml = match.groupValues[2]
            val paraHtml = match.groupValues[3]
            when {
                imgUrl.isNotBlank() -> {
                    val matchedPhoto = photos.firstOrNull {
                        it.image.normal.url == imgUrl || it.image.large.url == imgUrl
                    }
                    val aspect = matchedPhoto?.image?.normal?.let { img ->
                        if (img.height > 0 && img.width > 0) img.width.toFloat() / img.height else 16f / 9f
                    } ?: (16f / 9f)
                    val large = matchedPhoto?.image?.large?.url?.ifBlank { imgUrl } ?: imgUrl
                    usedUrls.add(imgUrl)
                    usedUrls.add(large)
                    result.add(
                        ReviewBlock.Image(
                            url = imgUrl,
                            largeUrl = large,
                            aspectRatio = aspect,
                            caption = matchedPhoto?.description?.takeIf { it.isNotBlank() },
                        )
                    )
                }

                quoteHtml.isNotBlank() -> {
                    val annotated = htmlToAnnotatedString(quoteHtml, linkColor, onLinkClick)
                    if (annotated.text.isNotBlank()) {
                        result.add(ReviewBlock.Quote(annotated))
                    }
                }

                paraHtml.isNotBlank() -> {
                    val annotated = htmlToAnnotatedString(paraHtml, linkColor, onLinkClick)
                    if (annotated.text.isNotBlank()) {
                        result.add(ReviewBlock.Paragraph(annotated))
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < rawContent.length) {
            val tail = rawContent.substring(cursor)
            val annotated = htmlToAnnotatedString(tail, linkColor, onLinkClick)
            if (annotated.text.isNotBlank()) {
                result.add(ReviewBlock.Paragraph(annotated))
            }
        }
    }

    photos.forEach { photo ->
        val normalUrl = photo.image.normal.url
        val largeUrl = photo.image.large.url.ifBlank { normalUrl }
        if (normalUrl.isNotBlank() && normalUrl !in usedUrls && largeUrl !in usedUrls) {
            val aspect = if (photo.image.normal.height > 0 && photo.image.normal.width > 0) {
                photo.image.normal.width.toFloat() / photo.image.normal.height
            } else {
                16f / 9f
            }
            result.add(
                ReviewBlock.Image(
                    url = normalUrl,
                    largeUrl = largeUrl,
                    aspectRatio = aspect,
                    caption = photo.description.takeIf { it.isNotBlank() },
                )
            )
        }
    }

    return result
}

private fun htmlToAnnotatedString(
    html: String,
    linkColor: androidx.compose.ui.graphics.Color,
    onLinkClick: (String) -> Unit,
): AnnotatedString {
    val spanned: Spanned = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
    val plain = spanned.toString().trim()
    if (plain.isEmpty()) return AnnotatedString("")
    val leadingTrim = spanned.toString().indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
    return buildAnnotatedString {
        append(plain)
        spanned.getSpans(0, spanned.length, URLSpan::class.java).forEach { span ->
            val start = (spanned.getSpanStart(span) - leadingTrim).coerceIn(0, plain.length)
            val end = (spanned.getSpanEnd(span) - leadingTrim).coerceIn(start, plain.length)
            if (end > start && !span.url.isNullOrBlank()) {
                addLink(
                    clickable = LinkAnnotation.Clickable(
                        tag = span.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            )
                        ),
                        linkInteractionListener = { onLinkClick(span.url) },
                    ),
                    start = start,
                    end = end,
                )
            }
        }
    }
}
