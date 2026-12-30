package com.sonora.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.sonora.music.core.ChromeBarEffect
import com.sonora.music.core.ChromeBarTintMode
import com.sonora.music.core.DEFAULT_MINI_PLAYER_BUTTONS
import com.sonora.music.core.MiniPlayerButton
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.core.ProgressBarPassedEffect
import com.sonora.music.core.downloadFor
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.core.artworkAt
import com.sonora.music.core.formatDuration
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.artworkIdentity
import com.sonora.music.download.DownloadProgress
import com.sonora.music.download.DownloadStatus
import com.sonora.music.playback.AudioTailKind
import com.sonora.music.playback.NowPlaying
import com.sonora.music.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ChromeSurfaceStyle(
    val tintMode: ChromeBarTintMode = ChromeBarTintMode.DEFAULT,
    val artworkUrl: String? = null,
    val artworkBackground: Boolean = false,
    val artworkIntensityPercent: Int = 75,
    val animateArtworkBackground: Boolean = true,
    val barEffect: ChromeBarEffect = ChromeBarEffect.FLUID,
    val outlineEnabled: Boolean = false,
    val outlineIntensityPercent: Int = 40,
)

val LocalBottomOverlayPadding = compositionLocalOf { 0.dp }
val LocalShowDownloadQuality = compositionLocalOf { true }
val LocalChromeSurfaceStyle = compositionLocalOf { ChromeSurfaceStyle() }

/**
 * Generates stable, duplicate-safe keys for LazyColumn items so sorting, filtering, or pinning
 * keeps each item's identity intact for smooth placement animations without duplicate-key crashes.
 */
internal fun <T> stableOccurrenceKeys(
    items: List<T>,
    baseKey: (T) -> String,
): List<String> {
    val counts = HashMap<String, Int>(items.size)
    return items.map { item ->
        val base = baseKey(item)
        val occurrence = counts[base] ?: 0
        counts[base] = occurrence + 1
        "$base#$occurrence"
    }
}

/** Crisp, quick, non-bouncy item reorder/filter animation for sorted LazyColumn lists. */
internal fun LazyItemScope.sortItemAnimationModifier(): Modifier =
    Modifier.animateItem(
        fadeInSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        placementSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 750f,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        ),
        fadeOutSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
    )

/** Hides the soft keyboard whenever a list inside this container starts scrolling. */
@Composable
fun Modifier.dismissKeyboardOnScroll(): Modifier {
    val focusManager = LocalFocusManager.current
    val connection = remember(focusManager) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput &&
                    (kotlin.math.abs(available.x) > 0.5f || kotlin.math.abs(available.y) > 0.5f)
                ) {
                    focusManager.clearFocus()
                }
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}

/** Clears focus and hides the keyboard when tapping empty space outside child controls. */
@Composable
fun Modifier.dismissKeyboardOnTapOutside(): Modifier {
    val focusManager = LocalFocusManager.current
    return pointerInput(focusManager) {
        detectTapGestures(onTap = { focusManager.clearFocus() })
    }
}

enum class TrackDownloadState {
    NONE, QUEUED, DOWNLOADING, FAILED, OFFLINE_FULL, OFFLINE_PREVIEW, NEEDS_CONNECTION;

    val hasFullDownload: Boolean get() = this == OFFLINE_FULL || this == NEEDS_CONNECTION
    val isSaved: Boolean get() = hasFullDownload || this == OFFLINE_PREVIEW
}

private val OfflineTrack.downloadState: TrackDownloadState
    get() = when {
        kind == OfflineKind.PREVIEW -> TrackDownloadState.OFFLINE_PREVIEW
        requiresOnlineLicense -> TrackDownloadState.NEEDS_CONNECTION
        else -> TrackDownloadState.OFFLINE_FULL
    }

fun computeDownloadState(
    track: Track,
    offline: List<OfflineTrack>,
    active: Map<String, DownloadProgress>,
): TrackDownloadState = downloadState(track, offline.firstOrNull { it.track.matches(track) }, active)

fun computeDownloadState(
    track: Track,
    offlineByKey: Map<String, OfflineTrack>,
    active: Map<String, DownloadProgress>,
): TrackDownloadState = downloadState(track, offlineByKey.downloadFor(track), active)

internal fun Map<String, DownloadProgress>.progressFor(track: Track): DownloadProgress? =
    get(track.stableKey)?.takeIf { it.track.matches(track) } ?: values.firstOrNull { it.track.matches(track) }

private fun downloadState(
    track: Track,
    saved: OfflineTrack?,
    active: Map<String, DownloadProgress>,
): TrackDownloadState {
    if (saved?.kind == OfflineKind.FULL) return saved.downloadState
    return when (active.progressFor(track)?.status) {
        DownloadStatus.QUEUED -> TrackDownloadState.QUEUED
        DownloadStatus.RUNNING -> TrackDownloadState.DOWNLOADING
        DownloadStatus.FAILED -> saved?.downloadState ?: TrackDownloadState.FAILED
        null -> saved?.downloadState ?: TrackDownloadState.NONE
    }
}

internal data class CollectionDownloads(val total: Int, val saved: Int, val full: Int, val inProgress: Int) {
    val allFull get() = total > 0 && full == total
}

internal fun collectionDownloads(
    tracks: List<Track>,
    offline: Map<String, OfflineTrack>,
    active: Map<String, DownloadProgress>,
): CollectionDownloads {
    var downloadableTotal = 0
    var saved = 0
    var full = 0
    var pending = 0
    val activeByLibrary = active.values.associateBy { it.track.libraryId }
    for (track in tracks) {
        val entry = offline.downloadFor(track)
        if (track.regionUnavailable && entry == null) continue
        downloadableTotal++
        if (entry != null) saved++
        if (entry?.kind == OfflineKind.FULL && !entry.requiresOnlineLicense) {
            full++
            continue
        }
        val progress = active[track.stableKey] ?: track.libraryId?.let { activeByLibrary[it] }
        if (progress != null && progress.track.matches(track) && progress.status != DownloadStatus.FAILED) pending++
    }
    return CollectionDownloads(downloadableTotal, saved, full, pending)
}

fun computeDownloadProgress(
    track: Track,
    active: Map<String, DownloadProgress>,
): Float? = active.progressFor(track)
    ?.takeIf { it.status == DownloadStatus.RUNNING }
    ?.progress

fun computeDownloadQualityTag(
    track: Track,
    offline: List<OfflineTrack>,
): String? = formatOfflineQualityTag(offline.firstOrNull { it.track.matches(track) })

fun computeDownloadQualityTag(
    track: Track,
    offlineByKey: Map<String, OfflineTrack>,
): String? = formatOfflineQualityTag(offlineByKey.downloadFor(track))

/** Returns a copy of [track] whose artwork URL points at the cached/custom offline cover when available. */
fun offlineDisplayTrack(track: Track, offlineByKey: Map<String, OfflineTrack>): Track {
    val artwork = offlineByKey.downloadFor(track)?.displayArtworkUrl
    return if (!artwork.isNullOrBlank() && artwork != track.artworkUrl) {
        track.copy(artworkUrl = artwork)
    } else {
        track
    }
}

fun offlineDisplayTrack(track: Track, offline: List<OfflineTrack>): Track {
    val entry = offline.firstOrNull { it.track.matches(track) } ?: return track
    val artwork = entry.displayArtworkUrl
    return if (!artwork.isNullOrBlank() && artwork != track.artworkUrl) {
        track.copy(artworkUrl = artwork)
    } else {
        track
    }
}

