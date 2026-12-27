package com.github.bumblebee202111.doubean.data.common

import com.github.bumblebee202111.doubean.core.network.model.common.NetworkDouListItem
import com.github.bumblebee202111.doubean.core.network.model.common.NetworkFeedContent
import com.github.bumblebee202111.doubean.core.network.model.fangorns.toPhoto
import com.github.bumblebee202111.doubean.core.network.model.subject.toSubjectInterest
import com.github.bumblebee202111.doubean.core.network.model.toNonNullRating
import com.github.bumblebee202111.doubean.core.network.model.toRating
import com.github.bumblebee202111.doubean.core.network.model.toSubject
import com.github.bumblebee202111.doubean.data.user.toUser
import com.github.bumblebee202111.doubean.model.common.FeedContent
import com.github.bumblebee202111.doubean.model.common.FeedItem
import com.github.bumblebee202111.doubean.model.common.FeedItemLayout
import com.github.bumblebee202111.doubean.model.common.ReviewFeedContent
import com.github.bumblebee202111.doubean.model.common.SubjectFeedContent
import com.github.bumblebee202111.doubean.model.common.UnknownFeedContent
import com.github.bumblebee202111.doubean.model.subject.Book
import com.github.bumblebee202111.doubean.model.subject.Movie
import com.github.bumblebee202111.doubean.model.subject.Music
import com.github.bumblebee202111.doubean.model.subject.Subject
import com.github.bumblebee202111.doubean.model.subject.SubjectInterest
import com.github.bumblebee202111.doubean.model.subject.SubjectInterestStatus
import com.github.bumblebee202111.doubean.model.subject.SubjectWithInterest
import com.github.bumblebee202111.doubean.model.subject.Tv

fun NetworkDouListItem.toFeedItem(): FeedItem<FeedContent> {
    val mappedLayout = parseFeedItemLayout(layout)
    val mappedContent: FeedContent = when (val c = content) {
        is NetworkFeedContent.Subject -> SubjectFeedContent(
            type = type.ifBlank { c.contentType },
            subject = c.subject.toSubjectWithInterest(),
        )

        is NetworkFeedContent.Review -> ReviewFeedContent(
            type = type.ifBlank { c.contentType },
            id = c.id.ifBlank { id },
            uri = c.uri.ifBlank { uri },
            alt = c.alt.ifBlank { alt },
            author = c.author.toUser(),
            rating = c.rating?.toNonNullRating(),
            title = c.title,
            abstractString = c.abstractString,
            photos = c.photos.map { it.toPhoto() },
            subject = c.subject?.toSubject(),
        )

        is NetworkFeedContent.Unknown -> UnknownFeedContent(
            type = type.ifBlank { c.contentType },
            title = c.title,
            abstractString = c.abstractString,
            photos = c.photos?.map { it.toPhoto() },
            author = c.author?.toUser(),
        )

        null -> UnknownFeedContent(type = type.ifBlank { "unknown" })
    }

    return FeedItem(
        id = id,
        uri = uri,
        alt = alt,
        type = type,
        typeCn = typeCn,
        layout = mappedLayout,
        createTime = createTime,
        owner = owner?.toUser(),
        uid = uid,
        actionText = actionText,
        reactionsCount = reactionsCount,
        commentsCount = commentsCount,
        resharesCount = resharesCount,
        resharer = resharer?.toUser(),
        content = mappedContent,
    )
}

private fun NetworkFeedContent.Subject.Subject.toSubjectWithInterest(): SubjectWithInterest<Subject> {
    val domainSubject: Subject = when (this) {
        is NetworkFeedContent.Subject.Movie -> Movie(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkFeedContent.Subject.Tv -> Tv(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkFeedContent.Subject.Book -> Book(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            subtitle = subtitle?.takeIf(String::isNotBlank),
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkFeedContent.Subject.Music -> Music(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
            singer = singer,
        )

        is NetworkFeedContent.Subject.UnknownSubject -> Subject.Unsupported(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )
    }
    return SubjectWithInterest(
        subject = domainSubject,
        interest = interest?.toSubjectInterest() ?: SubjectInterest(
            comment = null,
            rating = null,
            status = SubjectInterestStatus.MARK_STATUS_UNMARK,
        ),
    )
}

private fun parseFeedItemLayout(raw: String): FeedItemLayout {
    if (raw.isBlank()) return FeedItemLayout.UNKNOWN
    val normalized = raw.uppercase()
    FeedItemLayout.entries.find { it.name == normalized || it.name == "LAYOUT_$normalized" }
        ?.let { return it }
    return when (raw.lowercase()) {
        "subject" -> FeedItemLayout.LAYOUT_SUBJECT_LAYOUT
        "default_content_rectangle", "article", "review" -> FeedItemLayout.LAYOUT_DEFAULT_CONTENT_RECTANGLE
        else -> FeedItemLayout.UNKNOWN
    }
}
