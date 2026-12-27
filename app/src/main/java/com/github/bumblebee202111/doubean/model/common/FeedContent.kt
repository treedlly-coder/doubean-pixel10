package com.github.bumblebee202111.doubean.model.common

import com.github.bumblebee202111.doubean.model.Photo
import com.github.bumblebee202111.doubean.model.subject.Rating
import com.github.bumblebee202111.doubean.model.subject.Subject
import com.github.bumblebee202111.doubean.model.subject.SubjectWithInterest
import com.github.bumblebee202111.doubean.model.user.User

sealed interface FeedContent {
    val type: String
}

data class SubjectFeedContent(
    override val type: String,
    val subject: SubjectWithInterest<*>,
) : FeedContent

data class ReviewFeedContent(
    override val type: String,
    val id: String,
    val uri: String,
    val alt: String,
    val author: User,
    val rating: Rating?,
    val title: String,
    val abstractString: String,
    val photos: List<Photo>,
    val subject: Subject? = null,
) : FeedContent

data class UnknownFeedContent(
    override val type: String,
    val title: String? = null,
    val abstractString: String? = null,
    val photos: List<Photo>? = null,
    val author: User? = null,
) : FeedContent