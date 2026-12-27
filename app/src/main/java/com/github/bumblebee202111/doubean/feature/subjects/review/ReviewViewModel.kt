package com.github.bumblebee202111.doubean.feature.subjects.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.bumblebee202111.doubean.coroutines.AppDispatchers
import com.github.bumblebee202111.doubean.coroutines.Dispatcher
import com.github.bumblebee202111.doubean.data.subject.SubjectCommonRepository
import com.github.bumblebee202111.doubean.model.AppResult
import com.github.bumblebee202111.doubean.model.subject.ReviewDetail
import com.github.bumblebee202111.doubean.ui.common.SnackbarManager
import com.github.bumblebee202111.doubean.ui.model.UiMessage
import com.github.bumblebee202111.doubean.ui.model.toUiMessage
import com.github.bumblebee202111.doubean.ui.util.asUiMessage
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ReviewUiState {
    data object Loading : ReviewUiState
    data class Success(
        val review: ReviewDetail,
        val blocks: List<ParsedReviewBlock>,
    ) : ReviewUiState

    data class Error(val message: UiMessage) : ReviewUiState
}

@HiltViewModel(assistedFactory = ReviewViewModel.Factory::class)
class ReviewViewModel @AssistedInject constructor(
    private val subjectCommonRepository: SubjectCommonRepository,
    private val snackbarManager: SnackbarManager,
    @Dispatcher(AppDispatchers.Default) private val defaultDispatcher: CoroutineDispatcher,
    @Assisted val reviewId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null

    init {
        fetchReview()
    }

    fun fetchReview() {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _uiState.value = ReviewUiState.Loading
            when (val result = subjectCommonRepository.getReview(reviewId)) {
                is AppResult.Success -> {
                    val review = result.data
                    val blocks = withContext(defaultDispatcher) {
                        ReviewContentParser.parse(
                            rawContent = review.content.ifBlank { review.abstract },
                            photos = review.photos,
                        )
                    }
                    _uiState.value = ReviewUiState.Success(review = review, blocks = blocks)
                }

                is AppResult.Error -> {
                    _uiState.value = ReviewUiState.Error(result.error.asUiMessage())
                }
            }
        }
    }

    fun displayInvalidImageUrl() {
        snackbarManager.showMessage("Invalid image Url".toUiMessage())
    }

    @AssistedFactory
    interface Factory {
        fun create(reviewId: String): ReviewViewModel
    }
}