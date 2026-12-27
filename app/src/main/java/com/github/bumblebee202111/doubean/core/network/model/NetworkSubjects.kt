package com.github.bumblebee202111.doubean.core.network.model

import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkCoverUrl
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkPic
import com.github.bumblebee202111.doubean.core.network.model.subject.NetworkSubjectInterest
import com.github.bumblebee202111.doubean.core.network.model.subject.toSubjectInterest
import com.github.bumblebee202111.doubean.model.subject.Book
import com.github.bumblebee202111.doubean.model.subject.Movie
import com.github.bumblebee202111.doubean.model.subject.Music
import com.github.bumblebee202111.doubean.model.subject.Subject
import com.github.bumblebee202111.doubean.model.subject.SubjectInterest
import com.github.bumblebee202111.doubean.model.subject.SubjectInterestStatus
import com.github.bumblebee202111.doubean.model.subject.SubjectWithInterest
import com.github.bumblebee202111.doubean.model.subject.SubjectWithRank
import com.github.bumblebee202111.doubean.model.subject.SubjectWithRankAndInterest
import com.github.bumblebee202111.doubean.model.subject.Tv
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonClassDiscriminator

private fun resolveImageUrl(
    coverUrl: String,
    pic: NetworkPic?,
    cover: NetworkCoverUrl?,
): String = coverUrl.ifBlank {
    pic?.normal?.ifBlank { pic.large }
        ?: cover?.url
        ?: ""
}

