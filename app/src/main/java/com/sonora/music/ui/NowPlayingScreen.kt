package com.sonora.music.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.core.formatDuration
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.lyrics.LyricsRepository
import com.sonora.music.lyrics.SongLyrics
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    onRequireSignIn: () -> Unit,
    onLocateInOrigin: (PlaybackOrigin, Track) -> Unit,
    onLocateInPlaylist: (Playlist, Track) -> Unit,
    onBack: () -> Unit,
) {
    val state by playback.state.collectAsStateWithLifecycle()
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val activeDownloads by downloads.active.collectAsStateWithLifecycle()
    val now = state.nowPlaying
    val scope = rememberCoroutineScope()

    var showMenu by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showAboutSong by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsData by remember(now?.track?.stableKey) { mutableStateOf<SongLyrics?>(null) }
    var lyricsSearched by remember(now?.track?.stableKey) { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var findingInPlaylist by remember { mutableStateOf(false) }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val useArtworkBg = artworkBackground && now != null
    val palette = if (useArtworkBg) rememberArtworkPalette(now.track.artworkUrl) else ArtworkColorPalette.Default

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
        val offlineDir = downloads.offlineDirFor(now.track.stableKey)
        lyricsData = runCatching { lyricsRepo.loadLyrics(now.track, offlineDir) }.getOrNull()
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

    if (showAboutSong && now != null) {
        AboutSongSheet(
            track = now.track,
            repo = repo,
            downloads = downloads,
            activePlaybackQuality = now.quality,
            onDismiss = { showAboutSong = false },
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

    if (showQualityDialog && now != null) {
        val q = now.quality
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Audio Quality") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QualityDetailRow("Source", now.sourceLabel)
                    if (q != null && q.hasAnyInfo) {
                        if (q.transcoded) {
                            QualityDetailRow("Processing", "Transcoded on device")
                            if (q.sourceSummary.isNotBlank()) {
                                QualityDetailRow("Original stream", q.sourceSummary)
                            }
                        }
                        if (q.codec.isNotBlank()) {
                            val tier = when {
                                q.isHiRes -> "${q.codec} (Hi-Res Lossless)"
                                q.isLossless -> "${q.codec} (Lossless)"
                                else -> q.codec
                            }
                            QualityDetailRow("Codec", tier)
                        }
                        if (q.bitrateKbps > 0) QualityDetailRow("Bitrate", "${q.bitrateKbps} kbps")
                        if (q.sampleRateHz > 0) QualityDetailRow("Sample rate", AudioQualityInfo.formatSampleRate(q.sampleRateHz))
                        if (q.bitDepth > 0) QualityDetailRow("Bit depth", "${q.bitDepth}-bit")
                        if (q.channels > 0) {
                            QualityDetailRow(
                                "Channels",
                                when (q.channels) {
                                    1 -> "Mono"
                                    2 -> "Stereo"
                                    else -> "${q.channels} channels"
                                },
                            )
                        }
                    } else {
                        Text(
                            "Stream details will appear once audio starts decoding.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) { Text("Close") }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                    TopAppBar(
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
                                Text(
                                    if (showLyrics) "Lyrics" else "Now Playing",
                                    fontWeight = FontWeight.SemiBold,
                                    color = fgPrimary,
                                )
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
                                            is PlaybackOrigin.PlaylistOrigin -> "Find in \"${origin.playlist.title}\""
                                            is PlaybackOrigin.AlbumOrigin -> "Find in album"
                                            PlaybackOrigin.LibrarySongsOrigin -> "Find in Library songs"
                                            is PlaybackOrigin.ChartsOrigin -> "Find in chart"
                                            PlaybackOrigin.DownloadsOrigin -> "Find in Downloads"
                                            PlaybackOrigin.None -> "Find in playlist"
                                        }
                                        DropdownMenuItem(
                                            text = { Text(if (findingInPlaylist) "Searching playlists…" else findLabel) },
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
                                                        val match = runCatching { repo.findTrackInLibraryPlaylists(now.track) }.getOrNull()
                                                        findingInPlaylist = false
                                                        if (match != null) {
                                                            onLocateInPlaylist(match, now.track)
                                                        } else {
                                                            actionFeedback = "Song was not found in your library playlists."
                                                        }
                                                    }
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to library") },
                                            leadingIcon = { Icon(Icons.Rounded.LibraryAdd, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                if (!signedIn) {
                                                    onRequireSignIn()
                                                    return@DropdownMenuItem
                                                }
                                                scope.launch {
                                                    runCatching { repo.addSongToLibrary(now.track) }
                                                        .onSuccess { actionFeedback = "Added \"${now.track.title}\" to your library" }
                                                        .onFailure { actionFeedback = it.message ?: "Could not add song to library." }
                                                }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to playlist") },
                                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                if (!signedIn) {
                                                    onRequireSignIn()
                                                    return@DropdownMenuItem
                                                }
                                                showAddToPlaylist = true
                                            },
                                        )
                                        val dlState = computeDownloadState(now.track, offline, activeDownloads)
                                        val isOffline = dlState == TrackDownloadState.OFFLINE_FULL || dlState == TrackDownloadState.OFFLINE_PREVIEW
                                        if (!isOffline) {
                                            val dlLabel = when (dlState) {
                                                TrackDownloadState.DOWNLOADING, TrackDownloadState.QUEUED -> "Downloading…"
                                                TrackDownloadState.FAILED -> "Retry download"
                                                else -> "Download song & lyrics"
                                            }
                                            DropdownMenuItem(
                                                text = { Text(dlLabel) },
                                                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                                enabled = dlState == TrackDownloadState.NONE || dlState == TrackDownloadState.FAILED,
                                                onClick = {
                                                    showMenu = false
                                                    handleTrackDownload(now.track, downloads, offline, activeDownloads)
                                                    actionFeedback = "Downloading song & lyrics…"
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("About song") },
                                            leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                showAboutSong = true
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Audio quality info") },
                                            leadingIcon = { Icon(Icons.Rounded.HighQuality, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                showQualityDialog = true
                                            },
                                        )
                                        if (isOffline) {
                                            RemoveDownloadMenuItem(
                                                text = "Remove download",
                                                onClick = {
                                                    showMenu = false
                                                    downloads.remove(now.track.stableKey)
                                                    actionFeedback = "Removed download for \"${now.track.title}\""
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
                            title = "Nothing playing",
                            message = "Pick a song from Home, Search or your Library to start listening.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    return@Scaffold
                }

                val duration = state.durationMs.coerceAtLeast(0L)
                var dragging by remember(now.track.stableKey) { mutableStateOf(false) }
                var dragValue by remember(now.track.stableKey) { mutableFloatStateOf(0f) }
                val sliderValue = if (dragging) dragValue else state.positionMs.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f))

                if (showLyrics) {
                    LyricsPanel(
                        track = now.track,
                        lyrics = lyricsData,
                        loading = lyricsLoading,
                        positionMs = state.positionMs,
                        durationMs = duration,
                        isPlaying = state.isPlaying,
                        isBuffering = state.isLoading || state.isBuffering,
                        hasPrevious = state.hasPrevious,
                        hasNext = state.hasNext,
                        useArtworkBg = useArtworkBg,
                        fgPrimary = fgPrimary,
                        fgSecondary = fgSecondary,
                        fgSubtle = fgSubtle,
                        navBottom = navBottom,
                        onSeek = { playback.seekTo(it) },
                        onTogglePlay = { playback.togglePlayPause() },
                        onPrevious = { playback.previous() },
                        onNext = { playback.next() },
                        modifier = Modifier.fillMaxSize().padding(padding),
                    )
                    return@Scaffold
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = navBottom + 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!actionFeedback.isNullOrBlank()) {
                        item {
                            Surface(
                                color = if (useArtworkBg) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = actionFeedback.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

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
                                url = now.track.artworkUrl,
                                contentDescription = now.track.title,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                shape = RoundedCornerShape(36.dp),
                                sizePx = 1000,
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
                                        Text("Dismiss", color = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onTertiaryContainer)
                                    }
                                }
                            }
                        }
                    }
                    if (!state.error.isNullOrBlank()) {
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
                                        state.error.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { playback.clearError() }) { Text("Dismiss") }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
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
                    }
                    item {
                        Text(
                            text = now.track.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = fgSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    item {
                        Slider(
                            value = sliderValue,
                            onValueChange = {
                                dragging = true
                                dragValue = it
                            },
                            onValueChangeFinished = {
                                playback.seekTo(dragValue.toLong())
                                dragging = false
                            },
                            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                            enabled = duration > 0L,
                            colors = if (useArtworkBg) {
                                SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                                )
                            } else {
                                SliderDefaults.colors()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                formatDuration((if (dragging) dragValue.toLong() else state.positionMs).coerceAtLeast(0L)),
                                style = MaterialTheme.typography.labelMedium,
                                color = fgSecondary,
                            )
                            Text(
                                formatDuration(duration),
                                style = MaterialTheme.typography.labelMedium,
                                color = fgSecondary,
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            IconButton(onClick = { playback.toggleShuffle() }) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    contentDescription = if (state.shuffle) "Shuffle on" else "Shuffle off",
                                    tint = when {
                                        state.shuffle && useArtworkBg -> Color.White
                                        state.shuffle -> MaterialTheme.colorScheme.primary
                                        else -> fgSubtle
                                    },
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { playback.previous() },
                                enabled = state.hasPrevious,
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
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(30.dp))
                            }
                            FilledIconButton(
                                onClick = { playback.togglePlayPause() },
                                colors = if (useArtworkBg) {
                                    IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF141218),
                                    )
                                } else {
                                    IconButtonDefaults.filledIconButtonColors()
                                },
                                modifier = Modifier.size(76.dp),
                                shape = CircleShape,
                            ) {
                                if (state.isLoading || state.isBuffering) {
                                    val loadingProgress = state.loadingProgress?.takeIf { state.isLoading }
                                    if (loadingProgress != null) {
                                        CircularProgressIndicator(
                                            progress = { loadingProgress.coerceIn(0f, 1f) },
                                            modifier = Modifier.size(30.dp),
                                            strokeWidth = 3.dp,
                                            color = if (useArtworkBg) Color(0xFF141218) else MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(30.dp),
                                            strokeWidth = 3.dp,
                                            color = if (useArtworkBg) Color(0xFF141218) else MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            FilledTonalIconButton(
                                onClick = { playback.next() },
                                enabled = state.hasNext,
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
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(30.dp))
                            }
                            IconButton(onClick = { playback.cycleRepeat() }) {
                                val repeatOn = state.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
                                Icon(
                                    imageVector = if (state.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = when (state.repeatMode) {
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
                    }

                    // Subtle utility pills below playback controls: Lyrics + Audio quality.
                    item {
                        Row(
                            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val pillBg = if (useArtworkBg) {
                                Color.White.copy(alpha = 0.10f)
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                            }
                            Surface(
                                color = pillBg,
                                contentColor = fgSubtle,
                                shape = CircleShape,
                                modifier = Modifier.clickable { showLyrics = true },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(Icons.Rounded.Lyrics, contentDescription = "Lyrics", modifier = Modifier.size(13.dp))
                                    Text("Lyrics", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            val quality = now.quality
                            if (quality != null && quality.hasAnyInfo) {
                                Surface(
                                    color = pillBg,
                                    contentColor = fgSubtle,
                                    shape = CircleShape,
                                    modifier = Modifier.clickable { showQualityDialog = true },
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

                    item {
                        Text(
                            text = "Up next",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgPrimary,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }

                    val upcomingStart = state.index + 1
                    if (upcomingStart in state.queue.indices) {
                        itemsIndexed(
                            items = state.queue.subList(upcomingStart, state.queue.size).take(20),
                            key = { index, track -> "up-${track.stableKey}-$index" },
                        ) { index, track ->
                            Surface(
                                color = if (useArtworkBg) Color.White.copy(alpha = 0.07f) else Color.Transparent,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                TrackRow(
                                    track = track,
                                    showArtwork = true,
                                    onClick = { playback.playFromQueue(upcomingStart + index) },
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
                                text = "End of queue",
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
    }
}

@Composable
private fun LyricsPanel(
    track: Track,
    lyrics: SongLyrics?,
    loading: Boolean,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    useArtworkBg: Boolean,
    fgPrimary: Color,
    fgSecondary: Color,
    fgSubtle: Color,
    navBottom: androidx.compose.ui.unit.Dp,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeIdx = remember(lyrics, positionMs) {
        if (lyrics != null && lyrics.isSynced) {
            LyricsRepository.activeLineIndex(lyrics.lines, positionMs)
        } else {
            -1
        }
    }

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = modifier) {
        // Compact track banner at the top of Lyrics view.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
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

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> AppLoading(label = "Loading lyrics…", modifier = Modifier.align(Alignment.Center))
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
                        text = "No lyrics available",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fgPrimary,
                    )
                    Text(
                        text = "Apple Music and LRCLIB did not return lyrics for this song.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = fgSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(lyrics.lines, key = { index, line -> "lyric-$index-${line.startMs}" }) { index, line ->
                        val isActive = lyrics.isSynced && index == activeIdx
                        val isPast = lyrics.isSynced && activeIdx >= 0 && index < activeIdx
                        val textColor = when {
                            !lyrics.isSynced -> fgPrimary.copy(alpha = 0.90f)
                            isActive -> fgPrimary
                            isPast -> fgPrimary.copy(alpha = 0.42f)
                            else -> fgPrimary.copy(alpha = 0.56f)
                        }
                        Text(
                            text = line.text,
                            style = if (isActive) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            fontWeight = if (isActive || !lyrics.isSynced) FontWeight.Bold else FontWeight.SemiBold,
                            color = textColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (lyrics.isSynced && line.startMs >= 0L) {
                                        Modifier.clickable { onSeek(line.startMs) }
                                    } else Modifier,
                                )
                                .padding(vertical = 2.dp),
                        )
                    }
                    item {
                        val sourceNote = buildString {
                            append("Lyrics via ${lyrics.source}")
                            if (lyrics.isOffline) append(" · Saved offline")
                            if (lyrics.isSynced) append(" · Tap any line to seek")
                        }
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

        // Compact playback bar at bottom of Lyrics view.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = navBottom + 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (durationMs > 0L) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(positionMs), style = MaterialTheme.typography.labelSmall, color = fgSecondary)
                    Text(formatDuration(durationMs), style = MaterialTheme.typography.labelSmall, color = fgSecondary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = onPrevious, enabled = hasPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = fgPrimary, modifier = Modifier.size(30.dp))
                }
                FilledIconButton(
                    onClick = onTogglePlay,
                    colors = if (useArtworkBg) {
                        IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF141218),
                        )
                    } else {
                        IconButtonDefaults.filledIconButtonColors()
                    },
                    modifier = Modifier.size(56.dp),
                    shape = CircleShape,
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = if (useArtworkBg) Color(0xFF141218) else MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                IconButton(onClick = onNext, enabled = hasNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = fgPrimary, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

@Composable
private fun QualityDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