private fun formatOfflineQualityTag(entry: OfflineTrack?): String? {
    if (entry == null) return null
    if (entry.kind == OfflineKind.PREVIEW) return "Preview"
    val q = entry.quality ?: return null
    return when {
        q.isLossless && q.bitDepth > 0 && q.sampleRateHz > 0 -> {
            val khz = if (q.sampleRateHz % 1000 == 0) "${q.sampleRateHz / 1000}k"
            else String.format(java.util.Locale.US, "%.1fk", q.sampleRateHz / 1000.0)
            "${q.codec.ifBlank { "ALAC" }} ${q.bitDepth}b/$khz"
        }
        q.codec.isNotBlank() && q.effectiveBitrateKbps > 0 -> "${q.codec} ${q.effectiveBitrateKbps}k"
        q.codec.isNotBlank() -> q.codec
        else -> null
    }
}

/**
 * Consistent subtle-red destructive menu item placed at the bottom of dropdown menus for
 * removing a single track download or all downloads in a collection.
 */
@Composable
fun RemoveDownloadMenuItem(
    text: String,
    onClick: () -> Unit,
    showDividerAbove: Boolean = true,
) {
    val subtleRed = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
    if (showDividerAbove) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
    }
    DropdownMenuItem(
        text = { Text(text, color = subtleRed) },
        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = subtleRed) },
        colors = MenuDefaults.itemColors(
            textColor = subtleRed,
            leadingIconColor = subtleRed,
        ),
        onClick = onClick,
    )
}

internal val FavoriteHeartColor = Color(0xFFFF375F)

