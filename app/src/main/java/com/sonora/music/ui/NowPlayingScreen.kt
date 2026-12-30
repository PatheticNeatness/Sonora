package com.sonora.music.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sonora.music.core.downloadIndex
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Artist
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.core.ProgressBarPassedEffect
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.core.formatDuration
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.lyrics.LyricsRepository
import com.sonora.music.lyrics.SongLyrics
import com.sonora.music.playback.AudioTailKind
import com.sonora.music.playback.CrossfadeUiState
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import com.sonora.music.playback.TailNoiseOverlay
import com.sonora.music.playback.detectActiveAudioOutputRoute
import com.sonora.music.playback.formatOutputRouteCapabilities as formatPlaybackRouteCapabilities
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal fun shouldDismissNowPlaying(
    offsetPx: Float,
    velocityY: Float,
    thresholdPx: Float,
    flingVelocityPx: Float,
): Boolean {
    if (velocityY <= -flingVelocityPx) return false
    return offsetPx >= thresholdPx || velocityY >= flingVelocityPx
}

internal fun nextNowPlayingDismissOffset(
    currentOffsetPx: Float,
    deltaY: Float,
    maxOffsetPx: Float,
    isUserInput: Boolean,
): Float {
    if (!isUserInput) return currentOffsetPx
    val safeMax = maxOffsetPx.coerceAtLeast(1f)
    return (currentOffsetPx + deltaY).coerceIn(0f, safeMax)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    playback: PlaybackCoordinator,
    repo: MusicRepository,
    downloads: DownloadRepository,
    lyricsRepo: LyricsRepository,
    signedIn: Boolean,
    artworkBackground: Boolean = true,
    animateBackground: Boolean = true,
    progressBarStyle: PlayerProgressBarStyle = PlayerProgressBarStyle.SLIDER,
    progressBarPassedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    onRequireSignIn: () -> Unit,
    onLocateInOrigin: (PlaybackOrigin, Track) -> Unit,
    onLocateInPlaylist: (Playlist, Track) -> Unit,
    onOpenArtist: (Artist) -> Unit = {},
    onBack: () -> Unit,
) {
    val state by playback.state.collectAsStateWithLifecycle()
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val activeDownloads by downloads.active.collectAsStateWithLifecycle()
    val checkLicenses = rememberLicenseCheck(downloads, signedIn, onRequireSignIn)
    val now = state.nowPlaying
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val dismissFlingVelocityPx = with(density) { 700.dp.toPx() }
    val minimumVisiblePx = with(density) { 96.dp.toPx() }
    var dismissDragOffset by remember { mutableFloatStateOf(0f) }
    var playerHeightPx by remember { mutableFloatStateOf(1f) }
    var isPointerDown by remember { mutableStateOf(false) }
    var isHeaderDragging by remember { mutableStateOf(false) }
    var settleRevision by remember { mutableIntStateOf(0) }
    val dragShape = remember { RoundedCornerShape(28.dp) }
    val currentOnBack by rememberUpdatedState(onBack)
    val dismissState = remember {
        object {
            var settleJob: Job? = null
            var dismissed = false
        }
    }
    fun cancelDismissSettle() {
        dismissState.settleJob?.cancel()
        dismissState.settleJob = null
    }
    fun triggerDismissSettle(velocityY: Float = 0f) {
        if (dismissState.dismissed) return
        cancelDismissSettle()
        if (shouldDismissNowPlaying(dismissDragOffset, velocityY, dismissThresholdPx, dismissFlingVelocityPx)) {
            dismissState.dismissed = true
            currentOnBack()
            return
        }
        if (dismissDragOffset <= 0f) return
        dismissState.settleJob = scope.launch {
            try {
                animate(
                    initialValue = dismissDragOffset,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ) { value, _ ->
                    dismissDragOffset = value
                }
            } finally {
                dismissState.settleJob = null
                settleRevision++
            }
        }
    }
    var showMenu by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showAboutSong by remember { mutableStateOf(false) }
    var artworkLookupTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsData by remember(now?.track?.stableKey) { mutableStateOf<SongLyrics?>(null) }
    var lyricsSearched by remember(now?.track?.stableKey) { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var renderedFeedback by remember { mutableStateOf<String?>(null) }
    if (!actionFeedback.isNullOrBlank()) {
        renderedFeedback = actionFeedback
    }
    var findingInPlaylist by remember { mutableStateOf(false) }
    var resolvingArtist by remember(now?.track?.stableKey) { mutableStateOf(false) }
    var artistChoices by remember(now?.track?.stableKey) { mutableStateOf<List<Artist>>(emptyList()) }
    val playerView = LocalView.current
    val playerStrings = LocalStrings.current
    fun openArtistFor(track: Track) {
        if (resolvingArtist) return
        playerView.performSoftHaptic()
        resolvingArtist = true
        scope.launch {
            try {
                runUiCatching { repo.resolveArtistsForTrack(track) }
                    .onSuccess { artists ->
                        when {
                            artists.isEmpty() -> actionFeedback = playerStrings.artistNotFoundNotice
                            artists.size == 1 -> onOpenArtist(artists.first())
                            else -> artistChoices = artists
                        }
                    }
                    .onFailure { err ->
                        actionFeedback = friendlyLoadMessage(err, playerStrings.artistNotFoundNotice, playerStrings)
                    }
            } finally {
                resolvingArtist = false
            }
        }
    }
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val isCurrentFavorited = now != null && now.track.stableKey in favoriteKeys
    val toggleFavorite = rememberFavoriteToggle(
        repo = repo,
        signedIn = signedIn,
        onSignIn = onRequireSignIn,
        onFeedback = { actionFeedback = it },
    )

    LaunchedEffect(now?.track?.stableKey, signedIn) {
        if (signedIn && now != null) {
            repo.refreshSongFavorites(listOf(now.track))
        }
    }

    val statusLabelAlpha = remember { Animatable(0f) }
    var passiveTailShownKey by remember { mutableStateOf<String?>(null) }
    val activeTransitionStatus = state.crossfade.active ||
        (state.tailNoise.activeNow && state.tailNoise.kind != AudioTailKind.NONE)
    val passiveTailKey = if (state.tailNoise.hasHighlight && !activeTransitionStatus && now != null) {
        "${now.track.stableKey}:${state.tailNoise.kind.name}"
    } else null

    LaunchedEffect(activeTransitionStatus, passiveTailKey) {
        when {
            activeTransitionStatus -> {
                statusLabelAlpha.animateTo(1f, animationSpec = tween(260, easing = FastOutSlowInEasing))
            }
            passiveTailKey != null -> {
                if (passiveTailShownKey == passiveTailKey) {
                    statusLabelAlpha.animateTo(0f, animationSpec = tween(350, easing = FastOutSlowInEasing))
                } else {
                    passiveTailShownKey = passiveTailKey
                    statusLabelAlpha.snapTo(0f)
                    statusLabelAlpha.animateTo(1f, animationSpec = tween(350, easing = FastOutSlowInEasing))
                    delay(7_000L)
                    statusLabelAlpha.animateTo(0f, animationSpec = tween(5_500, easing = FastOutSlowInEasing))
                }
            }
            else -> {
                statusLabelAlpha.animateTo(0f, animationSpec = tween(220, easing = FastOutSlowInEasing))
            }
        }
    }

    BackHandler(enabled = showLyrics) { showLyrics = false }

    // Swipe down at the top of the player to minimize it back into the mini player.
    val dismissNestedScroll = remember(showLyrics) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (showLyrics || dismissState.dismissed || dismissDragOffset <= 0f) return Offset.Zero
                if (source != NestedScrollSource.UserInput) {
                    // Swallow fling/overscroll SideEffect frames while minimizing or settling so
                    // stray decay never drifts the player downward or cancels the settle spring.
                    return Offset(0f, available.y)
                }
                cancelDismissSettle()
                val previous = dismissDragOffset
                val maxOffset = (playerHeightPx - minimumVisiblePx).coerceAtLeast(1f)
                val next = nextNowPlayingDismissOffset(previous, available.y, maxOffset, isUserInput = true)
                dismissDragOffset = next
                // Consume the full downward drag while already minimizing so the inner LazyColumn
                // never accumulates stretch overscroll underneath the sheet.
                val consumedY = if (available.y > 0f) available.y else next - previous
                return Offset(0f, consumedY)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (showLyrics || dismissState.dismissed ||
                    source != NestedScrollSource.UserInput || available.y <= 0f
                ) {
                    return Offset.Zero
                }
                cancelDismissSettle()
                val previous = dismissDragOffset
                val maxOffset = (playerHeightPx - minimumVisiblePx).coerceAtLeast(1f)
                val next = nextNowPlayingDismissOffset(previous, available.y, maxOffset, isUserInput = true)
                dismissDragOffset = next
                return Offset(0f, next - previous)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (showLyrics || dismissState.dismissed || dismissDragOffset <= 0f) return Velocity.Zero
                triggerDismissSettle(available.y)
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!showLyrics && !dismissState.dismissed &&
                    dismissDragOffset > 0f && dismissState.settleJob?.isActive != true
                ) {
                    triggerDismissSettle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(showLyrics) {
        if (showLyrics) {
            cancelDismissSettle()
            dismissDragOffset = 0f
        }
    }

    // Reactive safety net: if no pointer/header drag is active and the player is still partially
    // offset (e.g. canceled touch, multi-touch interruption, or zero-velocity release without fling),
    // always settle it cleanly so it can never float or remain stuck mid-screen.
    LaunchedEffect(isPointerDown, isHeaderDragging, dismissDragOffset > 0f, showLyrics, settleRevision) {
        if (!isPointerDown && !isHeaderDragging && !showLyrics &&
            dismissDragOffset > 0f && !dismissState.dismissed
        ) {
            delay(64L)
            if (!isPointerDown && !isHeaderDragging && !showLyrics &&
                dismissDragOffset > 0f && !dismissState.dismissed &&
                dismissState.settleJob?.isActive != true
            ) {
                triggerDismissSettle(0f)
            }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val displayTrack = remember(now?.track, offlineByKey) {
        now?.track?.let { offlineDisplayTrack(it, offlineByKey) }
    }
    val useArtworkBg = artworkBackground && displayTrack != null
    val palette = if (useArtworkBg) rememberArtworkPalette(displayTrack.artworkUrl) else ArtworkColorPalette.Default
    val colorScheme = MaterialTheme.colorScheme
    val passedEffectColors = remember(palette, useArtworkBg, colorScheme) {
        resolvePassedEffectColors(
            palette = if (useArtworkBg) palette else null,
            onDarkSurface = useArtworkBg,
            primary = colorScheme.primary,
            secondary = colorScheme.secondary,
            tertiary = colorScheme.tertiary,
        )
    }

    // Auto-clear transient action feedback banner.
    LaunchedEffect(actionFeedback) {
        if (actionFeedback != null) {
            delay(3200)
            actionFeedback = null
        }
    }

    // Load lyrics whenever lyrics view is open or track changes while lyrics view is open.
    LaunchedEffect(showLyrics, now?.track?.stableKey) {
        if (!showLyrics || now == null) return@LaunchedEffect
        if (lyricsSearched && lyricsData?.trackKey == now.track.stableKey) return@LaunchedEffect
        lyricsLoading = true
        val offlineDir = downloads.offlineDirFor(now.track)
        lyricsData = runUiCatching { lyricsRepo.loadLyrics(now.track, offlineDir) }.getOrNull()
        lyricsSearched = true
        lyricsLoading = false
    }

    // Keep system bar icons light while the rich dark artwork backdrop is displayed.
    val view = LocalView.current
    DisposableEffect(useArtworkBg, view) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        if (useArtworkBg && controller != null) {
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (useArtworkBg && controller != null) {
                prevLightStatus?.let { controller.isAppearanceLightStatusBars = it }
                prevLightNav?.let { controller.isAppearanceLightNavigationBars = it }
            }
        }
    }

    val fgPrimary = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onSurface
    val fgSecondary = if (useArtworkBg) Color.White.copy(alpha = 0.74f) else MaterialTheme.colorScheme.onSurfaceVariant
    val fgSubtle = if (useArtworkBg) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    val strings = LocalStrings.current

    if (showAboutSong && now != null) {
        AboutSongSheet(
            track = now.track,
            repo = repo,
            downloads = downloads,
            activePlaybackQuality = now.quality,
            onOpenArtist = onOpenArtist,
            onDismiss = { showAboutSong = false },
        )
    }

    artworkLookupTrack?.let { lookupTrack ->
        OfflineArtworkLookupDialog(
            track = lookupTrack,
            downloads = downloads,
            playback = playback,
            onDismiss = { artworkLookupTrack = null },
            onApplied = { actionFeedback = strings.artworkUpdated },
        )
    }

    if (showAddToPlaylist && now != null) {
        AddToPlaylistDialog(
            track = now.track,
            repo = repo,
            onDismiss = { showAddToPlaylist = false },
            onFeedback = { actionFeedback = it },
        )
    }

    if (artistChoices.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { artistChoices = emptyList() },
            title = { Text(strings.chooseArtistTitle, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    artistChoices.forEach { artist ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    artistChoices = emptyList()
                                    onOpenArtist(artist)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Artwork(
                                    url = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(40.dp),
                                    shape = CircleShape,
                                    sizePx = 200,
                                    icon = Icons.Rounded.Person,
                                    iconSize = 20.dp,
                                )
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { artistChoices = emptyList() }) { Text(strings.close) }
            },
        )
    }

    if (showQualityDialog && now != null) {
        val q = now.quality
        val output by playback.audioOutput.collectAsStateWithLifecycle()
        val supportsEffects by playback.supportsEffects.collectAsStateWithLifecycle()
        val preferences by playback.audioSettings.collectAsStateWithLifecycle()
        val effects = preferences.soundEnhancement
        val context = LocalContext.current
        val routeInfo = remember(showQualityDialog, output, effects.hasActiveProcessing, strings.languageCode) {
            detectActiveAudioOutputRoute(context, strings)
        }
        Dialog(
            onDismissRequest = { showQualityDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 460.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = strings.audioQualityTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // 1) Top section: Transcoded / active playback stream details
                        QualitySectionCard(
                            title = if (q?.transcoded == true) {
                                strings.qualitySectionTranscoded
                            } else {
                                strings.qualitySectionPlayback
                            },
                        ) {
                            if (q != null && q.hasAnyInfo) {
                                if (q.transcoded) {
                                    QualityDetailRow(strings.qualityProcessing, strings.qualityTranscodedOnDevice)
                                }
                                if (q.codec.isNotBlank()) {
                                    val tier = when {
                                        q.isHiRes -> "${q.codec} (${strings.qualityHiResLabel})"
                                        q.isLossless -> "${q.codec} (${strings.qualityLosslessLabel})"
                                        else -> q.codec
                                    }
                                    QualityDetailRow(strings.qualityCodec, tier)
                                }
                                if (q.sampleRateHz > 0) {
                                    QualityDetailRow(strings.qualitySampleRate, AudioQualityInfo.formatSampleRate(q.sampleRateHz))
                                }
                                if (q.bitDepth > 0) {
                                    QualityDetailRow(strings.qualityBitDepth, "${q.bitDepth}-bit")
                                }
                                if (q.effectiveBitrateKbps > 0) {
                                    QualityDetailRow(strings.qualityBitrate, "${q.effectiveBitrateKbps} kbps")
                                }
                                if (q.channels > 0) {
                                    QualityDetailRow(strings.qualityChannels, strings.channelsText(q.channels))
                                }
                            } else {
                                Text(
                                    strings.audioQualityPending,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // 2) Middle section: Original stream / file (input)
                        QualitySectionCard(title = strings.qualitySectionOriginal) {
                            QualityDetailRow(strings.qualitySource, now.sourceLabel)
                            val originalFormat = when {
                                q != null && q.transcoded && q.sourceSummary.isNotBlank() -> q.sourceSummary
                                q != null && !q.transcoded && q.hasAnyInfo -> q.badgeLabel(includeTranscode = false)
                                else -> null
                            }
                            if (!originalFormat.isNullOrBlank()) {
                                QualityDetailRow(strings.qualityOriginalFormatLabel, originalFormat)
                            }
                        }

                        // 3) Lower section: Device audio output & processing
                        QualitySectionCard(title = strings.qualitySectionOutput) {
                            routeInfo?.let { route ->
                                QualityDetailRow(strings.qualityOutputDeviceLabel, route.deviceLabel)
                                if (!route.routeFormatSummary.isNullOrBlank()) {
                                    QualityDetailRow(strings.qualityDeviceCapsLabel, route.routeFormatSummary)
                                }
                                if (!route.supportedCodecsSummary.isNullOrBlank()) {
                                    QualityDetailRow(strings.qualitySupportedCodecsLabel, route.supportedCodecsSummary)
                                }
                                if (!route.hardwareCapabilitiesSummary.isNullOrBlank()) {
                                    QualityDetailRow(strings.qualityHardwareCapsLabel, route.hardwareCapabilitiesSummary)
                                }
                            }
                            output?.let { sink ->
                                val format = formatAudioTrackEncoding(sink.encoding, strings.unknownOutput)
                                QualityDetailRow("AudioTrack", "$format · ${AudioQualityInfo.formatSampleRate(sink.rate)}")
                                val active = !sink.offload && supportsEffects && effects.hasActiveProcessing
                                val mode = strings.modeLabel(effects.adaptive.mode)
                                QualityDetailRow(
                                    strings.soundEnhancementTitle,
                                    when {
                                        !active -> strings.effectBypass
                                        effects.compareDry -> strings.compareDry
                                        effects.aurora.enabled -> auroraActiveSummary(effects.aurora.tuning, strings)
                                        effects.adaptive.active && effects.eqActive ->
                                            "$mode + ${strings.soundPresetLabel(effects.preset)} · ${effects.strengthPercent}%"
                                        effects.adaptive.active -> "$mode · ${effects.adaptive.intensity}%"
                                        else -> "${strings.soundPresetLabel(effects.preset)} · ${effects.strengthPercent}%"
                                    },
                                )
                                if (supportsEffects && !sink.offload) {
                                    CompactSoundMethodSelector(
                                        settings = effects,
                                        select = playback::selectAurora,
                                        selectAuroraVersion = playback::selectAuroraVersion,
                                    )
                                }
                            } ?: QualityDetailRow("AudioTrack", strings.unknownOutput)
                        }

                        // 4) Bottom framed note
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp).padding(top = 1.dp),
                                )
                                Text(
                                    text = if (routeInfo?.isBluetoothA2dp == true) {
                                        strings.outputBluetoothDisclaimer
                                    } else {
                                        strings.outputDisclaimer
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (routeInfo?.isBluetoothA2dp == true) {
                            TextButton(
                                onClick = {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                                    } catch (_: Throwable) {
                                    }
                                },
                            ) {
                                Text(strings.openBluetoothSettings)
                            }
                        }
                        TextButton(onClick = { showQualityDialog = false }) { Text(strings.close) }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { playerHeightPx = it.height.coerceAtLeast(1).toFloat() }
            .nestedScroll(dismissNestedScroll)
            .pointerInput(Unit) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            isPointerDown = event.changes.any { it.pressed }
                        }
                    }
                } finally {
                    isPointerDown = false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragProgress = (dismissDragOffset / playerHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    translationY = dismissDragOffset
                    val scale = 1f - 0.04f * dragProgress
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - 0.12f * dragProgress
                    clip = dismissDragOffset > 0f
                    shape = dragShape
                },
        ) {
        if (useArtworkBg) {
            ArtworkMeshBackground(
                palette = palette,
                animate = animateBackground,
                modifier = Modifier.matchParentSize(),
            )
        }
        CompositionLocalProvider(LocalContentColor provides fgPrimary) {
            Scaffold(
                containerColor = if (useArtworkBg) Color.Transparent else MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    val headerDragState = rememberDraggableState { delta ->
                        if (showLyrics || dismissState.dismissed) return@rememberDraggableState
                        cancelDismissSettle()
                        val maxOffset = (playerHeightPx - minimumVisiblePx).coerceAtLeast(1f)
                        dismissDragOffset = nextNowPlayingDismissOffset(dismissDragOffset, delta, maxOffset, isUserInput = true)
                    }
                    TopAppBar(
                        modifier = Modifier.draggable(
                            state = headerDragState,
                            orientation = Orientation.Vertical,
                            enabled = !showLyrics && !dismissState.dismissed,
                            onDragStarted = { isHeaderDragging = true },
                            onDragStopped = { velocity ->
                                isHeaderDragging = false
                                if (dismissDragOffset > 0f || velocity >= dismissFlingVelocityPx) {
                                    triggerDismissSettle(velocity)
                                }
                            },
                        ),
                        colors = if (useArtworkBg) {
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                scrolledContainerColor = Color.Black.copy(alpha = 0.25f),
                                titleContentColor = fgPrimary,
                                navigationIconContentColor = fgPrimary,
                                actionIconContentColor = fgPrimary,
                            )
                        } else {
                            TopAppBarDefaults.topAppBarColors()
                        },
                        title = {
                            Column {
                                AnimatedContent(
                                    targetState = showLyrics,
                                    transitionSpec = {
                                        val dir = if (targetState) 1 else -1
                                        (slideInVertically(tween(240, easing = FastOutSlowInEasing)) { dir * it / 2 } + fadeIn(tween(200)))
                                            .togetherWith(
                                                slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { -dir * it / 2 } + fadeOut(tween(150)),
                                            )
                                    },
                                    label = "nowPlayingHeaderTitle",
                                ) { lyricsOpen ->
                                    Text(
                                        if (lyricsOpen) strings.lyricsLabel else strings.nowPlaying,
                                        fontWeight = FontWeight.SemiBold,
                                        color = fgPrimary,
                                    )
                                }
                                if (now != null) {
                                    Text(
                                        now.sourceLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fgSecondary,
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = {
                                if (showLyrics) showLyrics = false else onBack()
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = fgPrimary)
                            }
                        },
                        actions = {
                            if (now != null) {
                                IconButton(onClick = { showLyrics = !showLyrics }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lyrics,
                                        contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                                        tint = when {
                                            showLyrics && useArtworkBg -> Color.White
                                            showLyrics -> MaterialTheme.colorScheme.primary
                                            else -> fgSecondary
                                        },
                                    )
                                }
                                Box {
                                    IconButton(onClick = { showMenu = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = fgPrimary)
                                    }
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                    ) {
                                        val findLabel = when (val origin = state.origin) {
                                            is PlaybackOrigin.PlaylistOrigin -> strings.findInNamedPlaylist(origin.playlist.title)
                                            is PlaybackOrigin.AlbumOrigin -> strings.findInAlbum
                                            PlaybackOrigin.LibrarySongsOrigin -> strings.findInLibrarySongs
                                            is PlaybackOrigin.ChartsOrigin -> strings.findInChart
                                            PlaybackOrigin.DownloadsOrigin -> strings.findInDownloads
                                            PlaybackOrigin.HistoryOrigin -> strings.findInHistory
                                            PlaybackOrigin.None -> strings.findInPlaylist
                                        }
                                        DropdownMenuItem(
                                            text = { Text(if (findingInPlaylist) strings.searchingPlaylists else findLabel) },
                                            leadingIcon = { Icon(Icons.Rounded.FindInPage, contentDescription = null) },
                                            enabled = !findingInPlaylist,
                                            onClick = {
                                                showMenu = false
                                                val origin = state.origin
                                                if (origin != PlaybackOrigin.None) {
                                                    onLocateInOrigin(origin, now.track)
                                                } else if (!signedIn) {
                                                    actionFeedback = "Sign in to search your library playlists."
                                                } else {
                                                    findingInPlaylist = true
                                                    scope.launch {
                                                        try {
                                                            runUiCatching { repo.findTrackInLibraryPlaylists(now.track) }
                                                                .onSuccess { match ->
                                                                    if (match != null) onLocateInPlaylist(match, now.track)
                                                                    else actionFeedback = strings.songNotInPlaylists
                                                                }
                                                                .onFailure { actionFeedback = strings.playlistSearchIncomplete }
                                                        } finally {
                                                            findingInPlaylist = false
                                                        }
                                                    }
                                                }
                                            },
                                        )
                                        FavoriteMenuItem(
                                            isFavorited = isCurrentFavorited,
                                            onClick = {
                                                showMenu = false
                                                toggleFavorite(now.track)
                                            },
                                        )
                                        val canOpenTrackArtist = now.track.artist.isNotBlank() &&
                                            !now.track.artist.equals("Unknown Artist", ignoreCase = true)
                                        if (canOpenTrackArtist) {
                                            DropdownMenuItem(
                                                text = { Text(strings.goToArtist) },
                                                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                                enabled = !resolvingArtist,
                                                onClick = {
                                                    showMenu = false
                                                    openArtistFor(now.track)
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(strings.addToLibrary) },
                                            leadingIcon = { Icon(Icons.Rounded.LibraryAdd, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                if (!signedIn) {
                                                    onRequireSignIn()
                                                    return@DropdownMenuItem
                                                }
                                                scope.launch {
                                                    runUiCatching { repo.addSongToLibrary(now.track) }
                                                        .onSuccess { actionFeedback = "${strings.addToLibrary}: \"${now.track.title}\"" }
                                                        .onFailure { actionFeedback = it.message ?: strings.somethingWentWrong }
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.addToPlaylist) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                if (!signedIn) {
                                                    onRequireSignIn()
                                                    return@DropdownMenuItem
                                                }
                                                showAddToPlaylist = true
                                            },
                                        )
                                        val dlState = computeDownloadState(now.track, offlineByKey, activeDownloads)
                                        val isOffline = dlState.isSaved
                                        if (!dlState.hasFullDownload) {
                                            val dlLabel = when (dlState) {
                                                TrackDownloadState.DOWNLOADING, TrackDownloadState.QUEUED -> strings.downloading
                                                TrackDownloadState.FAILED -> strings.retryDownload
                                                else -> strings.downloadSongAndLyrics
                                            }
                                            DropdownMenuItem(
                                                text = { Text(dlLabel) },
                                                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                                enabled = dlState == TrackDownloadState.NONE ||
                                                    dlState == TrackDownloadState.FAILED ||
                                                    dlState == TrackDownloadState.OFFLINE_PREVIEW,
                                                onClick = {
                                                    showMenu = false
                                                    handleTrackDownload(now.track, downloads, offline, activeDownloads)
                                                    actionFeedback = strings.downloading
                                                },
                                            )
                                        }
                                        if (dlState == TrackDownloadState.NEEDS_CONNECTION) {
                                            FixLicenseMenuItem(
                                                onClick = {
                                                    showMenu = false
                                                    checkLicenses { listOf(now.track) }
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(strings.aboutSong) },
                                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                showAboutSong = true
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.audioQualityInfo) },
                                            leadingIcon = { Icon(Icons.Rounded.HighQuality, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                showQualityDialog = true
                                            },
                                        )
                                        if (isOffline) {
                                            ArtworkLookupMenuItem(
                                                onClick = {
                                                    showMenu = false
                                                    artworkLookupTrack = now.track
                                                },
                                            )
                                            RemoveDownloadMenuItem(
                                                text = strings.removeDownload,
                                                onClick = {
                                                    showMenu = false
                                                    downloads.remove(now.track)
                                                    actionFeedback = "${strings.removeDownload}: \"${now.track.title}\""
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                },
            ) { padding ->
                if (now == null) {
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        EmptyState(
                            icon = Icons.Rounded.PlayArrow,
                            title = strings.nothingPlaying,
                            message = strings.nothingPlayingMessage,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    return@Scaffold
                }

                val duration = state.durationMs.coerceAtLeast(0L)
                var dragging by remember(now.track.stableKey) { mutableStateOf(false) }
                var dragValue by remember(now.track.stableKey) { mutableFloatStateOf(0f) }
                val sliderValue = if (dragging) dragValue else state.positionMs.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f))

                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                AnimatedContent(
                    targetState = showLyrics,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (targetState) {
                            (slideInVertically(
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                                initialOffsetY = { it / 7 },
                            ) + fadeIn(tween(300)) + scaleIn(
                                initialScale = 0.96f,
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                            )).togetherWith(
                                slideOutVertically(
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                    targetOffsetY = { -it / 10 },
                                ) + fadeOut(tween(200)) + scaleOut(
                                    targetScale = 0.95f,
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                ),
                            )
                        } else {
                            (slideInVertically(
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                                initialOffsetY = { -it / 10 },
                            ) + fadeIn(tween(300)) + scaleIn(
                                initialScale = 0.95f,
                                animationSpec = tween(380, easing = FastOutSlowInEasing),
                            )).togetherWith(
                                slideOutVertically(
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                    targetOffsetY = { it / 7 },
                                ) + fadeOut(tween(200)) + scaleOut(
                                    targetScale = 0.96f,
                                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                                ),
                            )
                        }
                    },
                    label = "nowPlayingLyricsTransition",
                ) { lyricsMode ->
                    if (lyricsMode) {
                        LyricsPanel(
                            track = displayTrack ?: now.track,
                            quality = now.quality,
                            lyrics = lyricsData,
                            loading = lyricsLoading,
                            positionMs = state.positionMs,
                            durationMs = duration,
                            sliderValue = sliderValue,
                            dragging = dragging,
                            dragValue = dragValue,
                            onDragChange = {
                                dragging = true
                                dragValue = it
                            },
                            onDragFinished = {
                                playback.seekTo(dragValue.toLong())
                                dragging = false
                            },
                            isPlaying = state.isPlaying,
                            isBuffering = state.isLoading || state.isBuffering,
                            loadingProgress = state.loadingProgress?.takeIf { state.isLoading },
                            shuffle = state.shuffle,
                            repeatMode = state.repeatMode,
                            hasPrevious = state.hasPrevious,
                            hasNext = state.hasNext,
                            tailNoise = state.tailNoise,
                            crossfade = state.crossfade,
                            statusLabelAlpha = { statusLabelAlpha.value },
                            useArtworkBg = useArtworkBg,
                            fgPrimary = fgPrimary,
                            fgSecondary = fgSecondary,
                            fgSubtle = fgSubtle,
                            navBottom = navBottom,
                            onSeek = { playback.seekTo(it) },
                            onTogglePlay = { playback.togglePlayPause() },
                            onPrevious = { playback.previous() },
                            onNext = { playback.next() },
                            onToggleShuffle = { playback.toggleShuffle() },
                            onCycleRepeat = { playback.cycleRepeat() },
                            onToggleLyrics = { showLyrics = false },
                            onOpenQuality = { showQualityDialog = true },
                            progressBarStyle = progressBarStyle,
                            progressBarPassedEffect = progressBarPassedEffect,
                            passedEffectColors = passedEffectColors,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = navBottom + 32.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(36.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = if (useArtworkBg) 14.dp else 2.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (useArtworkBg) Color.Black.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                                ) {
                                    Artwork(
                                        url = (displayTrack ?: now.track).artworkUrl,
                                        contentDescription = now.track.title,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        shape = RoundedCornerShape(36.dp),
                                        sizePx = DownloadRepository.OFFLINE_ARTWORK_SIZE,
                                        iconSize = 80.dp,
                                    )
                                }
                            }

                            if (!state.notice.isNullOrBlank()) {
                                item {
                                    Surface(
                                        color = if (useArtworkBg) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                state.notice.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = { playback.dismissNotice() }) {
                                                Text(strings.dismiss, color = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onTertiaryContainer)
                                            }
                                        }
                                    }
                                }
                            }
                            val playbackError = if (state.licenseConnectionError) strings.licenseConnectionError else state.error
                            if (!playbackError.isNullOrBlank()) {
                                item {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Error,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Text(
                                                playbackError,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = { playback.clearError() }) { Text(strings.dismiss) }
                                        }
                                    }
                                }
                            }

                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = now.track.title,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = fgPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (now.track.isExplicit) {
                                            Icon(
                                                Icons.Rounded.Explicit,
                                                contentDescription = "Explicit",
                                                tint = fgSecondary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    val heartScale = remember(now.track.stableKey) { Animatable(1f) }
                                    var prevFavTrackKey by remember { mutableStateOf<String?>(null) }
                                    var prevFavState by remember { mutableStateOf(isCurrentFavorited) }
                                    LaunchedEffect(now.track.stableKey, isCurrentFavorited) {
                                        if (prevFavTrackKey == now.track.stableKey && prevFavState != isCurrentFavorited) {
                                            heartScale.snapTo(if (isCurrentFavorited) 0.78f else 0.88f)
                                            heartScale.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = if (isCurrentFavorited) 0.42f else Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            )
                                        }
                                        prevFavTrackKey = now.track.stableKey
                                        prevFavState = isCurrentFavorited
                                    }
                                    val heartTint by animateColorAsState(
                                        targetValue = if (isCurrentFavorited) FavoriteHeartColor else fgSecondary,
                                        animationSpec = tween(220),
                                        label = "nowPlayingHeartTint",
                                    )
                                    IconButton(
                                        onClick = { toggleFavorite(now.track) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isCurrentFavorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (isCurrentFavorited) strings.unfavoriteSong else strings.favoriteSong,
                                            tint = heartTint,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .graphicsLayer {
                                                    scaleX = heartScale.value
                                                    scaleY = heartScale.value
                                                },
                                        )
                                    }
                                }
                            }
                            item {
                                val canOpenArtist = now.track.artist.isNotBlank() &&
                                    !now.track.artist.equals("Unknown Artist", ignoreCase = true)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (canOpenArtist && !resolvingArtist) {
                                                Modifier.clickable { openArtistFor(now.track) }
                                            } else Modifier,
                                        )
                                        .padding(vertical = 2.dp),
                                ) {
                                    Text(
                                        text = now.track.artist,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = fgSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (resolvingArtist) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = fgSecondary,
                                        )
                                    } else if (canOpenArtist) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = strings.goToArtist,
                                            tint = fgSecondary.copy(alpha = 0.72f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }

                            item {
                                PlayerTransportSection(
                                    positionMs = state.positionMs,
                                    durationMs = duration,
                                    sliderValue = sliderValue,
                                    dragging = dragging,
                                    dragValue = dragValue,
                                    onDragChange = {
                                        dragging = true
                                        dragValue = it
                                    },
                                    onDragFinished = {
                                        playback.seekTo(dragValue.toLong())
                                        dragging = false
                                    },
                                    isPlaying = state.isPlaying,
                                    isBuffering = state.isLoading || state.isBuffering,
                                    loadingProgress = state.loadingProgress?.takeIf { state.isLoading },
                                    shuffle = state.shuffle,
                                    repeatMode = state.repeatMode,
                                    hasPrevious = state.hasPrevious,
                                    hasNext = state.hasNext,
                                    tailNoise = state.tailNoise,
                                    crossfade = state.crossfade,
                                    statusLabelAlpha = { statusLabelAlpha.value },
                                    quality = now.quality,
                                    lyricsActive = false,
                                    compact = false,
                                    progressBarStyle = progressBarStyle,
                                    progressBarPassedEffect = progressBarPassedEffect,
                                    passedEffectColors = passedEffectColors,
                                    useArtworkBg = useArtworkBg,
                                    fgSecondary = fgSecondary,
                                    fgSubtle = fgSubtle,
                                    onTogglePlay = { playback.togglePlayPause() },
                                    onPrevious = { playback.previous() },
                                    onNext = { playback.next() },
                                    onToggleShuffle = { playback.toggleShuffle() },
                                    onCycleRepeat = { playback.cycleRepeat() },
                                    onToggleLyrics = { showLyrics = true },
                                    onOpenQuality = { showQualityDialog = true },
                                )
                            }

                            item {
                                Text(
                                    text = strings.upNext,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fgPrimary,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                )
                            }

                            val upcoming = state.upcoming(20)
                            if (upcoming.isNotEmpty()) {
                                itemsIndexed(
                                    items = upcoming,
                                    key = { _, queueIndex -> "up-$queueIndex" },
                                ) { _, queueIndex ->
                                    val track = state.queue[queueIndex]
                                    Surface(
                                        color = if (useArtworkBg) Color.White.copy(alpha = 0.07f) else Color.Transparent,
                                        shape = RoundedCornerShape(16.dp),
                                    ) {
                                        TrackRow(
                                            track = offlineDisplayTrack(track, offlineByKey),
                                            showArtwork = true,
                                            onClick = { playback.playFromQueue(queueIndex) },
                                            downloadState = TrackDownloadState.NONE,
                                            onDownload = {},
                                            showDownload = false,
                                            titleColor = fgPrimary,
                                            subtitleColor = fgSecondary,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            } else {
                                item {
                                    Text(
                                        text = strings.endOfQueue,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = fgSecondary,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    )
                                }
                            }
                            item { Spacer(Modifier.height(12.dp)) }
                        }
                    }
                }

                // Floating animated feedback pill overlaid at the top so the player layout never jumps.
                AnimatedVisibility(
                    visible = !actionFeedback.isNullOrBlank(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp, start = 20.dp, end = 20.dp)
                        .zIndex(12f),
                    enter = slideInVertically(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                        initialOffsetY = { -it - 24 },
                    ) + fadeIn(tween(180)) + scaleIn(
                        initialScale = 0.92f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                        targetOffsetY = { -it / 2 - 12 },
                    ) + fadeOut(tween(150)) + scaleOut(
                        targetScale = 0.95f,
                        animationSpec = tween(160),
                    ),
                ) {
                    val msg = renderedFeedback ?: return@AnimatedVisibility
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (useArtworkBg) Color(0xE0181820) else MaterialTheme.colorScheme.inverseSurface,
                        contentColor = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.inverseOnSurface,
                        border = BorderStroke(
                            1.dp,
                            if (useArtworkBg) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.12f),
                        ),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { actionFeedback = null },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                }
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SeekProgressBar(
    style: PlayerProgressBarStyle,
    sliderValue: Float,
    durationMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    dragging: Boolean,
    onDragChange: (Float) -> Unit,
    onDragFinished: () -> Unit,
    useArtworkBg: Boolean,
    tailNoise: TailNoiseOverlay = TailNoiseOverlay(),
    crossfade: CrossfadeUiState = CrossfadeUiState(),
    passedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    passedColors: List<Color> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.toFloat().coerceAtLeast(1f)
    val range = 0f..safeDuration
    val enabled = durationMs > 0L
    val smoothFraction = remember { mutableFloatStateOf((sliderValue / safeDuration).coerceIn(0f, 1f)) }

    if (dragging) {
        smoothFraction.floatValue = (sliderValue / safeDuration).coerceIn(0f, 1f)
    }

    LaunchedEffect(isPlaying, isBuffering, dragging, durationMs, sliderValue) {
        if (dragging) return@LaunchedEffect
        if (durationMs <= 0L) {
            smoothFraction.floatValue = 0f
            return@LaunchedEffect
        }
        val anchorMs = sliderValue.toDouble().coerceIn(0.0, durationMs.toDouble())
        if (!isPlaying || isBuffering) {
            smoothFraction.floatValue = (anchorMs / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
            return@LaunchedEffect
        }
        val currentDisplayedMs = smoothFraction.floatValue.toDouble() * durationMs.toDouble()
        val drift = anchorMs - currentDisplayedMs
        // Snap immediately on track change or explicit seek; otherwise smoothly absorb tiny poll jitter.
        val startMs = if (kotlin.math.abs(drift) > 900.0) anchorMs else currentDisplayedMs
        val initialError = anchorMs - startMs
        val maxProjectedMs = minOf(durationMs.toDouble(), anchorMs + 700.0)
        var startFrameMs = -1L
        while (true) {
            withFrameMillis { frameMs ->
                if (startFrameMs < 0L) startFrameMs = frameMs
                val elapsedMs = (frameMs - startFrameMs).coerceAtLeast(0L).toDouble()
                val correctionFactor = (elapsedMs / 220.0).coerceIn(0.0, 1.0)
                val projected = (startMs + initialError * correctionFactor + elapsedMs)
                    .coerceIn(0.0, maxProjectedMs)
                smoothFraction.floatValue = (projected / durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        }
    }

    val activeColor = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.primary
    val effectiveSliderActiveColor = rememberTransitionAwareActiveColor(
        baseColor = activeColor,
        tailNoise = tailNoise,
        crossfade = crossfade,
        onDarkSurface = useArtworkBg,
    )
    val trackColor = if (useArtworkBg) {
        Color.White.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val sliderColors = if (useArtworkBg) {
        SliderDefaults.colors(
            thumbColor = effectiveSliderActiveColor,
            activeTrackColor = effectiveSliderActiveColor,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
        )
    } else {
        SliderDefaults.colors(
            thumbColor = effectiveSliderActiveColor,
            activeTrackColor = effectiveSliderActiveColor,
        )
    }

    if (style == PlayerProgressBarStyle.SLIDER) {
        val transitionBusy = crossfade.active || (tailNoise.activeNow && tailNoise.kind != AudioTailKind.NONE)
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            Slider(
                value = if (dragging) sliderValue else (smoothFraction.floatValue * safeDuration).coerceIn(0f, safeDuration),
                onValueChange = onDragChange,
                onValueChangeFinished = onDragFinished,
                valueRange = range,
                enabled = enabled,
                colors = sliderColors,
                modifier = Modifier.fillMaxWidth(),
            )
            if (passedEffect != ProgressBarPassedEffect.NONE && !transitionBusy) {
                PassedProgressEffectOverlay(
                    effect = passedEffect,
                    style = PlayerProgressBarStyle.SLIDER,
                    progress = { smoothFraction.floatValue },
                    isPlaying = isPlaying && !isBuffering,
                    baseColor = effectiveSliderActiveColor,
                    passedColors = passedColors,
                    onDarkSurface = useArtworkBg,
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
            }
            if (tailNoise.hasHighlight || crossfade.active) {
                ProgressEffectsOverlay(
                    tailNoise = tailNoise,
                    crossfade = crossfade,
                    isPlaying = isPlaying && !isBuffering,
                    onDarkSurface = useArtworkBg,
                    horizontalInset = 10.dp,
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
            }
        }
        return
    }

    Box(
        modifier = modifier.height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        ProgressBarVisual(
            style = style,
            progress = { smoothFraction.floatValue },
            isPlaying = isPlaying && !isBuffering,
            activeColor = activeColor,
            trackColor = trackColor,
            tailNoise = tailNoise,
            crossfade = crossfade,
            passedEffect = passedEffect,
            passedColors = passedColors,
            onDarkSurface = useArtworkBg,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        )
        // Invisible slider handles seek gestures and accessibility over the decorative bar.
        Slider(
            value = sliderValue,
            onValueChange = onDragChange,
            onValueChangeFinished = onDragFinished,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = 0f },
        )
    }
}

@Composable
private fun PlayerTransportSection(
    positionMs: Long,
    durationMs: Long,
    sliderValue: Float,
    dragging: Boolean,
    dragValue: Float,
    onDragChange: (Float) -> Unit,
    onDragFinished: () -> Unit,
    isPlaying: Boolean,
    isBuffering: Boolean,
    loadingProgress: Float?,
    shuffle: Boolean,
    repeatMode: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    tailNoise: TailNoiseOverlay = TailNoiseOverlay(),
    crossfade: CrossfadeUiState = CrossfadeUiState(),
    statusLabelAlpha: () -> Float = { 1f },
    quality: AudioQualityInfo?,
    lyricsActive: Boolean,
    compact: Boolean,
    progressBarStyle: PlayerProgressBarStyle,
    progressBarPassedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    passedEffectColors: List<Color> = emptyList(),
    useArtworkBg: Boolean,
    fgSecondary: Color,
    fgSubtle: Color,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenQuality: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val skipSize = if (compact) 48.dp else 56.dp
    val skipIconSize = if (compact) 26.dp else 30.dp
    val playSize = if (compact) 64.dp else 76.dp
    val playIconSize = if (compact) 34.dp else 40.dp
    val spinnerSize = if (compact) 26.dp else 30.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
    ) {
        SeekProgressBar(
            style = progressBarStyle,
            sliderValue = sliderValue,
            durationMs = durationMs,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            dragging = dragging,
            onDragChange = onDragChange,
            onDragFinished = onDragFinished,
            useArtworkBg = useArtworkBg,
            tailNoise = tailNoise,
            crossfade = crossfade,
            passedEffect = progressBarPassedEffect,
            passedColors = passedEffectColors,
            modifier = Modifier.fillMaxWidth(),
        )
        val strings = LocalStrings.current
        val statusIndicator = remember(crossfade, tailNoise, strings) {
            when {
                crossfade.active -> progressCrossfadeAccentColor(crossfade.progress, useArtworkBg) to
                    strings.progressCrossfading(crossfade.incomingTitle)
                tailNoise.activeNow && tailNoise.kind == AudioTailKind.WHITE_NOISE ->
                    progressTailAccentColor(AudioTailKind.WHITE_NOISE, useArtworkBg) to
                        strings.progressSkippingWhiteNoise
                tailNoise.activeNow && tailNoise.kind == AudioTailKind.SILENCE ->
                    progressTailAccentColor(AudioTailKind.SILENCE, useArtworkBg) to
                        strings.progressSkippingSilence
                tailNoise.hasHighlight && tailNoise.kind == AudioTailKind.WHITE_NOISE ->
                    progressTailAccentColor(AudioTailKind.WHITE_NOISE, useArtworkBg) to
                        strings.progressWhiteNoiseTail
                tailNoise.hasHighlight && tailNoise.kind == AudioTailKind.SILENCE ->
                    progressTailAccentColor(AudioTailKind.SILENCE, useArtworkBg) to
                        strings.progressSilenceTail
                else -> null
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                formatDuration((if (dragging) dragValue.toLong() else positionMs).coerceAtLeast(0L)),
                style = MaterialTheme.typography.labelMedium,
                color = fgSecondary,
            )
            if (statusIndicator != null) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .graphicsLayer { alpha = statusLabelAlpha().coerceIn(0f, 1f) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusIndicator.first),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = statusIndicator.second,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusIndicator.first,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = fgSecondary,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) 4.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = if (shuffle) "Shuffle on" else "Shuffle off",
                    tint = when {
                        shuffle && useArtworkBg -> Color.White
                        shuffle -> MaterialTheme.colorScheme.primary
                        else -> fgSubtle
                    },
                )
            }
            FilledTonalIconButton(
                onClick = {
                    view.performSoftHaptic()
                    onPrevious()
                },
                enabled = hasPrevious,
                colors = if (useArtworkBg) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                        disabledContainerColor = Color.White.copy(alpha = 0.08f),
                        disabledContentColor = Color.White.copy(alpha = 0.35f),
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier.size(skipSize),
            ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(skipIconSize))
            }
            FilledIconButton(
                onClick = {
                    view.performSoftHaptic()
                    onTogglePlay()
                },
                colors = if (useArtworkBg) {
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF141218),
                    )
                } else {
                    IconButtonDefaults.filledIconButtonColors()
                },
                modifier = Modifier.size(playSize),
                shape = CircleShape,
            ) {
                if (isBuffering) {
                    if (loadingProgress != null) {
                        CircularProgressIndicator(
                            progress = { loadingProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.size(spinnerSize),
                            strokeWidth = 3.dp,
                            color = if (useArtworkBg) Color(0xFF141218) else MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(spinnerSize),
                            strokeWidth = 3.dp,
                            color = if (useArtworkBg) Color(0xFF141218) else MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(playIconSize),
                    )
                }
            }
            FilledTonalIconButton(
                onClick = {
                    view.performSoftHaptic()
                    onNext()
                },
                enabled = hasNext,
                colors = if (useArtworkBg) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.16f),
                        contentColor = Color.White,
                        disabledContainerColor = Color.White.copy(alpha = 0.08f),
                        disabledContentColor = Color.White.copy(alpha = 0.35f),
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier.size(skipSize),
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(skipIconSize))
            }
            IconButton(onClick = onCycleRepeat) {
                val repeatOn = repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
                Icon(
                    imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = when (repeatMode) {
                        androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat one"
                        androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat all"
                        else -> "Repeat off"
                    },
                    tint = when {
                        repeatOn && useArtworkBg -> Color.White
                        repeatOn -> MaterialTheme.colorScheme.primary
                        else -> fgSubtle
                    },
                )
            }
        }

        // Subtle utility pills below playback controls: Lyrics + Audio quality.
        Row(
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val pillBg = if (useArtworkBg) {
                Color.White.copy(alpha = 0.11f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
            }
            val pillBorder = if (useArtworkBg) {
                BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f))
            } else {
                BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            val activeLyricsBg = if (useArtworkBg) {
                Color.White.copy(alpha = 0.24f)
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
            val activeLyricsFg = if (useArtworkBg) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            Surface(
                color = if (lyricsActive) activeLyricsBg else pillBg,
                contentColor = if (lyricsActive) activeLyricsFg else fgSubtle,
                border = if (lyricsActive) null else pillBorder,
                shape = CircleShape,
                modifier = Modifier.clickable(onClick = onToggleLyrics),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.Lyrics, contentDescription = LocalStrings.current.lyricsLabel, modifier = Modifier.size(13.dp))
                    Text(LocalStrings.current.lyricsLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (quality != null && quality.hasAnyInfo) {
                Surface(
                    color = pillBg,
                    contentColor = fgSubtle,
                    border = pillBorder,
                    shape = CircleShape,
                    modifier = Modifier.clickable(onClick = onOpenQuality),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                quality.transcoded -> Icons.Rounded.SyncAlt
                                quality.isLossless -> Icons.Rounded.GraphicEq
                                else -> Icons.Rounded.HighQuality
                            },
                            contentDescription = if (quality.transcoded) "Audio quality · transcoded" else "Audio quality",
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (quality.transcoded) {
                                "${quality.transcodeLabel} · ${quality.badgeLabel(includeTranscode = false)}"
                            } else {
                                quality.badgeLabel(includeTranscode = false)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsPanel(
    track: Track,
    quality: AudioQualityInfo?,
    lyrics: SongLyrics?,
    loading: Boolean,
    positionMs: Long,
    durationMs: Long,
    sliderValue: Float,
    dragging: Boolean,
    dragValue: Float,
    onDragChange: (Float) -> Unit,
    onDragFinished: () -> Unit,
    isPlaying: Boolean,
    isBuffering: Boolean,
    loadingProgress: Float?,
    shuffle: Boolean,
    repeatMode: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
    tailNoise: TailNoiseOverlay = TailNoiseOverlay(),
    crossfade: CrossfadeUiState = CrossfadeUiState(),
    statusLabelAlpha: () -> Float = { 1f },
    useArtworkBg: Boolean,
    fgPrimary: Color,
    fgSecondary: Color,
    fgSubtle: Color,
    navBottom: Dp,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenQuality: () -> Unit,
    progressBarStyle: PlayerProgressBarStyle,
    progressBarPassedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    passedEffectColors: List<Color> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val activeIdx = remember(lyrics, positionMs) {
        if (lyrics != null && lyrics.isSynced) {
            LyricsRepository.activeLineIndex(lyrics.lines, positionMs)
        } else {
            -1
        }
    }

    // Start the list near the current line so opening lyrics never flashes at the top and
    // then jumps down to the active line. Keep the same state while the same lyrics are shown.
    val initialAnchorIndex = remember(track.stableKey, lyrics) {
        (activeIdx - 1).coerceAtLeast(0)
    }
    val listState = remember(track.stableKey, lyrics) {
        LazyListState(firstVisibleItemIndex = initialAnchorIndex)
    }

    // Only user drags put the lyrics into browsing mode (temporarily unblurred).
    // Programmatic auto-scroll also flips isScrollInProgress, so watching that flag here made
    // every auto-scroll cancel itself via userBrowsing -> animation stuck/jumping repeatedly.
    var userBrowsing by remember(track.stableKey) { mutableStateOf(false) }
    var isDragging by remember(track.stableKey) { mutableStateOf(false) }
    var dragEpoch by remember(track.stableKey) { mutableIntStateOf(0) }

    LaunchedEffect(listState, track.stableKey) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    isDragging = true
                    dragEpoch++
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    isDragging = false
                    dragEpoch++
                }
            }
        }
    }

    LaunchedEffect(isDragging, dragEpoch) {
        if (isDragging) {
            userBrowsing = true
        } else if (userBrowsing) {
            delay(1800)
            if (!isDragging) userBrowsing = false
        }
    }

    LaunchedEffect(activeIdx, userBrowsing, listState) {
        if (activeIdx >= 0 && !userBrowsing) {
            // Wait for the lazy list to be measured before calculating the anchor offset.
            val viewportHeight = snapshotFlow { listState.layoutInfo.viewportSize.height }
                .first { it > 0 }
            // Let any previous fling/scroll settle before starting the smooth recenter.
            snapshotFlow { listState.isScrollInProgress }.first { !it }
            val centerOffset = -(viewportHeight / 4)
            listState.animateScrollToItem(index = activeIdx, scrollOffset = centerOffset)
        }
    }

    Column(modifier = modifier) {
        // Compact track banner at the top of Lyrics view.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Artwork(
                url = track.artworkUrl,
                contentDescription = track.title,
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp),
                iconSize = 22.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = fgPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = fgSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.07f to Color.Black,
                            0.90f to Color.Black,
                            1.0f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            when {
                loading -> AppLoading(label = LocalStrings.current.loadingLyrics, modifier = Modifier.align(Alignment.Center))
                lyrics == null || lyrics.lines.isEmpty() -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = fgSubtle,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = LocalStrings.current.noLyricsAvailable,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary,
                    )
                    Text(
                        text = LocalStrings.current.noLyricsMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(lyrics.lines, key = { index, line -> "lyric-$index-${line.startMs}" }) { index, line ->
                        val hasSyncedFocus = lyrics.isSynced && activeIdx >= 0
                        val distance = if (hasSyncedFocus) kotlin.math.abs(index - activeIdx) else 0
                        val isActive = hasSyncedFocus && distance == 0
                        val isPast = hasSyncedFocus && index < activeIdx

                        val targetBlur = when {
                            !hasSyncedFocus || userBrowsing || distance == 0 -> 0.dp
                            else -> (distance * 1.8f).coerceAtMost(16f).dp
                        }
                        val targetScale = when {
                            !hasSyncedFocus -> 0.96f
                            isActive -> 1.0f
                            userBrowsing -> 0.95f
                            distance == 1 -> 0.94f
                            else -> 0.91f
                        }
                        val targetAlpha = when {
                            !hasSyncedFocus -> 0.90f
                            isActive -> 1.0f
                            userBrowsing -> 0.84f
                            isPast -> (0.44f - (distance - 1) * 0.07f).coerceAtLeast(0.18f)
                            else -> (0.62f - (distance - 1) * 0.08f).coerceAtLeast(0.24f)
                        }

                        val animatedBlur by animateDpAsState(
                            targetValue = targetBlur,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                            label = "lyricBlur",
                        )
                        val animatedScale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = spring(
                                dampingRatio = 0.82f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            label = "lyricScale",
                        )
                        val animatedAlpha by animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                            label = "lyricAlpha",
                        )

                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 32.sp),
                            fontWeight = FontWeight.Bold,
                            color = fgPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = animatedScale
                                    scaleY = animatedScale
                                    alpha = animatedAlpha
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .then(
                                    if (animatedBlur > 0.05.dp) {
                                        Modifier.blur(
                                            radius = animatedBlur,
                                            edgeTreatment = BlurredEdgeTreatment.Unbounded,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .then(
                                    if (lyrics.isSynced && line.startMs >= 0L) {
                                        Modifier.clickable {
                                            userBrowsing = false
                                            onSeek(line.startMs)
                                        }
                                    } else Modifier,
                                )
                                .padding(vertical = 2.dp),
                        )
                    }
                    item {
                        val sourceNote = LocalStrings.current.lyricsSourceNote(
                            source = lyrics.source,
                            isOffline = lyrics.isOffline,
                            isSynced = lyrics.isSynced,
                        )
                        Text(
                            text = sourceNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = fgSubtle,
                            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
                        )
                    }
                }
            }
        }

        // Fullscreen-style playback controls at the bottom of the Lyrics view.
        PlayerTransportSection(
            positionMs = positionMs,
            durationMs = durationMs,
            sliderValue = sliderValue,
            dragging = dragging,
            dragValue = dragValue,
            onDragChange = onDragChange,
            onDragFinished = onDragFinished,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            loadingProgress = loadingProgress,
            shuffle = shuffle,
            repeatMode = repeatMode,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            tailNoise = tailNoise,
            crossfade = crossfade,
            statusLabelAlpha = statusLabelAlpha,
            quality = quality,
            lyricsActive = true,
            compact = true,
            progressBarStyle = progressBarStyle,
            progressBarPassedEffect = progressBarPassedEffect,
            passedEffectColors = passedEffectColors,
            useArtworkBg = useArtworkBg,
            fgSecondary = fgSecondary,
            fgSubtle = fgSubtle,
            onTogglePlay = onTogglePlay,
            onPrevious = onPrevious,
            onNext = onNext,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onToggleLyrics = onToggleLyrics,
            onOpenQuality = onOpenQuality,
            modifier = Modifier.padding(
                start = 20.dp,
                end = 20.dp,
                top = 2.dp,
                bottom = navBottom + 12.dp,
            ),
        )
    }
}

@Composable
private fun QualitySectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun QualityDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.widthIn(min = 84.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

internal fun formatAudioTrackEncoding(encoding: Int, unknownLabel: String): String = when (encoding) {
    androidx.media3.common.C.ENCODING_PCM_16BIT -> "PCM 16-bit"
    androidx.media3.common.C.ENCODING_PCM_24BIT,
    androidx.media3.common.C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "PCM 24-bit"
    androidx.media3.common.C.ENCODING_PCM_32BIT,
    androidx.media3.common.C.ENCODING_PCM_32BIT_BIG_ENDIAN -> "PCM 32-bit"
    androidx.media3.common.C.ENCODING_PCM_FLOAT -> "PCM Float 32-bit"
    else -> unknownLabel
}

internal fun formatOutputRouteCapabilities(
    encodings: IntArray,
    sampleRates: IntArray,
): String? = formatPlaybackRouteCapabilities(encodings, sampleRates)
