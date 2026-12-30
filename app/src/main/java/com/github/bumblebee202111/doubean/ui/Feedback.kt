package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.ui.Modifier
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.preferredFrameRate

// Only vote on the moving subtree. A resting reader never pins the display mode.
internal fun Modifier.motionRate(moving: Boolean): Modifier =
    if (moving) preferredFrameRate(FrameRateCategory.High) else this

internal enum class Feedback(val pattern: Int) {
    Light(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK),
    Selection(HapticFeedbackConstants.SEGMENT_TICK),
    Threshold(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE),
    Confirm(HapticFeedbackConstants.CONFIRM)
}

// Only call from explicit user actions or a verified completion. Respect system settings.
internal fun View.feedback(kind: Feedback) {
    if (isHapticFeedbackEnabled && isAttachedToWindow && hasWindowFocus()) {
        performHapticFeedback(kind.pattern)
    }
}