/** Consistent Apple Music Favorite / Love menu item used across Now Playing and all song 3-dot menus. */
@Composable
fun FavoriteMenuItem(
    isFavorited: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    DropdownMenuItem(
        text = { Text(if (isFavorited) strings.unfavoriteSong else strings.favoriteSong) },
        leadingIcon = {
            Icon(
                imageVector = if (isFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = if (isFavorited) FavoriteHeartColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        onClick = onClick,
    )
}

/**
 * Shared handler that toggles Apple Music favorite/loved state for any song, prompting sign-in
 * when logged out, giving soft haptic feedback, and displaying localized status feedback.
 */
@Composable
fun rememberFavoriteToggle(
    repo: MusicRepository,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onFeedback: ((String) -> Unit)? = null,
): (Track) -> Unit {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val strings = LocalStrings.current
    val notify: (String) -> Unit = { message ->
        if (onFeedback != null) onFeedback(message)
        else AppNoticeBus.show(message)
    }
    return { track ->
        if (!signedIn) {
            onSignIn()
        } else {
            val targetState = track.stableKey !in repo.favoriteTrackKeys.value
            view.performSoftHaptic()
            scope.launch {
                runUiCatching { repo.setSongFavorite(track, targetState) }
                    .onSuccess { favorited ->
                        notify(
                            if (favorited) strings.favoritedSongNotice(track.title)
                            else strings.unfavoritedSongNotice(track.title),
                        )
                    }
                    .onFailure { err ->
                        notify(friendlyLoadMessage(err, strings.somethingWentWrong, strings))
                    }
            }
        }
    }
}

@Composable
fun Artwork(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    sizePx: Int = 600,
    shape: Shape = RoundedCornerShape(16.dp),
    icon: ImageVector = Icons.Rounded.MusicNote,
    iconSize: Dp = 28.dp,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(iconSize),
        )
        val context = LocalContext.current
        val resolved = artworkAt(url, sizePx)
        val identity = remember(url) { artworkIdentity(url) }
        var useFallback by remember(resolved) { mutableStateOf(false) }
        // Key retainedPainter by stable artwork identity so recycled LazyColumn rows or track
        // skips never show a previous song's cover while the new cover is loading.
        var retainedPainter by remember(identity) { mutableStateOf<Painter?>(null) }
        val isLocalUri = resolved != null &&
            (resolved.startsWith("file:", ignoreCase = true) || resolved.startsWith("content:", ignoreCase = true))
        val isHiRes = sizePx >= 1000
        if (!resolved.isNullOrBlank()) {
            val modelUrl = if (useFallback) artworkFallbackUrl(resolved) else resolved
            val request = remember(context, modelUrl, sizePx, isHiRes) {
                if (isHiRes) {
                    // Always decode full target resolution for fullscreen artwork regardless of
                    // transient layout size during transitions.
                    ImageRequest.Builder(context)
                        .data(modelUrl)
                        .size(sizePx, sizePx)
                        .build()
                } else {
                    modelUrl
                }
            }
            val painter = rememberAsyncImagePainter(
                model = request,
                contentScale = ContentScale.Crop,
                onError = {
                    if (!useFallback) {
                        val fallback = artworkFallbackUrl(resolved)
                        if (fallback != resolved) useFallback = true
                    }
                },
            )
            val imageState by painter.state.collectAsState()
            val isLoaded = imageState is AsyncImagePainter.State.Success
            LaunchedEffect(imageState) {
                val success = imageState as? AsyncImagePainter.State.Success
                if (success != null) retainedPainter = success.painter
            }
            // While a high-res fullscreen cover is downloading, show any already-cached thumbnail
            // instantly (cache-only, zero extra network requests) so there is never a blank flash
            // before the crisp 1200x1200 image swaps in.
            if (!isLoaded) {
                if (retainedPainter != null) {
                    Image(
                        painter = retainedPainter!!,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                } else if (isHiRes && !isLocalUri) {
                    val thumbUrl = remember(url) { artworkAt(url, 200) }
                    if (!thumbUrl.isNullOrBlank() && thumbUrl != modelUrl) {
                        val cachedThumbRequest = remember(context, thumbUrl) {
                            ImageRequest.Builder(context)
                                .data(thumbUrl)
                                .networkCachePolicy(CachePolicy.DISABLED)
                                .build()
                        }
                        val thumbPainter = rememberAsyncImagePainter(
                            model = cachedThumbRequest,
                            contentScale = ContentScale.Crop,
                        )
                        Image(
                            painter = thumbPainter,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
            }
            Image(
                painter = painter,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private fun artworkFallbackUrl(resolved: String): String {
    val withoutLocale = resolved.substringBefore('?')
    if (withoutLocale != resolved) return withoutLocale
    return resolved
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppLoading(modifier: Modifier = Modifier, label: String? = null) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LoadingIndicator(modifier = Modifier.size(48.dp))
        if (label != null) {
            Spacer(Modifier.height(12.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun InlineLoading(modifier: Modifier = Modifier, label: String = "Loading…") {
    Row(
        modifier = modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Error,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(36.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (onRetry != null) {
            FilledTonalButton(onClick = onRetry) { Text(LocalStrings.current.retry) }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (onSeeAll != null) {
            TextButton(onClick = onSeeAll) { Text(LocalStrings.current.seeAll) }
        }
    }
}

@Composable
fun SignInPromptCard(
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    message: String? = null,
) {
    val strings = LocalStrings.current
    val resolvedTitle = title ?: strings.signInCardTitle
    val resolvedMessage = message ?: strings.signInCardMessage
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(resolvedTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(resolvedMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Button(onClick = onSignIn) { Text(strings.signInCardTitle) }
        }
    }
}

@Composable
private fun SavedTrackIcon(state: TrackDownloadState, tint: Color, modifier: Modifier) {
    val strings = LocalStrings.current
    Icon(
        imageVector = if (state == TrackDownloadState.NEEDS_CONNECTION) Icons.Rounded.CloudDone else Icons.Rounded.ArrowCircleDown,
        contentDescription = when (state) {
            TrackDownloadState.NEEDS_CONNECTION -> strings.needsOnlineLicense
            TrackDownloadState.OFFLINE_PREVIEW -> strings.previewClip
            else -> strings.offlineAudio
        },
        tint = if (state == TrackDownloadState.OFFLINE_FULL) tint.copy(alpha = 0.72f)
            else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f),
        modifier = modifier,
    )
}

@Composable
fun TrackDownloadButton(
    state: TrackDownloadState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    showDownloadedIcon: Boolean = true,
    buttonSize: Dp = 36.dp,
) {
    when (state) {
        TrackDownloadState.OFFLINE_FULL, TrackDownloadState.OFFLINE_PREVIEW,
        TrackDownloadState.NEEDS_CONNECTION -> if (showDownloadedIcon) {
            SavedTrackIcon(state, MaterialTheme.colorScheme.onSurfaceVariant, modifier.padding(8.dp).size(18.dp))
        }
        TrackDownloadState.DOWNLOADING -> {
            val clamped = progress?.coerceIn(0f, 1f)
            Box(
                modifier = modifier.size(buttonSize),
                contentAlignment = Alignment.Center,
            ) {
                if (clamped != null && clamped > 0.01f) {
                    val animated by animateFloatAsState(targetValue = clamped, label = "btnDownloadProgress")
                    CircularProgressIndicator(
                        progress = { animated },
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
        }
        TrackDownloadState.QUEUED -> Box(
            modifier = modifier.size(buttonSize),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.HourglassTop,
                contentDescription = "Queued for download",
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
        }
        TrackDownloadState.FAILED -> IconButton(
            onClick = onClick,
            modifier = modifier.size(buttonSize),
        ) {
            Icon(
                Icons.Rounded.Error,
                contentDescription = "Download failed — tap to retry",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
        }
        TrackDownloadState.NONE -> IconButton(
            onClick = onClick,
            modifier = modifier.size(buttonSize),
        ) {
            Icon(
                Icons.Rounded.Download,
                contentDescription = "Download track",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun TrackPlayingIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "trackPlayingIndicator")
        Row(
            modifier = modifier
                .size(20.dp)
                .semantics { contentDescription = "Now playing" },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val durations = intArrayOf(560, 700, 620, 760)
            val offsets = intArrayOf(0, 140, 70, 220)
            for (index in 0 until 4) {
                val fraction by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = durations[index],
                            easing = FastOutSlowInEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                        initialStartOffset = StartOffset(offsets[index]),
                    ),
                    label = "trackPlayingBar$index",
                )
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .fillMaxHeight(fraction)
                        .background(tint, RoundedCornerShape(1.5.dp)),
                )
            }
        }
    } else {
        Icon(
            imageVector = Icons.Rounded.Pause,
            contentDescription = "Paused",
            tint = tint,
            modifier = modifier.size(20.dp),
        )
    }
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    downloadState: TrackDownloadState,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    downloadProgress: Float? = null,
    downloadQualityTag: String? = null,
    onRemoveDownload: (() -> Unit)? = null,
    onArtworkLookup: (() -> Unit)? = null,
    onFixLicense: (() -> Unit)? = null,
    isFavorited: Boolean = false,
    showFavoriteIndicator: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onMenuOpened: (() -> Unit)? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    isRemoving: Boolean = false,
    showArtwork: Boolean = true,
    trailingNumber: Int? = null,
    showDownload: Boolean = true,
    showInlineDownloadButton: Boolean = true,
    statusBadge: String? = null,
    muted: Boolean = false,
    albumLayout: Boolean = false,
    albumArtist: String = "",
    isPopular: Boolean = false,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val showDownloadQuality = LocalShowDownloadQuality.current
    val focusManager = LocalFocusManager.current
    val strings = LocalStrings.current
    val unavailable = track.regionUnavailable
    val regionBlocked = unavailable && !downloadState.isSaved
    val isDownloading = downloadState == TrackDownloadState.DOWNLOADING
    val isQueued = downloadState == TrackDownloadState.QUEUED
    val isOffline = downloadState.isSaved
    val licenseStep = if (downloadState == TrackDownloadState.NEEDS_CONNECTION) {
        LocalLicenseProgress.current?.stepFor(track)
    } else null
    val rawProgress = downloadProgress?.coerceIn(0f, 1f)
    val subtitleText = remember(track.artist, track.album, isRemoving, albumLayout, albumArtist, strings.removingTrack) {
        when {
            isRemoving -> strings.removingTrack
            albumLayout -> {
                val trackArtist = track.artist.trim()
                val mainArtist = albumArtist.trim()
                if (trackArtist.isBlank() || (mainArtist.isNotBlank() && trackArtist.equals(mainArtist, ignoreCase = true))) {
                    ""
                } else {
                    trackArtist
                }
            }
            track.artist.isBlank() -> track.album
            track.album.isBlank() || track.album == track.artist -> track.artist
            else -> "${track.artist} · ${track.album}"
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(when {
                isRemoving -> 0.45f
                muted -> 0.78f
                else -> 1f
            })
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !isRemoving) {
                focusManager.clearFocus()
                if (regionBlocked) {
                    AppNoticeBus.show(strings.notAvailableInRegion)
                } else {
                    onClick()
                }
            },
    ) {
        if (isDownloading) {
            val animatedProgress by animateFloatAsState(
                targetValue = rawProgress ?: 0f,
                label = "trackRowDownloadProgress",
            )
            if (animatedProgress > 0.005f) {
                Box(modifier = Modifier.matchParentSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedProgress)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                    )
                }
            }
            if (rawProgress != null && rawProgress > 0.01f) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.dp),
                    trackColor = Color.Transparent,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.dp),
                    trackColor = Color.Transparent,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (albumLayout) 10.dp else 12.dp,
                    end = if (albumLayout) 4.dp else 12.dp,
                    top = if (albumLayout) 7.dp else 6.dp,
                    bottom = if (albumLayout) 7.dp else 6.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (albumLayout) 8.dp else 10.dp),
        ) {
            if (trailingNumber != null) {
                if (albumLayout) {
                    Box(
                        modifier = Modifier.width(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isCurrent) {
                            TrackPlayingIndicator(isPlaying = isPlaying)
                        } else {
                            Text(
                                text = trailingNumber.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isPopular) FontWeight.Bold else FontWeight.Normal,
                                color = if (isPopular) MaterialTheme.colorScheme.primary else subtitleColor,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Text(
                        text = trailingNumber.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = subtitleColor,
                        modifier = Modifier.width(24.dp),
                    )
                }
            }
            if (showArtwork) {
                val artSize = if (albumLayout) 44.dp else 52.dp
                val artShape = RoundedCornerShape(if (albumLayout) 10.dp else 12.dp)
                Box(
                    modifier = Modifier.size(artSize),
                    contentAlignment = Alignment.Center,
                ) {
                    Artwork(
                        url = track.artworkUrl,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        sizePx = 200,
                        shape = artShape,
                        iconSize = if (albumLayout) 20.dp else 22.dp,
                    )
                    if (albumLayout && trailingNumber == null && isCurrent && !isRemoving) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(artShape)
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            TrackPlayingIndicator(
                                isPlaying = isPlaying,
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = when {
                            isCurrent -> FontWeight.SemiBold
                            albumLayout && isPopular -> FontWeight.Medium
                            else -> FontWeight.Normal
                        },
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else titleColor,
                        maxLines = if (albumLayout) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (track.isExplicit) {
                        Icon(
                            imageVector = Icons.Rounded.Explicit,
                            contentDescription = "Explicit",
                            tint = subtitleColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                val showQualityRow = showDownload && isOffline && showDownloadQuality && !downloadQualityTag.isNullOrBlank()
                if (albumLayout) {
                    val inlineStatus = when {
                        licenseStep != null -> licenseStep.label(strings)
                        isQueued -> strings.queued
                        isDownloading && rawProgress != null && rawProgress > 0.01f -> "${(rawProgress * 100).toInt()}%"
                        track.durationMs > 0 -> formatDuration(track.durationMs)
                        else -> ""
                    }
                    val metaText = listOf(subtitleText, inlineStatus)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                        .ifBlank { track.artist.trim().ifBlank { albumArtist.trim() } }
                    val showPopularPill = isPopular && !isRemoving
                    val showInlineHeart = showFavoriteIndicator && isFavorited && !isRemoving
                    val showInlineSavedIcon = showDownload && isOffline && !showQualityRow
                    if (showInlineHeart || showInlineSavedIcon || metaText.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (showInlineHeart) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = strings.favoriteSong,
                                    tint = FavoriteHeartColor.copy(alpha = 0.85f),
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            if (showInlineSavedIcon) {
                                SavedTrackIcon(downloadState, subtitleColor, Modifier.size(12.dp))
                            }
                            if (metaText.isNotBlank()) {
                                Text(
                                    text = metaText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isQueued || isDownloading) MaterialTheme.colorScheme.primary else subtitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    val hasStatusChip = unavailable || !statusBadge.isNullOrBlank()
                    if (showPopularPill || showQualityRow || hasStatusChip) {
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (showPopularPill) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = strings.popularTrackLabel,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(10.dp),
                                        )
                                        Text(
                                            text = strings.popularTrackLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            if (unavailable) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Error,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(11.dp),
                                        )
                                        Text(
                                            text = strings.notAvailableInRegion,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else if (showQualityRow) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    SavedTrackIcon(downloadState, subtitleColor, Modifier.size(12.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    ) {
                                        Text(
                                            text = downloadQualityTag.orEmpty(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.86f),
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            } else if (!statusBadge.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                                ) {
                                    Text(
                                        text = statusBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (showDownload && isOffline && !showQualityRow) {
                            SavedTrackIcon(downloadState, subtitleColor, Modifier.size(13.dp))
                        }
                        Text(
                            text = licenseStep?.let { "${it.label(LocalStrings.current)} · $subtitleText" } ?: subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (unavailable) {
                        Spacer(Modifier.height(2.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Error,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = strings.notAvailableInRegion,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else if (showQualityRow) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SavedTrackIcon(downloadState, subtitleColor, Modifier.size(12.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            ) {
                                Text(
                                    text = downloadQualityTag.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    } else if (!statusBadge.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                        ) {
                            Text(
                                text = statusBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            if (!albumLayout && showFavoriteIndicator && isFavorited && !isRemoving) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = strings.favoriteSong,
                    tint = FavoriteHeartColor.copy(alpha = 0.82f),
                    modifier = Modifier.size(13.dp),
                )
            }
            if (isRemoving) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else if (licenseStep == com.sonora.music.download.LicenseStep.CHECKING) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else if (!albumLayout) {
                if (isCurrent) {
                    TrackPlayingIndicator(isPlaying = isPlaying)
                } else if (isQueued) {
                    Text(
                        text = LocalStrings.current.queued,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (isDownloading && rawProgress != null && rawProgress > 0.01f) {
                    Text(
                        text = "${(rawProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (track.durationMs > 0) {
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = subtitleColor,
                    )
                }
            }
            if (!isRemoving && showDownload && showInlineDownloadButton && !isOffline) {
                TrackDownloadButton(
                    state = downloadState,
                    onClick = {
                        if (regionBlocked) {
                            AppNoticeBus.show(strings.notAvailableInRegion)
                        } else {
                            onDownload()
                        }
                    },
                    progress = downloadProgress,
                    showDownloadedIcon = false,
                )
            }
            val showOverflow = !isRemoving && (onToggleFavorite != null || (showDownload && isOffline && onRemoveDownload != null))
            if (showOverflow) {
                var overflowOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(
                        onClick = {
                            overflowOpen = true
                            onMenuOpened?.invoke()
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Track options",
                            tint = subtitleColor.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (overflowOpen) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { overflowOpen = false },
                        ) {
                            if (onToggleFavorite != null) {
                                FavoriteMenuItem(
                                    isFavorited = isFavorited,
                                    onClick = {
                                        overflowOpen = false
                                        onToggleFavorite()
                                    },
                                )
                            }
                            val fixLicense = onFixLicense?.takeIf {
                                isOffline && downloadState == TrackDownloadState.NEEDS_CONNECTION
                            }
                            if (fixLicense != null) {
                                FixLicenseMenuItem(
                                    onClick = {
                                        overflowOpen = false
                                        fixLicense()
                                    },
                                )
                            }
                            if (isOffline && onArtworkLookup != null) {
                                ArtworkLookupMenuItem(
                                    onClick = {
                                        overflowOpen = false
                                        onArtworkLookup()
                                    },
                                )
                            }
                            if (isOffline && onRemoveDownload != null) {
                                RemoveDownloadMenuItem(
                                    text = LocalStrings.current.removeDownload,
                                    showDividerAbove = onToggleFavorite != null || fixLicense != null || onArtworkLookup != null,
                                    onClick = {
                                        overflowOpen = false
                                        onRemoveDownload()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 156.dp,
) {
    Column(
        modifier = modifier.width(width).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(4.dp),
    ) {
        Artwork(
            url = playlist.artworkUrl,
            contentDescription = playlist.title,
            modifier = Modifier.fillMaxWidth().height(width),
            shape = RoundedCornerShape(22.dp),
            icon = Icons.Rounded.Album,
            iconSize = 36.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = playlist.curator,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MiniPlayerBar(
    state: PlaybackUiState,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    onPrevious: () -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    buttons: List<MiniPlayerButton> = DEFAULT_MINI_PLAYER_BUTTONS,
    isFavorited: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    tintMode: ChromeBarTintMode = ChromeBarTintMode.DEFAULT,
    artworkBackground: Boolean = tintMode == ChromeBarTintMode.ARTWORK,
    artworkIntensityPercent: Int = 75,
    animateArtworkBackground: Boolean = true,
    barEffect: ChromeBarEffect = ChromeBarEffect.FLUID,
    outlineEnabled: Boolean = false,
    outlineIntensityPercent: Int = 40,
    progressBarPassedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    active: Boolean = true,
    onDismiss: (() -> Unit)? = null,
) {
    val now: NowPlaying = state.nowPlaying ?: return
    val view = LocalView.current
    val strings = LocalStrings.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val baseChromeColors = LocalChromeBarColors.current ?: ChromeBarColors(
        container = scheme.surfaceContainerHigh,
        content = scheme.onSurface,
        secondaryContent = scheme.onSurfaceVariant,
        border = null,
    )
    val useArtworkTint = artworkBackground && artworkIntensityPercent > 0
    val isTranslucent = useArtworkTint && barEffect.isTranslucent
    val palette = if (useArtworkTint) rememberArtworkPalette(now.track.artworkUrl) else ArtworkColorPalette.Default
    val effectiveColors = remember(baseChromeColors, palette, useArtworkTint, artworkIntensityPercent, barEffect) {
        miniPlayerArtworkColors(baseChromeColors, palette, useArtworkTint, artworkIntensityPercent, barEffect)
    }
    val outlineSpec = remember(outlineEnabled, outlineIntensityPercent, tintMode, scheme, palette, useArtworkTint, isTranslucent) {
        miniPlayerOutlineBorder(
            enabled = outlineEnabled,
            intensityPercent = outlineIntensityPercent,
            tintMode = tintMode,
            scheme = scheme,
            palette = palette,
            artworkActive = useArtworkTint,
        ) ?: if (isTranslucent) {
            1.0f to Color.White.copy(alpha = 0.20f)
        } else null
    }
    val contentColor by animateColorAsState(effectiveColors.content, tween(280), label = "miniContentColor")
    val secondaryColor by animateColorAsState(effectiveColors.secondaryContent, tween(280), label = "miniSecondaryColor")
    val progressColor = if (useArtworkTint) contentColor.copy(alpha = 0.88f) else scheme.primary

    var barWidthPx by remember { mutableFloatStateOf(1f) }
    val swipeOffsetX = remember { Animatable(0f) }
    var dismissed by remember { mutableStateOf(false) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val maxRightOvershootPx = with(density) { 22.dp.toPx() }
    val minDismissThresholdPx = with(density) { 96.dp.toPx() }
    val flingDismissVelocityPx = with(density) { 580.dp.toPx() }

    LaunchedEffect(now.track.stableKey, active) {
        if (active) {
            dismissed = false
            if (swipeOffsetX.value != 0f) swipeOffsetX.snapTo(0f)
        }
    }

    val swipeProgress = (-swipeOffsetX.value / barWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val dragState = rememberDraggableState { delta ->
        if (dismissed || currentOnDismiss == null) return@rememberDraggableState
        scope.launch {
            val cur = swipeOffsetX.value
            val next = if (cur + delta <= 0f) {
                (cur + delta).coerceAtLeast(-barWidthPx)
            } else {
                (cur + delta * 0.14f).coerceAtMost(maxRightOvershootPx)
            }
            swipeOffsetX.snapTo(next)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1).toFloat() },
        contentAlignment = Alignment.Center,
    ) {
        if (swipeOffsetX.value < -6f && onDismiss != null) {
            val hintProgress = ((-swipeOffsetX.value) / minDismissThresholdPx).coerceIn(0f, 1f)
            Surface(
                shape = CircleShape,
                color = scheme.errorContainer.copy(alpha = 0.90f * hintProgress),
                contentColor = scheme.onErrorContainer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 26.dp)
                    .size(36.dp)
                    .graphicsLayer {
                        val s = 0.72f + 0.28f * hintProgress
                        scaleX = s
                        scaleY = s
                        alpha = hintProgress
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.close,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .graphicsLayer {
                    translationX = swipeOffsetX.value
                    alpha = (1f - 0.65f * swipeProgress).coerceIn(0f, 1f)
                    val s = 1f - 0.025f * swipeProgress
                    scaleX = s
                    scaleY = s
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    enabled = onDismiss != null && !dismissed,
                    onDragStopped = { velocity ->
                        if (dismissed || currentOnDismiss == null) return@draggable
                        val threshold = minOf(barWidthPx * 0.28f, minDismissThresholdPx)
                        val shouldDismiss = -swipeOffsetX.value >= threshold ||
                            (swipeOffsetX.value < -12f && velocity <= -flingDismissVelocityPx)
                        scope.launch {
                            if (shouldDismiss) {
                                dismissed = true
                                view.performSoftHaptic()
                                swipeOffsetX.animateTo(
                                    targetValue = -barWidthPx,
                                    animationSpec = tween(175, easing = FastOutLinearInEasing),
                                )
                                currentOnDismiss?.invoke()
                            } else {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    },
                )
                .clip(RoundedCornerShape(24.dp))
                .clickable(enabled = !dismissed && kotlin.math.abs(swipeOffsetX.value) < 6f, onClick = onOpen),
            color = if (useArtworkTint) Color.Transparent else effectiveColors.container,
            contentColor = contentColor,
            border = outlineSpec?.let { (widthDp, borderColor) -> BorderStroke(widthDp.dp, borderColor) },
            shape = RoundedCornerShape(24.dp),
            tonalElevation = if (useArtworkTint) 0.dp else 3.dp,
            shadowElevation = if (isTranslucent) 0.dp else 2.dp,
        ) {
        Box {
            if (useArtworkTint) {
                MiniPlayerArtworkBackground(
                    palette = palette,
                    baseContainer = baseChromeColors.container,
                    intensity = artworkIntensityPercent.coerceIn(0, 100) / 100f,
                    animate = animateArtworkBackground,
                    effect = barEffect,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Artwork(
                        url = now.track.artworkUrl,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        iconSize = 20.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = now.track.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val qualityTag = now.quality?.shortTag()?.takeIf { it.isNotBlank() }
                        Text(
                            text = if (state.isLoading) {
                                now.sourceLabel
                            } else if (qualityTag != null) {
                                "${now.track.artist} · $qualityTag"
                            } else {
                                now.track.artist
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val visibleButtons = buttons.ifEmpty { DEFAULT_MINI_PLAYER_BUTTONS }
                    val btnSize = if (visibleButtons.size >= 4) 34.dp else 38.dp
                    val activeAccent = if (useArtworkTint) contentColor else scheme.primary
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        visibleButtons.forEach { button ->
                            when (button) {
                                MiniPlayerButton.PREVIOUS -> IconButton(
                                    onClick = {
                                        view.performSoftHaptic()
                                        onPrevious()
                                    },
                                    enabled = state.hasPrevious,
                                    modifier = Modifier.size(btnSize),
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipPrevious,
                                        contentDescription = strings.previous,
                                        tint = if (state.hasPrevious) contentColor else contentColor.copy(alpha = 0.38f),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                MiniPlayerButton.PLAY_PAUSE -> if (state.isLoading || state.isBuffering) {
                                    Box(
                                        modifier = Modifier.size(btnSize),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(19.dp),
                                            strokeWidth = 2.dp,
                                            color = progressColor,
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            view.performSoftHaptic()
                                            onTogglePlay()
                                        },
                                        modifier = Modifier.size(btnSize),
                                    ) {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (state.isPlaying) strings.pause else strings.play,
                                            tint = contentColor,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                                MiniPlayerButton.NEXT -> IconButton(
                                    onClick = {
                                        view.performSoftHaptic()
                                        onNext()
                                    },
                                    enabled = state.hasNext,
                                    modifier = Modifier.size(btnSize),
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipNext,
                                        contentDescription = strings.next,
                                        tint = if (state.hasNext) contentColor else contentColor.copy(alpha = 0.38f),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                MiniPlayerButton.FAVORITE -> if (onToggleFavorite != null) {
                                    IconButton(
                                        onClick = onToggleFavorite,
                                        modifier = Modifier.size(btnSize),
                                    ) {
                                        Icon(
                                            imageVector = if (isFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (isFavorited) strings.unfavoriteSong else strings.favoriteSong,
                                            tint = if (isFavorited) FavoriteHeartColor else secondaryColor,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                MiniPlayerButton.SHUFFLE -> IconButton(
                                    onClick = onToggleShuffle,
                                    modifier = Modifier.size(btnSize),
                                ) {
                                    Icon(
                                        Icons.Rounded.Shuffle,
                                        contentDescription = strings.shuffle,
                                        tint = if (state.shuffle) activeAccent else secondaryColor.copy(alpha = 0.72f),
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                MiniPlayerButton.REPEAT -> {
                                    val repeatOn = state.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
                                    IconButton(
                                        onClick = onCycleRepeat,
                                        modifier = Modifier.size(btnSize),
                                    ) {
                                        Icon(
                                            imageVector = if (state.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                                                Icons.Rounded.RepeatOne
                                            } else {
                                                Icons.Rounded.Repeat
                                            },
                                            contentDescription = strings.miniPlayerButtonLabel(MiniPlayerButton.REPEAT),
                                            tint = if (repeatOn) activeAccent else secondaryColor.copy(alpha = 0.72f),
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val duration = state.durationMs
                if (state.isLoading) {
                    val loadingProgress = state.loadingProgress?.coerceIn(0f, 1f)
                    if (loadingProgress != null) {
                        LinearProgressIndicator(
                            progress = { loadingProgress },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = progressColor,
                            trackColor = Color.Transparent,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = progressColor,
                            trackColor = Color.Transparent,
                        )
                    }
                } else if (duration > 0) {
                    val smoothMiniFraction = remember(now.track.stableKey) {
                        mutableFloatStateOf((state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f))
                    }
                    LaunchedEffect(
                        now.track.stableKey,
                        state.isPlaying,
                        state.isBuffering,
                        state.isLoading,
                        duration,
                        state.positionMs,
                    ) {
                        val anchorMs = state.positionMs.toDouble().coerceIn(0.0, duration.toDouble())
                        if (!state.isPlaying || state.isBuffering || state.isLoading) {
                            smoothMiniFraction.floatValue = (anchorMs / duration.toDouble()).toFloat().coerceIn(0f, 1f)
                            return@LaunchedEffect
                        }
                        val currentDisplayedMs = smoothMiniFraction.floatValue.toDouble() * duration.toDouble()
                        val drift = anchorMs - currentDisplayedMs
                        val startMs = if (kotlin.math.abs(drift) > 900.0) anchorMs else currentDisplayedMs
                        val initialError = anchorMs - startMs
                        val maxProjectedMs = minOf(duration.toDouble(), anchorMs + 700.0)
                        var startFrameMs = -1L
                        while (true) {
                            withFrameMillis { frameMs ->
                                if (startFrameMs < 0L) startFrameMs = frameMs
                                val elapsedMs = (frameMs - startFrameMs).coerceAtLeast(0L).toDouble()
                                val correction = (elapsedMs / 220.0).coerceIn(0.0, 1.0)
                                val projected = (startMs + initialError * correction + elapsedMs)
                                    .coerceIn(0.0, maxProjectedMs)
                                smoothMiniFraction.floatValue = (projected / duration.toDouble()).toFloat().coerceIn(0f, 1f)
                            }
                        }
                    }
                    val effectiveMiniProgressColor = rememberTransitionAwareActiveColor(
                        baseColor = progressColor,
                        tailNoise = state.tailNoise,
                        crossfade = state.crossfade,
                        onDarkSurface = useArtworkTint,
                    )
                    val transitionBusy = state.crossfade.active ||
                        (state.tailNoise.activeNow && state.tailNoise.kind != AudioTailKind.NONE)
                    val showPassedEffect = progressBarPassedEffect != ProgressBarPassedEffect.NONE && !transitionBusy
                    val miniPassedColors = remember(palette, useArtworkTint, scheme) {
                        resolvePassedEffectColors(
                            palette = if (useArtworkTint) palette else null,
                            onDarkSurface = useArtworkTint,
                            primary = scheme.primary,
                            secondary = scheme.secondary,
                            tertiary = scheme.tertiary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (showPassedEffect) 3.dp else 2.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        LinearProgressIndicator(
                            progress = { smoothMiniFraction.floatValue },
                            modifier = Modifier.fillMaxWidth().height(if (showPassedEffect) 2.5.dp else 2.dp),
                            color = effectiveMiniProgressColor,
                            trackColor = Color.Transparent,
                        )
                        if (showPassedEffect) {
                            PassedProgressEffectOverlay(
                                effect = progressBarPassedEffect,
                                style = PlayerProgressBarStyle.LINEAR,
                                progress = { smoothMiniFraction.floatValue },
                                isPlaying = state.isPlaying && !state.isBuffering && !state.isLoading,
                                baseColor = effectiveMiniProgressColor,
                                passedColors = miniPassedColors,
                                onDarkSurface = useArtworkTint,
                                horizontalInsetOverride = 0.dp,
                                barHeightOverride = 2.5.dp,
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

val STOREFRONTS: List<Pair<String, String>> = listOf(
    "us" to "United States",
    "gb" to "United Kingdom",
    "ca" to "Canada",
    "au" to "Australia",
    "nz" to "New Zealand",
    "ie" to "Ireland",
    "ru" to "Russia",
    "ua" to "Ukraine",
    "kz" to "Kazakhstan",
    "de" to "Germany",
    "fr" to "France",
    "it" to "Italy",
    "es" to "Spain",
    "pt" to "Portugal",
    "nl" to "Netherlands",
    "be" to "Belgium",
    "ch" to "Switzerland",
    "at" to "Austria",
    "pl" to "Poland",
    "se" to "Sweden",
    "no" to "Norway",
    "dk" to "Denmark",
    "fi" to "Finland",
    "tr" to "Turkey",
    "jp" to "Japan",
    "kr" to "South Korea",
    "cn" to "China",
    "hk" to "Hong Kong",
    "tw" to "Taiwan",
    "sg" to "Singapore",
    "in" to "India",
    "br" to "Brazil",
    "mx" to "Mexico",
    "ar" to "Argentina",
    "za" to "South Africa",
    "ae" to "United Arab Emirates",
)

fun storefrontName(code: String): String =
    STOREFRONTS.firstOrNull { it.first.equals(code, ignoreCase = true) }?.second ?: code.uppercase()

/**
 * Top bar sync action button: one tap refreshes immediately, showing a subtle spinner while syncing.
 */
@Composable
fun TopSyncAction(
    syncing: Boolean,
    onSync: () -> Unit,
    contentDescription: String = "Sync now",
) {
    IconButton(onClick = onSync, enabled = !syncing) {
        if (syncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(Icons.Rounded.Refresh, contentDescription = contentDescription)
        }
    }
}

/** Compact error notice placed at the top of a list when a background/manual refresh fails. */
@Composable
fun TopSyncErrorBanner(
    error: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Rounded.Error,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text(LocalStrings.current.retry) }
        }
    }
}

/**
 * Footer placed at the end of cache-backed lists. It doubles as an explicit Sync button
 * and as feedback while a reach-the-bottom or periodic sync is running.
 */
@Composable
fun SyncFooter(
    syncing: Boolean,
    error: String?,
    onSync: () -> Unit,
    modifier: Modifier = Modifier,
    idleHint: String = "Scroll to the end or tap to sync",
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (syncing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = "Syncing…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            TextButton(onClick = onSync) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sync now")
            }
            Text(
                text = error ?: idleHint,
                style = MaterialTheme.typography.labelSmall,
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Invokes [onReachBottom] once when the user scrolls down to the final list item. */
@Composable
fun BottomReachSync(
    listState: LazyListState,
    enabled: Boolean = true,
    onReachBottom: () -> Unit,
) {
    val callback by rememberUpdatedState(onReachBottom)
    var armed by remember(listState) { mutableStateOf(true) }
    val atEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 1
        }
    }
    LaunchedEffect(listState, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            Triple(atEnd, listState.isScrollInProgress, listState.canScrollBackward)
        }.collect { (end, scrolling, scrolledAway) ->
            if (end && !scrolling && scrolledAway && armed) {
                armed = false
                callback()
            } else if (!end) {
                armed = true
            }
        }
    }
}

/** Repeats [onTick] every [intervalMs] while this composable stays active. */
@Composable
fun PeriodicSync(intervalMs: Long, enabled: Boolean = true, onTick: () -> Unit) {
    val callback by rememberUpdatedState(onTick)
    LaunchedEffect(enabled, intervalMs) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            delay(intervalMs)
            callback()
        }
    }
}

/**
 * Pull-to-refresh wrapper that triggers a soft tactile pulse right as the drag crosses the
 * refresh threshold (and on manual refresh release if no drag pulse already fired).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HapticPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val view = LocalView.current
    val state = rememberPullToRefreshState()
    var thresholdPulsed by remember { mutableStateOf(false) }
    LaunchedEffect(state, isRefreshing) {
        snapshotFlow { state.distanceFraction }
            .collect { fraction ->
                if (!isRefreshing && fraction >= 1f && !thresholdPulsed) {
                    thresholdPulsed = true
                    view.performPullRefreshHaptic()
                } else if (fraction < 0.75f) {
                    thresholdPulsed = false
                }
            }
    }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            if (!thresholdPulsed) view.performPullRefreshHaptic()
            thresholdPulsed = false
            onRefresh()
        },
        state = state,
        modifier = modifier,
        content = content,
    )
}

/**
 * Compact inline progress bar shown while a manual library or playlist synchronization is running.
 */
@Composable
fun SyncProgressStrip(
    visible: Boolean,
    label: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val clamped = progress?.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (clamped != null && clamped > 0.01f) {
                Text(
                    text = "${(clamped * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (clamped != null && clamped > 0.01f) {
            val animated by animateFloatAsState(targetValue = clamped, label = "syncStripProgress")
            LinearProgressIndicator(
                progress = { animated },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp)),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp)),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
    }
}

/**
 * Silently verifies cached data against Apple Music when the screen resumes and every [intervalMs]
 * while in the foreground (automatically pausing when the app is backgrounded to save battery).
 */
@Composable
fun BackgroundCacheVerifier(
    intervalMs: Long,
    enabled: Boolean = true,
    onVerify: suspend () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onVerify)
    LaunchedEffect(lifecycleOwner, enabled, intervalMs) {
        if (!enabled) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                runCatching { callback() }
                delay(intervalMs)
            }
        }
    }
}

internal val SoftGlideEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

internal fun softGlideDurationMs(remainingPx: Float, glidePx: Float): Int {
    if (glidePx <= 0f || remainingPx <= 0f) return 130
    return ((remainingPx / glidePx) * 210f).toInt().coerceIn(130, 230)
}

/**
 * Jumps near the top of a [LazyListState] and finishes with a short, smooth decelerating glide
 * so long lists land cleanly at item 0 without height-misestimation stalls or rapid blur scrolling.
 */
internal suspend fun LazyListState.softGlideToTop(density: Density) {
    if (layoutInfo.totalItemsCount == 0 || !canScrollBackward) return
    val glidePx = with(density) { 140.dp.toPx() }
    val item0 = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
    val distanceFromTopPx: Float? = when {
        firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat()
        item0 != null -> (-item0.offset).toFloat().coerceAtLeast(0f)
        else -> null
    }
    val remainingPx = if (distanceFromTopPx != null && distanceFromTopPx <= glidePx) {
        distanceFromTopPx
    } else {
        scrollToItem(0)
        var moved = 0f
        scroll { moved = scrollBy(glidePx) }
        withFrameNanos { }
        moved.coerceAtLeast(0f)
    }
    if (remainingPx > 1f) {
        animateScrollBy(
            value = -remainingPx,
            animationSpec = tween(
                durationMillis = softGlideDurationMs(remainingPx, glidePx),
                easing = SoftGlideEasing,
            ),
        )
    }
    if (firstVisibleItemIndex != 0 || firstVisibleItemScrollOffset != 0) {
        scrollToItem(0)
    }
}

/**
 * Jumps near the bottom of a [LazyListState] and finishes with the same short, smooth
 * decelerating glide used by [softGlideToTop].
 */
internal suspend fun LazyListState.softGlideToBottom(density: Density) {
    val total = layoutInfo.totalItemsCount
    if (total <= 1 || !canScrollForward) return
    val lastIndex = total - 1
    val glidePx = with(density) { 140.dp.toPx() }
    val contentViewportEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull { it.index == lastIndex }
    val distanceFromBottomPx: Float? = lastVisible?.let {
        ((it.offset + it.size) - contentViewportEnd).toFloat().coerceAtLeast(0f)
    }
    val remainingPx = if (distanceFromBottomPx != null && distanceFromBottomPx <= glidePx) {
        distanceFromBottomPx
    } else {
        scrollToItem(lastIndex)
        var guard = 0
        while (canScrollForward && guard < 8) {
            var stepped = 0f
            val stepPx = layoutInfo.viewportSize.height.coerceAtLeast(1000).toFloat()
            scroll { stepped = scrollBy(stepPx) }
            if (stepped <= 0.5f) break
            guard++
        }
        var backed = 0f
        scroll { backed = scrollBy(-glidePx) }
        withFrameNanos { }
        (-backed).coerceAtLeast(0f)
    }
    if (remainingPx > 1f) {
        animateScrollBy(
            value = remainingPx,
            animationSpec = tween(
                durationMillis = softGlideDurationMs(remainingPx, glidePx),
                easing = SoftGlideEasing,
            ),
        )
    }
    var settleGuard = 0
    while (canScrollForward && settleGuard < 4) {
        var stepped = 0f
        val stepPx = layoutInfo.viewportSize.height.coerceAtLeast(1000).toFloat()
        scroll { stepped = scrollBy(stepPx) }
        if (stepped <= 0.5f) break
        settleGuard++
    }
}

internal fun resolveSoftGlideDirectDeltaPx(
    itemOffsetPx: Int,
    scrollOffsetPx: Int,
    distanceFromTopPx: Float?,
    distanceFromBottomPx: Float?,
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
): Float {
    // scrollBy(+d) moves down the list (decreasing item.offset); scrollBy(-d) moves up.
    val rawDelta = (itemOffsetPx + scrollOffsetPx).toFloat()
    return when {
        rawDelta > 0f -> {
            if (!canScrollForward) 0f
            else if (distanceFromBottomPx != null) minOf(rawDelta, distanceFromBottomPx.coerceAtLeast(0f))
            else rawDelta
        }
        rawDelta < 0f -> {
            if (!canScrollBackward) 0f
            else if (distanceFromTopPx != null) -minOf(-rawDelta, distanceFromTopPx.coerceAtLeast(0f))
            else rawDelta
        }
        else -> 0f
    }
}

internal fun resolveSoftGlidePreRollPx(
    scrollingForward: Boolean,
    glidePx: Float,
    startItemOffsetBefore: Int?,
    startItemOffsetAfter: Int?,
): Float {
    if (glidePx <= 0f) return 0f
    if (startItemOffsetBefore == null || startItemOffsetAfter == null) return glidePx
    val movedInDirectionPx = if (scrollingForward) {
        (startItemOffsetBefore - startItemOffsetAfter).toFloat()
    } else {
        (startItemOffsetAfter - startItemOffsetBefore).toFloat()
    }
    return movedInDirectionPx.coerceIn(0f, glidePx)
}

/**
 * Jumps near [index] in a [LazyListState] and finishes with the same short, smooth
 * decelerating glide used by [softGlideToTop] and [softGlideToBottom].
 */
internal suspend fun LazyListState.softGlideToItem(
    index: Int,
    density: Density,
    scrollOffset: Int = 0,
) {
    if (index < 0) return
    var waitFrames = 0
    while (layoutInfo.totalItemsCount <= index && waitFrames < 3) {
        withFrameNanos { }
        waitFrames++
    }
    val total = layoutInfo.totalItemsCount
    if (total == 0) return
    val targetIndex = index.coerceIn(0, total - 1)
    val glidePx = with(density) { 140.dp.toPx() }

    val visibleTarget = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
    val item0 = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
    val distanceFromTopPx: Float? = when {
        firstVisibleItemIndex == 0 -> firstVisibleItemScrollOffset.toFloat()
        item0 != null -> (-item0.offset).toFloat().coerceAtLeast(0f)
        else -> null
    }
    val lastIndex = total - 1
    val contentViewportEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull { it.index == lastIndex }
    val distanceFromBottomPx: Float? = lastVisible?.let {
        ((it.offset + it.size) - contentViewportEnd).toFloat().coerceAtLeast(0f)
    }

    if (visibleTarget != null) {
        val directDelta = resolveSoftGlideDirectDeltaPx(
            itemOffsetPx = visibleTarget.offset,
            scrollOffsetPx = scrollOffset,
            distanceFromTopPx = distanceFromTopPx,
            distanceFromBottomPx = distanceFromBottomPx,
            canScrollBackward = canScrollBackward,
            canScrollForward = canScrollForward,
        )
        if (kotlin.math.abs(directDelta) <= 1f) return
        if (kotlin.math.abs(directDelta) <= glidePx) {
            animateScrollBy(
                value = directDelta,
                animationSpec = tween(
                    durationMillis = softGlideDurationMs(kotlin.math.abs(directDelta), glidePx),
                    easing = SoftGlideEasing,
                ),
            )
            return
        }
    }

    val scrollingForward = when {
        visibleTarget != null -> (visibleTarget.offset + scrollOffset) > 0
        targetIndex != firstVisibleItemIndex -> targetIndex > firstVisibleItemIndex
        else -> firstVisibleItemScrollOffset < scrollOffset
    }
    if (scrollingForward && !canScrollForward) return
    if (!scrollingForward && !canScrollBackward) return

    val anchorItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex }
        ?: layoutInfo.visibleItemsInfo.firstOrNull()
    val anchorIndex = anchorItem?.index
    val anchorOffsetBefore = anchorItem?.offset

    scrollToItem(targetIndex, scrollOffset)
    val landedIndex = firstVisibleItemIndex
    val landedOffset = firstVisibleItemScrollOffset
    val anchorOffsetAfter = anchorIndex?.let { idx ->
        layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.offset
    }
    val preRollPx = resolveSoftGlidePreRollPx(
        scrollingForward = scrollingForward,
        glidePx = glidePx,
        startItemOffsetBefore = anchorOffsetBefore,
        startItemOffsetAfter = anchorOffsetAfter,
    )
    if (preRollPx <= 1f) return

    val preScrollDelta = if (scrollingForward) -preRollPx else preRollPx
    var actualPreScroll = 0f
    scroll { actualPreScroll = scrollBy(preScrollDelta) }
    val glideDelta = -actualPreScroll
    if (kotlin.math.abs(glideDelta) <= 1f) return

    withFrameNanos { }
    animateScrollBy(
        value = glideDelta,
        animationSpec = tween(
            durationMillis = softGlideDurationMs(kotlin.math.abs(glideDelta), glidePx),
            easing = SoftGlideEasing,
        ),
    )
    if (firstVisibleItemIndex != landedIndex || kotlin.math.abs(firstVisibleItemScrollOffset - landedOffset) > 1) {
        scrollToItem(landedIndex, landedOffset)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ListJumpOverlay(
    canScroll: State<Boolean>,
    topBarVisible: State<Boolean>,
    onJumpTop: () -> Unit,
    onJumpBottom: () -> Unit,
    showJumpPlaying: Boolean = true,
    canJumpToPlaying: Boolean = false,
    onJumpPlaying: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val style = LocalChromeSurfaceStyle.current
    val baseChromeColors = LocalChromeBarColors.current ?: ChromeBarColors(
        container = scheme.surfaceContainerHigh,
        content = scheme.onSurface,
        secondaryContent = scheme.onSurfaceVariant,
        border = null,
    )
    val useArtworkTint = style.artworkBackground && !style.artworkUrl.isNullOrBlank() && style.artworkIntensityPercent > 0
    val isTranslucent = useArtworkTint && style.barEffect.isTranslucent
    val palette = if (useArtworkTint) rememberArtworkPalette(style.artworkUrl) else ArtworkColorPalette.Default
    val effectiveColors = remember(baseChromeColors, palette, useArtworkTint, style.artworkIntensityPercent, style.barEffect) {
        miniPlayerArtworkColors(baseChromeColors, palette, useArtworkTint, style.artworkIntensityPercent, style.barEffect)
    }
    val outlineSpec = remember(
        style.outlineEnabled,
        style.outlineIntensityPercent,
        style.tintMode,
        scheme,
        palette,
        useArtworkTint,
        isTranslucent,
    ) {
        miniPlayerOutlineBorder(
            enabled = style.outlineEnabled,
            intensityPercent = style.outlineIntensityPercent,
            tintMode = style.tintMode,
            scheme = scheme,
            palette = palette,
            artworkActive = useArtworkTint,
        ) ?: if (isTranslucent) {
            1.0f to Color.White.copy(alpha = 0.22f)
        } else null
    }
    val buttonContentColor by animateColorAsState(effectiveColors.content, tween(280), label = "jumpBtnContent")
    val buttonBorder = outlineSpec?.let { (widthDp, borderColor) -> BorderStroke(widthDp.dp, borderColor) }

    AnimatedVisibility(
        visible = canScroll.value && topBarVisible.value,
        modifier = modifier,
        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
            scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.85f),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
            scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.85f),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showJumpPlaying) {
                ListJumpButton(
                    icon = Icons.Rounded.GraphicEq,
                    contentDescription = LocalStrings.current.jumpToPlaying,
                    enabled = canJumpToPlaying,
                    onClick = onJumpPlaying,
                    containerColor = if (useArtworkTint) Color.Transparent else effectiveColors.container,
                    contentColor = buttonContentColor,
                    border = buttonBorder,
                    useArtworkTint = useArtworkTint,
                    isTranslucent = isTranslucent,
                    palette = palette,
                    baseContainer = baseChromeColors.container,
                    artworkIntensityPercent = style.artworkIntensityPercent,
                    animateArtworkBackground = style.animateArtworkBackground,
                    barEffect = style.barEffect,
                )
            }
            ListJumpButton(
                icon = Icons.Rounded.KeyboardArrowUp,
                contentDescription = "Jump to top",
                onClick = onJumpTop,
                containerColor = if (useArtworkTint) Color.Transparent else effectiveColors.container,
                contentColor = buttonContentColor,
                border = buttonBorder,
                useArtworkTint = useArtworkTint,
                isTranslucent = isTranslucent,
                palette = palette,
                baseContainer = baseChromeColors.container,
                artworkIntensityPercent = style.artworkIntensityPercent,
                animateArtworkBackground = style.animateArtworkBackground,
                barEffect = style.barEffect,
            )
            ListJumpButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Jump to bottom",
                onClick = onJumpBottom,
                containerColor = if (useArtworkTint) Color.Transparent else effectiveColors.container,
                contentColor = buttonContentColor,
                border = buttonBorder,
                useArtworkTint = useArtworkTint,
                isTranslucent = isTranslucent,
                palette = palette,
                baseContainer = baseChromeColors.container,
                artworkIntensityPercent = style.artworkIntensityPercent,
                animateArtworkBackground = style.animateArtworkBackground,
                barEffect = style.barEffect,
            )
        }
    }
}

@Composable
private fun ListJumpButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke?,
    useArtworkTint: Boolean,
    isTranslucent: Boolean,
    palette: ArtworkColorPalette,
    baseContainer: Color,
    artworkIntensityPercent: Int,
    animateArtworkBackground: Boolean,
    barEffect: ChromeBarEffect,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor.copy(alpha = if (enabled) 1f else 0.38f),
        border = border,
        tonalElevation = if (useArtworkTint) 0.dp else 3.dp,
        shadowElevation = if (isTranslucent) 0.dp else 6.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (useArtworkTint) {
                MiniPlayerArtworkBackground(
                    palette = palette,
                    baseContainer = baseContainer,
                    intensity = artworkIntensityPercent.coerceIn(0, 100) / 100f,
                    animate = animateArtworkBackground,
                    effect = barEffect,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