private fun defaultInterest() = SubjectInterest(
    comment = null,
    rating = null,
    status = SubjectInterestStatus.MARK_STATUS_UNMARK,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class NetworkSubject {
    abstract val id: String
    abstract val title: String
    abstract val rating: NetworkRating?
    abstract val nullRatingReason: String
    abstract val cardSubtitle: String
    abstract val uri: String
    abstract val coverUrl: String
    abstract val pic: NetworkPic?
    abstract val cover: NetworkCoverUrl?
    abstract val type: String

    fun resolvedImageUrl(): String = resolveImageUrl(coverUrl, pic, cover)
}

@Serializable
@SerialName("movie")
data class NetworkMovie(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubject() {
    override val type: String get() = "movie"
}

@Serializable
@SerialName("tv")
data class NetworkTv(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubject() {
    override val type: String get() = "tv"
}

@Serializable
@SerialName("book")
data class NetworkBook(
    override val id: String = "",
    override val title: String = "",
    @SerialName("book_subtitle")
    val subtitle: String? = null,
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubject() {
    override val type: String get() = "book"
}

@Serializable
@SerialName("music")
data class NetworkMusic(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    val singer: List<String> = emptyList(),
) : NetworkSubject() {
    override val type: String get() = "music"
}

@Serializable
data class NetworkUnknownSubject(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubject() {
    override val type: String get() = "others"
}

fun NetworkBook.toBook() = Book(
    id = id,
    rating = rating.toRating(nullRatingReason),
    title = title,
    subtitle = subtitle?.takeIf(String::isNotBlank),
    cardSubtitle = cardSubtitle,
    imageUrl = resolvedImageUrl(),
    uri = uri,
)

fun NetworkSubject.toSubject(): Subject = when (this) {
    is NetworkMovie -> Movie(
        id = id,
        rating = rating.toRating(nullRatingReason),
        cardSubtitle = cardSubtitle,
        title = title,
        imageUrl = resolvedImageUrl(),
        uri = uri,
    )

    is NetworkTv -> Tv(
        id = id,
        rating = rating.toRating(nullRatingReason),
        cardSubtitle = cardSubtitle,
        title = title,
        imageUrl = resolvedImageUrl(),
        uri = uri,
    )

    is NetworkBook -> toBook()

    is NetworkMusic -> Music(
        id = id,
        rating = rating.toRating(nullRatingReason),
        cardSubtitle = cardSubtitle,
        title = title,
        imageUrl = resolvedImageUrl(),
        uri = uri,
        singer = singer,
    )

    is NetworkUnknownSubject -> Subject.Unsupported(
        id = id,
        rating = rating.toRating(nullRatingReason),
        title = title,
        cardSubtitle = cardSubtitle,
        imageUrl = resolvedImageUrl(),
        uri = uri,
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class NetworkSubjectWithInterest {
    abstract val id: String
    abstract val title: String
    abstract val rating: NetworkRating?
    abstract val nullRatingReason: String
    abstract val cardSubtitle: String
    abstract val uri: String
    abstract val coverUrl: String
    abstract val pic: NetworkPic?
    abstract val cover: NetworkCoverUrl?
    abstract val interest: NetworkSubjectInterest?

    fun resolvedImageUrl(): String = resolveImageUrl(coverUrl, pic, cover)
}

@Serializable
@SerialName("movie")
data class NetworkMovieWithInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithInterest()

@Serializable
@SerialName("tv")
data class NetworkTvWithInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithInterest()

@Serializable
@SerialName("book")
data class NetworkBookWithInterest(
    override val id: String = "",
    override val title: String = "",
    @SerialName("book_subtitle")
    val subtitle: String? = null,
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithInterest()

@Serializable
@SerialName("music")
data class NetworkMusicWithInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    val singer: List<String> = emptyList(),
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithInterest()

@Serializable
data class NetworkUnknownSubjectWithInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithInterest()

fun NetworkSubjectWithInterest.toSubjectWithInterest(): SubjectWithInterest<Subject> {
    val domainSubject: Subject = when (this) {
        is NetworkMovieWithInterest -> Movie(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkTvWithInterest -> Tv(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkBookWithInterest -> Book(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            subtitle = subtitle?.takeIf(String::isNotBlank),
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkMusicWithInterest -> Music(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
            singer = singer,
        )

        is NetworkUnknownSubjectWithInterest -> Subject.Unsupported(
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
        interest = interest?.toSubjectInterest() ?: defaultInterest(),
    )
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class NetworkSubjectWithRank {
    abstract val id: String
    abstract val title: String
    abstract val rating: NetworkRating?
    abstract val nullRatingReason: String
    abstract val cardSubtitle: String
    abstract val uri: String
    abstract val coverUrl: String
    abstract val pic: NetworkPic?
    abstract val cover: NetworkCoverUrl?

    fun resolvedImageUrl(): String = resolveImageUrl(coverUrl, pic, cover)
}

@Serializable
@SerialName("movie")
data class NetworkMovieWithRank(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubjectWithRank()

@Serializable
@SerialName("tv")
data class NetworkTvWithRank(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubjectWithRank()

@Serializable
@SerialName("book")
data class NetworkBookWithRank(
    override val id: String = "",
    override val title: String = "",
    @SerialName("book_subtitle")
    val subtitle: String? = null,
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubjectWithRank()

@Serializable
@SerialName("music")
data class NetworkMusicWithRank(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    val singer: List<String> = emptyList(),
) : NetworkSubjectWithRank()

@Serializable
data class NetworkUnknownSubjectWithRank(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
) : NetworkSubjectWithRank()

fun NetworkSubjectWithRank.toSubjectWithRank(rankValue: Int): SubjectWithRank<Subject> {
    val domainSubject: Subject = when (this) {
        is NetworkMovieWithRank -> Movie(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkTvWithRank -> Tv(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkBookWithRank -> Book(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            subtitle = subtitle?.takeIf(String::isNotBlank),
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkMusicWithRank -> Music(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
            singer = singer,
        )

        is NetworkUnknownSubjectWithRank -> Subject.Unsupported(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )
    }
    return SubjectWithRank(subject = domainSubject, rankValue = rankValue)
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("type")
sealed class NetworkSubjectWithRankAndInterest {
    abstract val id: String
    abstract val title: String
    abstract val rating: NetworkRating?
    abstract val nullRatingReason: String
    abstract val cardSubtitle: String
    abstract val uri: String
    abstract val coverUrl: String
    abstract val pic: NetworkPic?
    abstract val cover: NetworkCoverUrl?
    abstract val interest: NetworkSubjectInterest?

    fun resolvedImageUrl(): String = resolveImageUrl(coverUrl, pic, cover)
}

@Serializable
@SerialName("movie")
data class NetworkMovieWithRankAndInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithRankAndInterest()

@Serializable
@SerialName("tv")
data class NetworkTvWithRankAndInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithRankAndInterest()

@Serializable
@SerialName("book")
data class NetworkBookWithRankAndInterest(
    override val id: String = "",
    override val title: String = "",
    @SerialName("book_subtitle")
    val subtitle: String? = null,
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithRankAndInterest()

@Serializable
@SerialName("music")
data class NetworkMusicWithRankAndInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    val singer: List<String> = emptyList(),
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithRankAndInterest()

@Serializable
data class NetworkUnknownSubjectWithRankAndInterest(
    override val id: String = "",
    override val title: String = "",
    override val rating: NetworkRating? = null,
    @SerialName("null_rating_reason")
    override val nullRatingReason: String = "",
    @SerialName("card_subtitle")
    override val cardSubtitle: String = "",
    override val uri: String = "",
    @SerialName("cover_url")
    override val coverUrl: String = "",
    override val pic: NetworkPic? = null,
    override val cover: NetworkCoverUrl? = null,
    override val interest: NetworkSubjectInterest? = null,
) : NetworkSubjectWithRankAndInterest()

fun NetworkSubjectWithRankAndInterest.toSubjectWithRankAndInterest(
    rankValue: Int,
): SubjectWithRankAndInterest<Subject> {
    val domainSubject: Subject = when (this) {
        is NetworkMovieWithRankAndInterest -> Movie(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkTvWithRankAndInterest -> Tv(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkBookWithRankAndInterest -> Book(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            subtitle = subtitle?.takeIf(String::isNotBlank),
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )

        is NetworkMusicWithRankAndInterest -> Music(
            id = id,
            rating = rating.toRating(nullRatingReason),
            cardSubtitle = cardSubtitle,
            title = title,
            imageUrl = resolvedImageUrl(),
            uri = uri,
            singer = singer,
        )

        is NetworkUnknownSubjectWithRankAndInterest -> Subject.Unsupported(
            id = id,
            rating = rating.toRating(nullRatingReason),
            title = title,
            cardSubtitle = cardSubtitle,
            imageUrl = resolvedImageUrl(),
            uri = uri,
        )
    }
    return SubjectWithRankAndInterest(
        subject = domainSubject,
        rankValue = rankValue,
        interest = interest?.toSubjectInterest() ?: defaultInterest(),
    )
}
