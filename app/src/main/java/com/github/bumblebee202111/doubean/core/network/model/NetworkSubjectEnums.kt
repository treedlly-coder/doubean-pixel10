package com.github.bumblebee202111.doubean.core.network.model

import com.github.bumblebee202111.doubean.model.subject.SubjectInterestStatus
import com.github.bumblebee202111.doubean.model.subject.SubjectType

enum class NetworkSubjectType(val value: String) {
    MOVIE("movie"),
    TV("tv"),
    BOOK("book"),
    MUSIC("music"),
    OTHERS("others"),
    ;

    companion object {
        fun of(value: String?): NetworkSubjectType =
            entries.find { it.value.equals(value, ignoreCase = true) } ?: OTHERS
    }
}

fun NetworkSubjectType.toSubjectType(): SubjectType = when (this) {
    NetworkSubjectType.MOVIE -> SubjectType.MOVIE
    NetworkSubjectType.TV -> SubjectType.TV
    NetworkSubjectType.BOOK -> SubjectType.BOOK
    NetworkSubjectType.MUSIC -> SubjectType.MUSIC
    NetworkSubjectType.OTHERS -> SubjectType.UNSUPPORTED
}

fun SubjectType.toNetworkSubjectType(): NetworkSubjectType = when (this) {
    SubjectType.MOVIE -> NetworkSubjectType.MOVIE
    SubjectType.TV -> NetworkSubjectType.TV
    SubjectType.BOOK -> NetworkSubjectType.BOOK
    SubjectType.MUSIC -> NetworkSubjectType.MUSIC
    SubjectType.UNSUPPORTED -> NetworkSubjectType.OTHERS
}

enum class NetworkSubjectInterestStatus(val value: String) {
    MARK_STATUS_MARK("mark"),
    MARK_STATUS_DOING("doing"),
    MARK_STATUS_DONE("done"),
    MARK_STATUS_UNMARK("unmark"),
    ;

    companion object {
        fun of(value: String?): NetworkSubjectInterestStatus =
            entries.find { it.value.equals(value, ignoreCase = true) } ?: MARK_STATUS_UNMARK
    }
}

fun NetworkSubjectInterestStatus.toSubjectInterestStatus(): SubjectInterestStatus = when (this) {
    NetworkSubjectInterestStatus.MARK_STATUS_MARK -> SubjectInterestStatus.MARK_STATUS_MARK
    NetworkSubjectInterestStatus.MARK_STATUS_DOING -> SubjectInterestStatus.MARK_STATUS_DOING
    NetworkSubjectInterestStatus.MARK_STATUS_DONE -> SubjectInterestStatus.MARK_STATUS_DONE
    NetworkSubjectInterestStatus.MARK_STATUS_UNMARK -> SubjectInterestStatus.MARK_STATUS_UNMARK
}
