package com.github.bumblebee202111.doubean.navigation

import androidx.navigation3.runtime.entryProvider
import com.github.bumblebee202111.doubean.feature.doulists.createddoulists.navigation.createdDouListsEntry
import com.github.bumblebee202111.doubean.feature.doulists.doulist.navigation.douListEntry
import com.github.bumblebee202111.doubean.feature.doulists.doulist.navigation.navigateToDouList
import com.github.bumblebee202111.doubean.feature.doulists.mydoulists.navigation.myDouListsEntry
import com.github.bumblebee202111.doubean.feature.imageviewer.navigation.imageViewerEntry
import com.github.bumblebee202111.doubean.feature.imageviewer.navigation.navigateToImageViewer
import com.github.bumblebee202111.doubean.feature.login.navigation.LoginNavKey
import com.github.bumblebee202111.doubean.feature.login.navigation.loginEntry
import com.github.bumblebee202111.doubean.feature.login.navigation.navigateToLogin
import com.github.bumblebee202111.doubean.feature.login.navigation.verifyPhoneEntry
import com.github.bumblebee202111.doubean.feature.settings.navigation.navigateToSettings
import com.github.bumblebee202111.doubean.feature.settings.navigation.settingsEntry
import com.github.bumblebee202111.doubean.feature.subjects.detail.navigation.navigateToSubjectDetail
import com.github.bumblebee202111.doubean.feature.subjects.detail.navigation.subjectDetailEntry
import com.github.bumblebee202111.doubean.feature.subjects.elessar.navigation.elessarSubjectEntry
import com.github.bumblebee202111.doubean.feature.subjects.interests.navigation.interestsEntry
import com.github.bumblebee202111.doubean.feature.subjects.interests.navigation.navigateToInterests
import com.github.bumblebee202111.doubean.feature.subjects.navigation.subjectsEntry
import com.github.bumblebee202111.doubean.feature.subjects.ranklist.navigation.navigateToRankList
import com.github.bumblebee202111.doubean.feature.subjects.ranklist.navigation.rankListEntry
import com.github.bumblebee202111.doubean.feature.subjects.review.navigation.navigateToReview
import com.github.bumblebee202111.doubean.feature.subjects.review.navigation.reviewEntry
import com.github.bumblebee202111.doubean.feature.subjects.search.navigation.navigateToSearchSubjects
import com.github.bumblebee202111.doubean.feature.subjects.search.navigation.searchSubjectsEntry
import com.github.bumblebee202111.doubean.feature.userprofile.navigation.navigateToUserProfile
import com.github.bumblebee202111.doubean.feature.userprofile.navigation.userProfileEntry
import com.github.bumblebee202111.doubean.model.subject.SubjectType

fun createDoubeanEntryProvider(
    navigator: Navigator,
    onMenuClick: () -> Unit,
) = entryProvider {

    val navigateToUri = { uriString: String ->
        val key = uriString.toNavKeyOrNull()
        if (key != null) {
            navigator.navigate(key)
            true
        } else {
            false
        }
    }

    val navigateToSubject = { id: String, type: SubjectType ->
        when (type) {
            SubjectType.UNSUPPORTED -> Unit
            else -> navigator.navigateToSubjectDetail(id, type)
        }
    }

    subjectsEntry(
        onMenuClick = onMenuClick,
        onSearchClick = navigator::navigateToSearchSubjects,
        onRankListClick = navigator::navigateToRankList,
        onSubjectClick = navigateToSubject,
        metadata = BottomNavSceneStrategy.topLevelDestination(TopLevelDestination.Subjects),
    )

    userProfileEntry(
        onMenuClick = onMenuClick,
        onBackClick = navigator::goBack,
        onSettingsClick = navigator::navigateToSettings,
        onLoginClick = navigator::navigateToLogin,
        onStatItemUriClick = navigateToUri,
        onSubjectStatusClick = navigator::navigateToInterests,
        metadata = { key ->
            if (key.userId == null) {
                BottomNavSceneStrategy.topLevelDestination(TopLevelDestination.Me)
            } else {
                emptyMap()
            }
        },
    )

    loginEntry(
        onPopBackStack = navigator::goBack,
        onOpenDeepLinkUrl = navigateToUri
    )
    verifyPhoneEntry(
        onBackClick = navigator::goBack,
        onSuccess = { navigator.popUpTo(LoginNavKey::class, true) }
    )
    settingsEntry(
        onBackClick = navigator::goBack,
        onLoginClick = navigator::navigateToLogin
    )
    imageViewerEntry(
        navigateUp = navigator::goBack
    )
    interestsEntry(
        onBackClick = navigator::goBack,
        onSubjectClick = navigateToSubject
    )
    searchSubjectsEntry(
        onBackClick = navigator::goBack,
        onSubjectClick = navigateToSubject
    )
    subjectDetailEntry(
        onBackClick = navigator::goBack,
        onLoginClick = navigator::navigateToLogin,
        onImageClick = navigator::navigateToImageViewer,
        onUserClick = navigator::navigateToUserProfile,
        onSubjectClick = navigateToSubject,
        onCelebrityClick = { navigateToUri(it) },
        onReviewClick = navigator::navigateToReview,
        onOpenDeepLinkUrl = navigateToUri
    )
    elessarSubjectEntry(
        onBackClick = navigator::goBack,
        onImageClick = navigator::navigateToImageViewer,
        onOpenDeepLinkUrl = navigateToUri
    )
    reviewEntry(
        onBackClick = navigator::goBack,
        onImageClick = navigator::navigateToImageViewer,
        onOpenDeepLinkUrl = navigateToUri
    )
    rankListEntry(
        onBackClick = navigator::goBack,
        onSubjectClick = navigateToSubject
    )
    createdDouListsEntry(
        onBackClick = navigator::goBack,
        onDouListClick = navigator::navigateToDouList
    )
    douListEntry(
        onBackClick = navigator::goBack,
        onOpenDeepLinkUrl = { navigateToUri(it) },
        onSubjectClick = navigateToSubject,
        onUserClick = navigator::navigateToUserProfile,
        onImageClick = navigator::navigateToImageViewer
    )
    myDouListsEntry(
        onBackClick = navigator::goBack,
        onOpenDeepLinkUrl = { navigateToUri(it) },
        onSubjectClick = navigateToSubject,
        onUserClick = navigator::navigateToUserProfile,
        onImageClick = navigator::navigateToImageViewer,
        onDouListClick = navigator::navigateToDouList
    )
}