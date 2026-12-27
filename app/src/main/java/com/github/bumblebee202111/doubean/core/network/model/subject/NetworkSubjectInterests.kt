package com.github.bumblebee202111.doubean.core.network.model.subject

import com.github.bumblebee202111.doubean.core.network.model.NetworkRating
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubject
import com.github.bumblebee202111.doubean.core.network.model.NetworkSubjectInterestStatus
import com.github.bumblebee202111.doubean.core.network.model.fangorns.NetworkUser
import com.github.bumblebee202111.doubean.core.network.model.toNonNullRating
import com.github.bumblebee202111.doubean.core.network.model.toRating
import com.github.bumblebee202111.doubean.core.network.model.toSubject
import com.github.bumblebee202111.doubean.core.network.model.toSubjectInterestStatus
import com.github.bumblebee202111.doubean.core.network.util.DoubanLocalDateTimeSerializer
import com.github.bumblebee202111.doubean.core.network.util.NullableDoubanLocalDateTimeSerializer
import com.github.bumblebee202111.doubean.model.subject.Subject
import com.github.bumblebee202111.doubean.model.subject.SubjectInterest
import com.github.bumblebee202111.doubean.model.subject.SubjectWithInterest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime

@Serializable
data class NetworkSubjectInterest(
    val id: String = "",
    val comment: String? = null,
    val rating: NetworkRating? = null,
    val status: String = "unmark",
    @SerialName("create_time")
    @Serializable(with = NullableDoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime? = null,
)

fun NetworkSubjectInterest.toSubjectInterest() = SubjectInterest(
    comment = comment?.takeIf(String::isNotEmpty),
    rating = rating?.toNonNullRating() ?: rating?.toRating(),
    status = NetworkSubjectInterestStatus.of(status).toSubjectInterestStatus(),
    createTime = createTime,
)

@Serializable
data class NetworkSubjectInterestWithSubject(
    val id: String = "",
    val comment: String? = null,
    val rating: NetworkRating? = null,
    val status: String = "unmark",
    @SerialName("create_time")
    @Serializable(with = NullableDoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime? = null,
    val subject: NetworkSubject,
)

fun NetworkSubjectInterestWithSubject.toSubjectWithInterest(): SubjectWithInterest<Subject> =
    SubjectWithInterest(
        subject = subject.toSubject(),
        interest = SubjectInterest(
            comment = comment?.takeIf(String::isNotEmpty),
            rating = rating?.toNonNullRating(),
            status = NetworkSubjectInterestStatus.of(status).toSubjectInterestStatus(),
            createTime = createTime,
        )
    )

@Serializable
data class NetworkUserSubjectInterestsResponse(
    val count: Int = 0,
    val start: Int = 0,
    val total: Int = 0,
    val interests: List<NetworkSubjectInterestWithSubject> = emptyList(),
)

@Serializable
data class NetworkSubjectInterestWithUser(
    val id: String = "",
    val comment: String = "",
    val rating: NetworkRating? = null,
    val status: String = "done",
    @SerialName("vote_count")
    val voteCount: Int = 0,
    @SerialName("create_time")
    @Serializable(with = DoubanLocalDateTimeSerializer::class)
    val createTime: LocalDateTime = LocalDateTime.now(),
    val user: NetworkUser = NetworkUser(),
)

@Serializable
data class NetworkSubjectInterestWithUserList(
    val count: Int = 0,
    val start: Int = 0,
    val total: Int = 0,
    val interests: List<NetworkSubjectInterestWithUser> = emptyList(),
)
