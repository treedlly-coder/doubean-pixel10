package com.github.bumblebee202111.doubean.ui

import android.view.HapticFeedbackConstants
import android.view.View

internal enum class Feedback(val pattern: Int) {
    Light(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK),
    Selection(HapticFeedbackConstants.SEGMENT_TICK),
    Confirm(HapticFeedbackConstants.CONFIRM)
}

// Only call from explicit user actions or a verified completion. Respect system settings.
internal fun View.feedback(kind: Feedback) {
    if (isAttachedToWindow && hasWindowFocus()) {
        performHapticFeedback(kind.pattern)
    }
}
