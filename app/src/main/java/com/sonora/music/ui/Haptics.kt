package com.sonora.music.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Triggers a crisp, soft haptic tick suited for playback start/stop and light controls.
 */
fun View.performSoftHaptic() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        HapticFeedbackConstants.TEXT_HANDLE_MOVE
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    performHapticFeedback(constant)
}

/**
 * Triggers a subtle threshold haptic when pulling down to refresh a library list or playlist.
 */
fun View.performPullRefreshHaptic() {
    val constant = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            HapticFeedbackConstants.GESTURE_START
        else ->
            HapticFeedbackConstants.CLOCK_TICK
    }
    performHapticFeedback(constant)
}
