package com.sonora.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class AppNotice(
    val id: Long,
    val message: String,
    val durationMs: Long,
)

/**
 * Lightweight app-wide notice bus for brief feedback ("Added to Favorites", download notices,
 * connection errors). Rendered in-app above the floating miniplayer and bottom navigation bar
 * instead of using Android system Toasts that overlap bottom chrome on Android 11+.
 */
object AppNoticeBus {
    private const val SHORT_DURATION_MS = 2200L
    private const val LONG_DURATION_MS = 3400L

    private val nextId = AtomicLong(0L)
    private val _current = MutableStateFlow<AppNotice?>(null)
    val current: StateFlow<AppNotice?> = _current.asStateFlow()

    fun show(message: String, long: Boolean = false) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        _current.value = AppNotice(
            id = nextId.incrementAndGet(),
            message = clean,
            durationMs = if (long) LONG_DURATION_MS else SHORT_DURATION_MS,
        )
    }

    fun dismiss(id: Long) {
        if (_current.value?.id == id) {
            _current.value = null
        }
    }

    internal fun clear() {
        _current.value = null
    }
}

/**
 * Computes the bottom clearance (in dp) for the floating notice pill so it always sits cleanly
 * above the miniplayer and floating navigation bar, even at larger font scales.
 */
internal fun computeAppNoticeBottomPaddingDp(
    navBarBottomDp: Float,
    hiddenByOverlay: Boolean,
    hasNowPlaying: Boolean,
    measuredChromeHeightDp: Float,
    imeBottomDp: Float = 0f,
): Float {
    val safeNav = navBarBottomDp.coerceAtLeast(0f)
    val safeIme = imeBottomDp.coerceAtLeast(0f)
    val imeClearance = if (safeIme > 0f) safeIme + 16f else 0f
    if (hiddenByOverlay) return maxOf(safeNav + 24f, imeClearance)
    val fallback = safeNav + if (hasNowPlaying) 174f else 94f
    val chromeClearance = if (measuredChromeHeightDp > 0f) {
        maxOf(measuredChromeHeightDp + 14f, fallback)
    } else {
        fallback
    }
    return maxOf(chromeClearance, imeClearance)
}

@Composable
fun AppNoticeHost(
    hiddenByOverlay: Boolean,
    nowPlayingOpen: Boolean,
    hasNowPlaying: Boolean,
    measuredChromeHeightDp: Float,
    modifier: Modifier = Modifier,
) {
    val activeNotice by AppNoticeBus.current.collectAsStateWithLifecycle()
    var renderedNotice by remember { mutableStateOf<AppNotice?>(null) }
    if (activeNotice != null) {
        renderedNotice = activeNotice
    }

    LaunchedEffect(activeNotice?.id) {
        val current = activeNotice ?: return@LaunchedEffect
        delay(current.durationMs)
        AppNoticeBus.dismiss(current.id)
    }

    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val imeBottomDp = WindowInsets.ime.asPaddingValues().calculateBottomPadding().value
    val targetBottomDp = computeAppNoticeBottomPaddingDp(
        navBarBottomDp = navBarBottomDp,
        hiddenByOverlay = hiddenByOverlay,
        hasNowPlaying = hasNowPlaying,
        measuredChromeHeightDp = measuredChromeHeightDp,
        imeBottomDp = imeBottomDp,
    ).dp
    val animatedBottomDp by animateDpAsState(
        targetValue = targetBottomDp,
        animationSpec = tween(durationMillis = 220),
        label = "appNoticeBottomClearance",
    )

    val containerModifier = if (nowPlayingOpen) {
        modifier
            .statusBarsPadding()
            .padding(top = 68.dp, start = 20.dp, end = 20.dp)
    } else {
        modifier.padding(start = 20.dp, end = 20.dp, bottom = animatedBottomDp)
    }

    Box(modifier = containerModifier) {
        AnimatedVisibility(
            visible = activeNotice != null,
            enter = fadeIn(tween(180)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(180)) +
                slideInVertically(tween(200)) { if (nowPlayingOpen) -it / 3 else it / 3 },
            exit = fadeOut(tween(150)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(150)) +
                slideOutVertically(tween(160)) { if (nowPlayingOpen) -it / 4 else it / 4 },
        ) {
            val notice = renderedNotice ?: return@AnimatedVisibility
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.12f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { AppNoticeBus.dismiss(notice.id) },
            ) {
                Text(
                    text = notice.message,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                )
            }
        }
    }
}
