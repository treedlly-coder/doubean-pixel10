package com.github.bumblebee202111.doubean.feature.subjects.review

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
import androidx.compose.ui.graphics.Color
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
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.bumblebee202111.doubean.R
import com.github.bumblebee202111.doubean.model.subject.ReviewDetail
import com.github.bumblebee202111.doubean.model.subject.ReviewSubject
import com.github.bumblebee202111.doubean.ui.component.DoubeanHorizontalDivider
import com.github.bumblebee202111.doubean.ui.component.DoubeanRatingBar
import com.github.bumblebee202111.doubean.ui.component.DoubeanRatingBarSize
import com.github.bumblebee202111.doubean.util.DateTimeStyle
import com.github.bumblebee202111.doubean.util.OpenInUtils
import com.github.bumblebee202111.doubean.util.toRelativeString

@Composable
internal fun ReviewNativeContent(
    review: ReviewDetail,
    blocks: List<ParsedReviewBlock>,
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
            key = { block -> "block_${block.id}" },
        ) { block ->
            when (block) {
                is ParsedReviewBlock.Paragraph -> {
                    val annotated = remember(block.id, block.text, block.links, linkColor) {
                        buildLinkedAnnotatedString(block.text, block.links, linkColor, handleLink)
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                is ParsedReviewBlock.Quote -> {
                    val annotated = remember(block.id, block.text, block.links, linkColor) {
                        buildLinkedAnnotatedString(block.text, block.links, linkColor, handleLink)
                    }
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
                            text = annotated,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is ParsedReviewBlock.Image -> {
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

private fun buildLinkedAnnotatedString(
    text: String,
    links: List<ReviewLinkSpan>,
    linkColor: Color,
    onLinkClick: (String) -> Unit,
): AnnotatedString {
    if (links.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        links.forEach { link ->
            val start = link.start.coerceIn(0, text.length)
            val end = link.end.coerceIn(start, text.length)
            if (end > start) {
                addLink(
                    clickable = LinkAnnotation.Clickable(
                        tag = link.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            )
                        ),
                        linkInteractionListener = { onLinkClick(link.url) },
                    ),
                    start = start,
                    end = end,
                )
            }
        }
    }
}

@Composable
private fun ReviewBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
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
