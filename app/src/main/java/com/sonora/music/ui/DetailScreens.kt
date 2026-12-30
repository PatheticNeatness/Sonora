package com.sonora.music.ui

import android.content.Intent
import android.net.Uri
import com.sonora.music.core.downloadIndex
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.rounded.GraphicEq
import com.sonora.music.core.PlaylistPosition
import com.sonora.music.core.PlaylistStart
import com.sonora.music.core.playlistStartPosition
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.AlbumPopularTracks
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.Artist
import com.sonora.music.core.MergedAlbumTrack
import com.sonora.music.core.Playlist
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.SongSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.mergeLibraryAndCatalogAlbumTracks
import com.sonora.music.core.sortedByOption
import com.sonora.music.data.ArtistDetail
import com.sonora.music.data.ChartsData
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.SyncCompletion
import com.sonora.music.data.SyncCoordinator
import com.sonora.music.data.moveItem
import com.sonora.music.data.playlistTrackOrderKey
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun Track.matchesRemovedEntry(removed: Track): Boolean {
    val libraryId = removed.libraryId?.takeIf { it.isNotBlank() }
    if (libraryId != null) return this.libraryId == libraryId
    val catalogId = removed.playableCatalogId?.takeIf { it.isNotBlank() }
    if (catalogId != null) return playableCatalogId == catalogId
    return id == removed.id
}

private fun ReleaseDetail.withoutRemovedTracks(removed: List<Track>): ReleaseDetail {
    if (removed.isEmpty()) return this
    val remaining = tracks.filterNot { candidate -> removed.any { candidate.matchesRemovedEntry(it) } }
    val diff = tracks.size - remaining.size
    if (diff == 0) return this
    return copy(
        tracks = remaining,
        trackCount = (trackCount - diff).coerceAtLeast(remaining.size),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    repo: MusicRepository,
    sync: SyncCoordinator,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    prefs: AppPrefs,
    signedIn: Boolean = false,
    focusTrackKey: String? = null,
    onRequireSignIn: () -> Unit = {},
    onPlaylistMutated: () -> Unit = {},
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenArtist: (Artist) -> Unit = {},
) {
    val loadKey = repo.playlistPositionKey(playlist)
    ReleaseScreen(
        title = playlist.title,
        loadKey = loadKey,
        cached = { repo.peekPlaylist(playlist.id, playlist.isLibrary) },
        load = { force -> repo.loadPlaylist(playlist.id, playlist.isLibrary, force) },
        verifySilent = { repo.verifyPlaylistIfStale(playlist.id, playlist.isLibrary) },
        lastSynced = { repo.lastPlaylistSyncedAt(playlist.id, playlist.isLibrary) },
        onBackgroundSync = { sync.syncPlaylist(loadKey, playlist.id, playlist.isLibrary, playlist.title) },
        sync = sync,
        repo = repo,
        playback = playback,
        downloads = downloads,
        prefs = prefs,
        origin = PlaybackOrigin.PlaylistOrigin(playlist),
        editablePlaylist = if (playlist.isLibrary) playlist else null,
        signedIn = signedIn,
        focusTrackKey = focusTrackKey,
        onRequireSignIn = onRequireSignIn,
        onPlaylistMutated = onPlaylistMutated,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying,
        onOpenArtist = onOpenArtist,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    album: Album,
    repo: MusicRepository,
    sync: SyncCoordinator,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    prefs: AppPrefs,
    signedIn: Boolean = false,
    focusTrackKey: String? = null,
    onRequireSignIn: () -> Unit = {},
    onLibraryMutated: () -> Unit = {},
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (Album) -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
) {
    val loadKey = "album:${album.isLibrary}:${album.id}"
    ReleaseScreen(
        title = album.title,
        loadKey = loadKey,
        cached = { repo.peekAlbum(album.id, album.isLibrary) },
        load = { force -> repo.loadAlbum(album.id, album.isLibrary, force) },
        verifySilent = { repo.verifyAlbumIfStale(album.id, album.isLibrary) },
        lastSynced = { repo.lastAlbumSyncedAt(album.id, album.isLibrary) },
        onBackgroundSync = { sync.syncAlbum(loadKey, album.id, album.isLibrary, album.title) },
        sync = sync,
        repo = repo,
        playback = playback,
        downloads = downloads,
        prefs = prefs,
        origin = PlaybackOrigin.AlbumOrigin(album),
        editablePlaylist = null,
        signedIn = signedIn,
        focusTrackKey = focusTrackKey,
        onRequireSignIn = onRequireSignIn,
        onPlaylistMutated = onLibraryMutated,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseScreen(
    title: String,
    loadKey: String,
    cached: suspend () -> ReleaseDetail?,
    load: suspend (force: Boolean) -> ReleaseDetail,
    verifySilent: suspend () -> ReleaseDetail?,
    lastSynced: suspend () -> Long?,
    onBackgroundSync: () -> Unit,
    sync: SyncCoordinator,
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    prefs: AppPrefs,
    origin: PlaybackOrigin,
    editablePlaylist: Playlist?,
    signedIn: Boolean,
    focusTrackKey: String?,
    onRequireSignIn: () -> Unit,
    onPlaylistMutated: () -> Unit,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (Album) -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    val strings = LocalStrings.current
    val settings by prefs.settings.collectAsStateWithLifecycle()
    val activeSyncTasks by sync.activeTasks.collectAsStateWithLifecycle()
    val releaseSyncTask = activeSyncTasks[loadKey]
    val isAlbum = origin is PlaybackOrigin.AlbumOrigin
    val checkLicenses = rememberLicenseCheck(downloads, signedIn, onRequireSignIn)
    val kindLabel = if (isAlbum) "album" else "playlist"
    var detail by remember(loadKey) { mutableStateOf<ReleaseDetail?>(null) }
    var lastSyncedAt by remember(loadKey) { mutableStateOf<Long?>(null) }
    var loading by remember(loadKey) { mutableStateOf(true) }
    var error by remember(loadKey) { mutableStateOf<String?>(null) }
    var syncing by remember(loadKey) { mutableStateOf(false) }
    val isSyncing = syncing || releaseSyncTask != null
    var syncError by remember(loadKey) { mutableStateOf<String?>(null) }
    var refreshTick by remember(loadKey) { mutableIntStateOf(0) }
    var pendingRemovalKeys by remember(loadKey) { mutableStateOf(setOf<String>()) }
    var removedTracks by remember(loadKey) { mutableStateOf(listOf<Track>()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRemoveDownloadsConfirm by remember { mutableStateOf(false) }
    var reorderMode by remember(loadKey) { mutableStateOf(false) }
    var reorderSaving by remember(loadKey) { mutableStateOf(false) }
    var reorderDraft by remember(loadKey) { mutableStateOf<List<Pair<String, Track>>>(emptyList()) }
    var reorderInitialKeys by remember(loadKey) { mutableStateOf<List<String>>(emptyList()) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var aboutSongTrack by remember { mutableStateOf<Track?>(null) }
    var artworkLookupTrack by remember { mutableStateOf<Track?>(null) }
    var showAboutAlbum by remember(loadKey) { mutableStateOf(false) }
    var resolvingAppleMusic by remember(loadKey) { mutableStateOf(false) }
    var catalogAlbumDetail by remember(loadKey) { mutableStateOf<ReleaseDetail?>(null) }
    var popularTracks by remember(loadKey) { mutableStateOf(AlbumPopularTracks()) }
    var resolvedCatalogTrackCount by remember(loadKey) { mutableIntStateOf(0) }
    var resolvedCatalogIsSingle by remember(loadKey) { mutableStateOf(false) }
    var addedToLibraryKeys by remember(loadKey) { mutableStateOf<Set<String>>(emptySet()) }
    var addingLibraryTrackKeys by remember(loadKey) { mutableStateOf<Set<String>>(emptySet()) }
    var addingAllToLibrary by remember(loadKey) { mutableStateOf(false) }
    var resolvingArtist by remember(loadKey) { mutableStateOf(false) }
    var artistChoices by remember(loadKey) { mutableStateOf<List<Artist>>(emptyList()) }
    var highlightedTrackKey by remember(loadKey, focusTrackKey) { mutableStateOf(focusTrackKey) }
    var positioned by remember(loadKey) { mutableStateOf(false) }
    var jumpRequest by remember(loadKey) { mutableStateOf<String?>(null) }
    val listState = remember(loadKey) { LazyListState() }
    val density = LocalDensity.current
    val topBarVisible = remember(loadKey) { mutableStateOf(true) }
    var activeJumpCount by remember(loadKey) { mutableIntStateOf(0) }
    var jumpJob by remember(loadKey) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val focusManager = LocalFocusManager.current
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val playing by playback.currentSong.collectAsStateWithLifecycle()
    val isTrackPlaying = activeTrackState.second
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val active by downloads.active.collectAsStateWithLifecycle()
    val overridesState by repo.playlistOverrides.data.collectAsStateWithLifecycle()
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggle(
        repo = repo,
        signedIn = signedIn,
        onSignIn = onRequireSignIn,
    )

    LaunchedEffect(detail?.tracks, catalogAlbumDetail?.tracks, signedIn) {
        val tracks = (detail?.tracks.orEmpty() + catalogAlbumDetail?.tracks.orEmpty()).distinctBy { it.stableKey }
        if (signedIn && tracks.isNotEmpty()) {
            repo.refreshSongFavorites(tracks.take(100))
            tracks.drop(100).chunked(150).forEach { batch ->
                repo.refreshSongFavorites(batch)
            }
        }
    }

    val sortOption = settings.playlistTrackSort.takeIf { it in SongSortOption.entries } ?: SongSortOption.DEFAULT
    var playlistSearchQuery by remember(loadKey) { mutableStateOf("") }
    var playlistSearchRevealed by remember(loadKey) { mutableStateOf(false) }
    val searchRevealThresholdPx = with(LocalDensity.current) { 44.dp.toPx() }
    val showPlaylistSearch = !isAlbum && (playlistSearchRevealed || playlistSearchQuery.isNotBlank())
    val sortedTracks = remember(detail?.tracks, sortOption) {
        detail?.tracks.orEmpty().sortedByOption(sortOption)
    }
    val mergedAlbumTracks = remember(isAlbum, sortedTracks, catalogAlbumDetail, addedToLibraryKeys) {
        val catalog = catalogAlbumDetail
        if (!isAlbum || catalog == null) {
            null
        } else {
            mergeLibraryAndCatalogAlbumTracks(sortedTracks, catalog.tracks).map { item ->
                if (!item.inLibrary && item.track.stableKey in addedToLibraryKeys) {
                    item.copy(inLibrary = true)
                } else {
                    item
                }
            }
        }
    }
    val displayedTracks = remember(sortedTracks, mergedAlbumTracks, playlistSearchQuery, isAlbum) {
        if (isAlbum) {
            mergedAlbumTracks?.map { it.track } ?: sortedTracks
        } else if (playlistSearchQuery.isBlank()) {
            sortedTracks
        } else {
            val terms = playlistSearchQuery.trim().lowercase()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
            sortedTracks.filter { track ->
                val haystack = listOf(track.title, track.album, track.artist)
                    .joinToString(" ")
                    .lowercase()
                terms.all { haystack.contains(it) }
            }
        }
    }
    val missingAlbumLibraryTracks = remember(mergedAlbumTracks) {
        mergedAlbumTracks
            ?.filter { !it.inLibrary && it.track.playableCatalogId != null }
            ?.map { it.track }
            .orEmpty()
    }
    val catalogUnaddedTracks = remember(isAlbum, detail?.isLibrary, sortedTracks, addedToLibraryKeys) {
        if (!isAlbum || detail?.isLibrary != false) emptyList()
        else sortedTracks.filter { it.playableCatalogId != null && it.stableKey !in addedToLibraryKeys }
    }
    LaunchedEffect(isAlbum, detail?.id, detail?.isLibrary, detail?.catalogTrackCount, detail?.isSingle, sortedTracks.size) {
        val currentDetail = detail ?: return@LaunchedEffect
        if (!isAlbum || !currentDetail.isLibrary || sortedTracks.size != 1) return@LaunchedEffect
        if (currentDetail.catalogTrackCount > 0 || currentDetail.isSingle) return@LaunchedEffect
        if (resolvedCatalogTrackCount > 0 || resolvedCatalogIsSingle) return@LaunchedEffect
        val resolved = runUiCatching { repo.resolveCatalogAlbum(currentDetail) }.getOrNull() ?: return@LaunchedEffect
        if (resolved.trackCount > 0) resolvedCatalogTrackCount = resolved.trackCount
        if (resolved.isSingle) resolvedCatalogIsSingle = true
    }
    LaunchedEffect(isAlbum, detail?.id, detail?.catalogId, catalogAlbumDetail?.id) {
        if (!isAlbum) return@LaunchedEffect
        val target = catalogAlbumDetail ?: detail ?: return@LaunchedEffect
        val fetched = runUiCatching { repo.loadAlbumPopularTracks(target) }.getOrNull() ?: return@LaunchedEffect
        if (!fetched.isEmpty) popularTracks = fetched
    }
    val isCompleteSingleLibraryAlbum = remember(
        isAlbum,
        detail,
        sortedTracks.size,
        resolvedCatalogTrackCount,
        resolvedCatalogIsSingle,
    ) {
        val currentDetail = detail
        if (!isAlbum || currentDetail == null || !currentDetail.isLibrary) {
            false
        } else {
            currentDetail.copy(
                catalogTrackCount = currentDetail.catalogTrackCount.takeIf { it > 0 } ?: resolvedCatalogTrackCount,
                isSingle = currentDetail.isSingle || resolvedCatalogIsSingle,
            ).isCompleteSingleTrackAlbum(sortedTracks.size)
        }
    }
    val displayedTrackKeys = remember(displayedTracks) {
        stableOccurrenceKeys(displayedTracks) { it.stableKey }
    }
    val uniqueTracks = remember(sortedTracks, mergedAlbumTracks) {
        (mergedAlbumTracks?.map { it.track } ?: sortedTracks).distinctBy { it.stableKey }
    }
    val downloadCounts = remember(uniqueTracks, offlineByKey, active) {
        collectionDownloads(uniqueTracks, offlineByKey, active)
    }
    val downloadedCount = downloadCounts.saved
    val inProgressCount = downloadCounts.inProgress
    val allDownloaded = downloadCounts.allFull
    val licenseFixRunning = LocalLicenseProgress.current != null
    val pendingLicenseFixCount = remember(uniqueTracks, offline, signedIn, isAlbum) {
        if (isAlbum || !signedIn) 0 else downloads.pendingLicenseCount(uniqueTracks)
    }

    val quickCoverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val pl = editablePlaylist ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val saved = repo.playlistOverrides.saveCoverFromUri(pl.id, uri)
                if (saved != null) {
                    AppNoticeBus.show(strings.customCoverUpdatedNotice)
                    onPlaylistMutated()
                    refreshTick++
                }
            }
        }
    }

    val headerItemsCount = (if (isAlbum) 1 else 2) +
        (if (syncError != null) 1 else 0) +
        (if (mergedAlbumTracks != null) 1 else 0)

    val playingTrack = playing?.track
    val playingIndex = remember(sortedTracks, playingTrack) {
        if (playingTrack == null) -1 else sortedTracks.indexOfFirst { it.matches(playingTrack) }
    }

    // Only position on entry or an explicit navigation request, never on a song change.
    LaunchedEffect(loadKey, focusTrackKey, sortedTracks.isNotEmpty()) {
        if (sortedTracks.isEmpty()) return@LaunchedEffect
        if (focusTrackKey != null) {
            val index = sortedTracks.indexOfFirst { it.stableKey == focusTrackKey }
            if (index >= 0) listState.scrollToItem(index + headerItemsCount)
        } else if (!positioned) {
            val mode = if (isAlbum) PlaylistStart.PLAYING else settings.playlistStart
            val saved = if (mode == PlaylistStart.LAST_POSITION) prefs.playlistPosition(loadKey) else null
            val (index, offset) = playlistStartPosition(mode, sortedTracks, headerItemsCount, playingTrack, saved)
            listState.scrollToItem(index, offset)
        }
        positioned = true
    }

    LaunchedEffect(highlightedTrackKey) {
        if (highlightedTrackKey != null) {
            delay(2600)
            highlightedTrackKey = null
        }
    }

    LaunchedEffect(jumpRequest) {
        val key = jumpRequest ?: return@LaunchedEffect
        jumpJob?.cancel()
        activeJumpCount++
        topBarVisible.value = true
        try {
            val index = displayedTracks.indexOfFirst { it.stableKey == key }
            if (index >= 0) {
                listState.softGlideToItem(index + headerItemsCount, density)
                highlightedTrackKey = key
            }
        } finally {
            activeJumpCount = (activeJumpCount - 1).coerceAtLeast(0)
            jumpRequest = null
        }
    }

    // Persist settled positions only. Search results and sync error banners shift row indices.
    val currentHeaders by rememberUpdatedState(headerItemsCount)
    if (!isAlbum && positioned && playlistSearchQuery.isBlank() && sortedTracks.isNotEmpty()) {
        LaunchedEffect(listState, sortedTracks) {
            snapshotFlow {
                val headers = currentHeaders
                if (listState.isScrollInProgress ||
                    listState.layoutInfo.totalItemsCount != sortedTracks.size + headers
                ) {
                    null
                } else {
                    val row = listState.firstVisibleItemIndex - headers
                    PlaylistPosition(row, listState.firstVisibleItemScrollOffset, sortedTracks.getOrNull(row)?.stableKey)
                }
            }.distinctUntilChanged().collect { position ->
                if (position != null) prefs.savePlaylistPosition(loadKey, position)
            }
        }
    }

    LaunchedEffect(loadKey) {
        sync.completions.collect { event ->
            when (event) {
                is SyncCompletion.ReleaseSuccess -> if (event.key == loadKey) {
                    if (pendingRemovalKeys.isEmpty()) {
                        detail = event.detail.withoutRemovedTracks(removedTracks)
                    }
                    lastSyncedAt = event.syncedAt
                    syncError = null
                    error = null
                    loading = false
                }
                is SyncCompletion.Failure -> if (event.key == loadKey) {
                    if (detail == null) {
                        error = friendlyLoadMessage(event.error, "Could not load this release.", strings)
                    } else {
                        showTransientLoadFailure(context, event.error, "Could not load this release.", strings)
                    }
                    loading = false
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(loadKey, refreshTick) {
        val force = refreshTick > 0
        if (detail == null) {
            detail = cached()?.withoutRemovedTracks(removedTracks)
            lastSyncedAt = lastSynced()
        }
        loading = detail == null
        if (force) {
            syncing = true
            syncError = null
        }
        error = null
        runUiCatching { load(force) }
            .onSuccess {
                detail = it.withoutRemovedTracks(removedTracks)
                lastSyncedAt = lastSynced()
                syncError = null
                error = null
            }
            .onFailure { failure ->
                if (detail == null) {
                    error = friendlyLoadMessage(failure, "Could not load this release.", strings)
                } else {
                    syncError = null
                    error = null
                    showTransientLoadFailure(context, failure, "Could not load this release.", strings)
                }
            }
        loading = false
        syncing = false
    }
    BackgroundCacheVerifier(
        intervalMs = MusicRepository.VERIFY_INTERVAL_MS,
        enabled = detail != null && !loading && !isSyncing && pendingRemovalKeys.isEmpty(),
    ) {
        verifySilent()?.let { updated ->
            if (pendingRemovalKeys.isEmpty()) {
                detail = updated.withoutRemovedTracks(removedTracks)
                lastSyncedAt = lastSynced()
            }
        }
    }

    val loadFullAlbumFromAppleMusic: (ReleaseDetail) -> Unit = { target ->
        if (!resolvingAppleMusic) {
            if (!target.isLibrary) {
                val url = repo.albumAppleMusicUrl(target)
                if (!url.isNullOrBlank()) {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: Throwable) {
                        AppNoticeBus.show(strings.albumNotFoundInAppleMusic)
                    }
                } else {
                    AppNoticeBus.show(strings.albumNotFoundInAppleMusic)
                }
            } else {
                resolvingAppleMusic = true
                scope.launch {
                    val fullCatalog = runUiCatching {
                        val catalogAlbum = repo.resolveCatalogAlbum(target) ?: return@runUiCatching null
                        repo.loadAlbum(catalogAlbum.id, library = false, force = false)
                    }.getOrNull()
                    resolvingAppleMusic = false
                    if (fullCatalog != null && fullCatalog.tracks.isNotEmpty()) {
                        catalogAlbumDetail = fullCatalog
                        val merged = mergeLibraryAndCatalogAlbumTracks(sortedTracks, fullCatalog.tracks)
                        val missingCount = merged.count { !it.inLibrary && it.track.stableKey !in addedToLibraryKeys }
                        if (missingCount == 0) {
                            AppNoticeBus.show(strings.allAlbumTracksAlreadyInLibrary)
                        }
                    } else {
                        AppNoticeBus.show(strings.albumNotFoundInAppleMusic)
                    }
                }
            }
        }
    }

    val addSingleTrackToLibrary: (Track) -> Unit = { track ->
        if (!signedIn) {
            onRequireSignIn()
        } else {
            val key = track.stableKey
            if (key !in addingLibraryTrackKeys && key !in addedToLibraryKeys) {
                addingLibraryTrackKeys = addingLibraryTrackKeys + key
                scope.launch {
                    runUiCatching { repo.addSongToLibrary(track) }
                        .onSuccess {
                            addingLibraryTrackKeys = addingLibraryTrackKeys - key
                            addedToLibraryKeys = addedToLibraryKeys + key
                            onPlaylistMutated()
                            AppNoticeBus.show("${strings.addToLibrary}: \"${track.title}\"")
                        }
                        .onFailure { err ->
                            addingLibraryTrackKeys = addingLibraryTrackKeys - key
                            AppNoticeBus.show(err.message ?: strings.somethingWentWrong, long = true)
                        }
                }
            }
        }
    }

    val addAllTracksToLibrary: (List<Track>) -> Unit = { tracksToAdd ->
        if (!signedIn) {
            onRequireSignIn()
        } else if (!addingAllToLibrary && tracksToAdd.isNotEmpty()) {
            addingAllToLibrary = true
            scope.launch {
                runUiCatching { repo.addSongsToLibrary(tracksToAdd) }
                    .onSuccess { addedCount ->
                        addingAllToLibrary = false
                        addedToLibraryKeys = addedToLibraryKeys + tracksToAdd.map { it.stableKey }
                        onPlaylistMutated()
                        AppNoticeBus.show(strings.addedSongsToLibraryNotice(addedCount))
                        if (detail?.isLibrary == true && !isSyncing) {
                            onBackgroundSync()
                        }
                    }
                    .onFailure { err ->
                        addingAllToLibrary = false
                        AppNoticeBus.show(err.message ?: strings.somethingWentWrong, long = true)
                    }
            }
        }
    }

    val openAlbumArtist: (ReleaseDetail) -> Unit = { target ->
        if (!resolvingArtist) {
            resolvingArtist = true
            scope.launch {
                val artists = runUiCatching { repo.resolveArtistsForAlbum(target) }.getOrNull().orEmpty()
                resolvingArtist = false
                when (artists.size) {
                    0 -> AppNoticeBus.show(strings.artistNotFoundNotice)
                    1 -> onOpenArtist(artists.first())
                    else -> artistChoices = artists
                }
            }
        }
    }

    if (showAboutAlbum && detail != null) {
        val releaseForAbout = detail!!
        AboutAlbumSheet(
            detail = releaseForAbout,
            repo = repo,
            downloads = downloads,
            onOpenArtist = if (releaseForAbout.artist.isNotBlank()) {
                { openAlbumArtist(releaseForAbout) }
            } else null,
            onLoadFullTracklist = if (releaseForAbout.isLibrary && catalogAlbumDetail == null && !isCompleteSingleLibraryAlbum) {
                { loadFullAlbumFromAppleMusic(releaseForAbout) }
            } else null,
            onDismiss = { showAboutAlbum = false },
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

    aboutSongTrack?.let { track ->
        val currentSong by playback.currentSong.collectAsStateWithLifecycle()
        val activeQuality = currentSong?.takeIf { it.track.matches(track) }?.quality
        AboutSongSheet(
            track = track,
            repo = repo,
            downloads = downloads,
            activePlaybackQuality = activeQuality,
            onOpenArtist = onOpenArtist,
            onDismiss = { aboutSongTrack = null },
        )
    }

    artworkLookupTrack?.let { track ->
        OfflineArtworkLookupDialog(
            track = track,
            downloads = downloads,
            playback = playback,
            onDismiss = { artworkLookupTrack = null },
            onApplied = { AppNoticeBus.show(strings.artworkUpdated) },
        )
    }

    addToPlaylistTrack?.let { track ->
        AddToPlaylistDialog(
            track = track,
            repo = repo,
            onDismiss = { addToPlaylistTrack = null },
            onFeedback = {
                AppNoticeBus.show(it)
                onPlaylistMutated()
            },
        )
    }

    if (showEditDialog && editablePlaylist != null) {
        val currentTitle = detail?.title ?: editablePlaylist.title
        val currentDesc = detail?.description ?: editablePlaylist.description
        val currentCover = detail?.artworkUrl ?: editablePlaylist.artworkUrl
        val hasCustomCover = overridesState.overrides[editablePlaylist.id]?.coverUri != null
        PlaylistEditorDialog(
            title = strings.editPlaylist,
            initialName = currentTitle,
            initialDescription = currentDesc,
            initialCoverUrl = currentCover,
            hasCustomCover = hasCustomCover,
            confirmLabel = strings.save,
            onDismiss = { showEditDialog = false },
            allowLocalEdit = true,
            onSubmit = { name, desc, pickedCover, clearCover, localOnly ->
                showEditDialog = false
                scope.launch {
                    runUiCatching {
                        repo.editLibraryPlaylist(
                            playlistId = editablePlaylist.id,
                            name = name,
                            description = desc,
                            coverUri = pickedCover,
                            clearCover = clearCover,
                            localOnly = localOnly,
                        )
                    }.onSuccess { res ->
                        AppNoticeBus.show(res.message)
                        onPlaylistMutated()
                        if (localOnly) detail = repo.peekPlaylist(editablePlaylist.id, library = true) ?: detail
                        else refreshTick++
                    }.onFailure { err ->
                        AppNoticeBus.show(err.message ?: strings.somethingWentWrong, long = true)
                    }
                }
            },
        )
    }

    if (showDeleteConfirm && editablePlaylist != null) {
        DeletePlaylistDialog(
            title = detail?.title ?: editablePlaylist.title,
            onDismiss = { showDeleteConfirm = false },
        ) { localOnly ->
            showDeleteConfirm = false
            scope.launch {
                runUiCatching { repo.deleteLibraryPlaylist(editablePlaylist.id, localOnly) }
                    .onSuccess {
                        onPlaylistMutated()
                        onBack()
                    }
                    .onFailure { err -> AppNoticeBus.show(err.message ?: strings.somethingWentWrong, long = true) }
            }
        }
    }

    if (showRemoveDownloadsConfirm && detail != null) {
        val collectionTitle = detail?.title ?: title
        AlertDialog(
            onDismissRequest = { showRemoveDownloadsConfirm = false },
            title = { Text(strings.removeAllDownloadsTitle) },
            text = {
                Text(strings.removeCollectionDownloadsConfirmText(downloadedCount, collectionTitle))
            },
            confirmButton = {
                Button(onClick = {
                    showRemoveDownloadsConfirm = false
                    val removed = downloads.removeAll(sortedTracks)
                    AppNoticeBus.show(strings.removedDownloadsNotice(removed, collectionTitle))
                }) { Text(strings.removeAll) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDownloadsConfirm = false }) { Text(strings.cancel) }
            },
        )
    }

    val listBottomPadding = LocalBottomOverlayPadding.current + 16.dp
    val listTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    var measuredTopBarHeight by remember(loadKey) { mutableStateOf(listTopPadding) }
    val canScroll = remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    val reorderHasChanges = remember(reorderDraft, reorderInitialKeys) {
        reorderDraft.map { it.first } != reorderInitialKeys
    }
    val hasCustomOrderOverride = !isAlbum && detail != null &&
        overridesState.overrides[detail!!.id]?.customTrackOrder != null
    fun enterReorderMode() {
        val base = sortedTracks
        if (isAlbum || base.size <= 1) return
        focusManager.clearFocus()
        playlistSearchQuery = ""
        playlistSearchRevealed = false
        val keys = stableOccurrenceKeys(base) { playlistTrackOrderKey(it) }
        reorderDraft = keys.zip(base)
        reorderInitialKeys = keys
        reorderMode = true
        topBarVisible.value = true
    }
    fun commitReorder() {
        val releaseSnapshot = detail ?: return
        if (reorderSaving) return
        val newOrder = reorderDraft.map { it.second }
        if (newOrder.isEmpty()) {
            reorderMode = false
            return
        }
        reorderSaving = true
        scope.launch {
            runUiCatching {
                if (sortOption != SongSortOption.DEFAULT) {
                    prefs.setPlaylistTrackSort(SongSortOption.DEFAULT)
                }
                repo.reorderPlaylistTracks(
                    playlistId = releaseSnapshot.id,
                    library = releaseSnapshot.isLibrary,
                    orderedTracks = newOrder,
                )
            }.onSuccess { result ->
                detail = releaseSnapshot.copy(tracks = newOrder)
                onPlaylistMutated()
                AppNoticeBus.show(
                    if (result.syncedRemote) strings.playlistOrderSavedCloud else strings.playlistOrderSavedLocal,
                )
                reorderMode = false
                reorderSaving = false
            }.onFailure { err ->
                reorderSaving = false
                AppNoticeBus.show(err.message ?: strings.somethingWentWrong, long = true)
            }
        }
    }
    fun resetCustomTrackOrder() {
        val releaseSnapshot = detail ?: return
        scope.launch {
            runUiCatching {
                repo.clearPlaylistTrackOrderOverride(releaseSnapshot.id, releaseSnapshot.isLibrary)
            }.onSuccess {
                AppNoticeBus.show(strings.playlistOrderResetNotice)
                onPlaylistMutated()
                refreshTick++
            }.onFailure { err ->
                AppNoticeBus.show(err.message ?: strings.somethingWentWrong, long = true)
            }
        }
    }
    BackHandler(enabled = reorderMode && !reorderSaving) {
        reorderMode = false
    }
    LaunchedEffect(listState, loadKey) {
        topBarVisible.value = true
        snapshotFlow { Triple(listState.isScrollInProgress, listState.canScrollBackward, activeJumpCount > 0 || reorderMode) }
            .distinctUntilChanged()
            .collect { (scrolling, canScrollBack, isJumping) ->
                if (isJumping) {
                    topBarVisible.value = true
                } else if (scrolling) {
                    if (showPlaylistSearch) focusManager.clearFocus()
                    if (canScrollBack && topBarVisible.value) {
                        topBarVisible.value = false
                    }
                } else if (!topBarVisible.value) {
                    delay(45L)
                    if (!listState.isScrollInProgress) {
                        topBarVisible.value = true
                    }
                }
            }
    }
    val topBarScrollConnection = remember(loadKey, searchRevealThresholdPx, isAlbum) {
        object : NestedScrollConnection {
            private var pullDistance = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isAlbum) return Offset.Zero
                // Intercept the initial downward overscroll at the top of a playlist to reveal
                // the search bar without simultaneously triggering PullToRefreshBox.
                if (source == NestedScrollSource.UserInput &&
                    !playlistSearchRevealed &&
                    !listState.canScrollBackward &&
                    available.y > 0f
                ) {
                    pullDistance += available.y
                    if (!topBarVisible.value) topBarVisible.value = true
                    if (pullDistance >= searchRevealThresholdPx) {
                        playlistSearchRevealed = true
                        pullDistance = 0f
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (isAlbum) return Offset.Zero
                if (playlistSearchRevealed && playlistSearchQuery.isBlank() &&
                    source == NestedScrollSource.UserInput && consumed.y < -8f
                ) {
                    playlistSearchRevealed = false
                    pullDistance = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pullDistance = 0f
                return Velocity.Zero
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().dismissKeyboardOnTapOutside(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AnimatedVisibility(
                visible = topBarVisible.value,
                enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } +
                    fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            measuredTopBarHeight = maxOf(listTopPadding, with(density) { size.height.toDp() })
                        }
                    }
                    .background(
                        Brush.verticalGradient(
                            0f to MaterialTheme.colorScheme.background,
                            0.72f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                            1f to Color.Transparent,
                        ),
                    ),
            ) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
                title = {
                    if (reorderMode) {
                        Column {
                            Text(
                                text = strings.reorderSongs,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = strings.reorderSongsHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(detail?.title ?: title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    if (reorderMode) {
                        IconButton(
                            onClick = { if (!reorderSaving) reorderMode = false },
                            enabled = !reorderSaving,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                        }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    val strings = LocalStrings.current
                    if (reorderMode) {
                        FilledTonalButton(
                            onClick = { commitReorder() },
                            enabled = !reorderSaving && (reorderHasChanges || sortOption != SongSortOption.DEFAULT),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            if (reorderSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.size(6.dp))
                            Text(strings.save)
                        }
                    } else if (detail != null) {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.sortBy)
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                SongSortOption.entries.forEach { option ->
                                    val activeSort = sortOption == option
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                strings.songSortLabel(option),
                                                fontWeight = if (activeSort) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        trailingIcon = if (activeSort) {
                                            { Icon(Icons.Rounded.Check, contentDescription = strings.selected) }
                                        } else null,
                                        onClick = {
                                            showSortMenu = false
                                            prefs.setPlaylistTrackSort(option)
                                        },
                                    )
                                }
                                if (!isAlbum && sortedTracks.size > 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.reorderSongs) },
                                        leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                                        onClick = {
                                            showSortMenu = false
                                            enterReorderMode()
                                        },
                                    )
                                    if (hasCustomOrderOverride) {
                                        DropdownMenuItem(
                                            text = { Text(strings.resetTrackOrder) },
                                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                            onClick = {
                                                showSortMenu = false
                                                resetCustomTrackOrder()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        TopSyncAction(
                            syncing = isSyncing,
                            onSync = {
                                if (!isSyncing) {
                                    view.performSoftHaptic()
                                    onBackgroundSync()
                                }
                            },
                            contentDescription = strings.syncHome,
                        )
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                if (isAlbum && detail != null) {
                                    val albumRelease = detail!!
                                    DropdownMenuItem(
                                        text = { Text(strings.aboutAlbum) },
                                        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            showAboutAlbum = true
                                        },
                                    )
                                    if (albumRelease.isLibrary) {
                                        if (catalogAlbumDetail == null) {
                                            if (!isCompleteSingleLibraryAlbum) {
                                                DropdownMenuItem(
                                                    text = { Text(strings.loadAlbumFromAppleMusic) },
                                                    leadingIcon = {
                                                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null)
                                                    },
                                                    enabled = !resolvingAppleMusic,
                                                    onClick = {
                                                        showMenu = false
                                                        loadFullAlbumFromAppleMusic(albumRelease)
                                                    },
                                                )
                                            }
                                        } else {
                                            if (missingAlbumLibraryTracks.isNotEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text(strings.addAllToLibraryWithCount(missingAlbumLibraryTracks.size)) },
                                                    leadingIcon = {
                                                        Icon(Icons.Rounded.LibraryAdd, contentDescription = null)
                                                    },
                                                    enabled = !addingAllToLibrary,
                                                    onClick = {
                                                        showMenu = false
                                                        addAllTracksToLibrary(missingAlbumLibraryTracks)
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(strings.showLibraryTracksOnly) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Close, contentDescription = null)
                                                },
                                                onClick = {
                                                    showMenu = false
                                                    catalogAlbumDetail = null
                                                },
                                            )
                                        }
                                    } else {
                                        if (catalogUnaddedTracks.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text(strings.addAllToLibraryWithCount(catalogUnaddedTracks.size)) },
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.LibraryAdd, contentDescription = null)
                                                },
                                                enabled = !addingAllToLibrary,
                                                onClick = {
                                                    showMenu = false
                                                    addAllTracksToLibrary(catalogUnaddedTracks)
                                                },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(strings.openOnAppleMusicWeb) },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                                            },
                                            enabled = !resolvingAppleMusic,
                                            onClick = {
                                                showMenu = false
                                                loadFullAlbumFromAppleMusic(albumRelease)
                                            },
                                        )
                                    }
                                }
                                if (!isAlbum && sortedTracks.size > 1) {
                                    DropdownMenuItem(
                                        text = { Text(strings.reorderSongs) },
                                        leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            enterReorderMode()
                                        },
                                    )
                                    if (hasCustomOrderOverride) {
                                        DropdownMenuItem(
                                            text = { Text(strings.resetTrackOrder) },
                                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                            onClick = {
                                                showMenu = false
                                                resetCustomTrackOrder()
                                            },
                                        )
                                    }
                                }
                                if (!isAlbum && pendingLicenseFixCount > 0) {
                                    DropdownMenuItem(
                                        text = { Text(strings.checkOfflineLicensesWithCount(pendingLicenseFixCount)) },
                                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                        enabled = !licenseFixRunning && sortedTracks.isNotEmpty(),
                                        onClick = {
                                            showMenu = false
                                            checkLicenses { sortedTracks }
                                        },
                                    )
                                }
                                if (!allDownloaded) {
                                    DropdownMenuItem(
                                        text = { Text(if (isAlbum) strings.downloadAlbum else strings.downloadPlaylist) },
                                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                        enabled = uniqueTracks.isNotEmpty(),
                                        onClick = {
                                            showMenu = false
                                            val queued = downloads.enqueueAll(uniqueTracks)
                                            AppNoticeBus.show(
                                                if (queued > 0) {
                                                    strings.queuedSongsNotice(queued)
                                                } else {
                                                    strings.allSongsAlreadyDownloadedNotice
                                                },
                                            )
                                        },
                                    )
                                }
                                if (editablePlaylist != null) {
                                    DropdownMenuItem(
                                        text = { Text(strings.editPlaylist) },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            showEditDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.changeCover) },
                                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            quickCoverPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                            )
                                        },
                                    )
                                    RemoveDownloadMenuItem(
                                        text = strings.deletePlaylist,
                                        showDividerAbove = true,
                                        onClick = {
                                            showMenu = false
                                            showDeleteConfirm = true
                                        },
                                    )
                                }
                                if (downloadedCount > 0) {
                                    val removeLabel = if (allDownloaded) {
                                        strings.removeAllDownloads
                                    } else {
                                        "${strings.removeAllDownloads} ($downloadedCount)"
                                    }
                                    RemoveDownloadMenuItem(
                                        text = removeLabel,
                                        showDividerAbove = (isAlbum && detail != null) || !allDownloaded || editablePlaylist != null,
                                        onClick = {
                                            showMenu = false
                                            showRemoveDownloadsConfirm = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
            }
            }
        },
    ) { padding ->
        val release = detail
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                loading && release == null -> AppLoading(label = strings.loadingTracksLabel, modifier = Modifier.align(Alignment.Center))
                error != null && release == null -> ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                release == null -> Unit
                reorderMode -> PlaylistReorderList(
                    draft = reorderDraft,
                    initialFirstIndex = (listState.firstVisibleItemIndex - headerItemsCount)
                        .coerceIn(0, (reorderDraft.size - 1).coerceAtLeast(0)),
                    offlineByKey = offlineByKey,
                    topPadding = measuredTopBarHeight,
                    bottomPadding = listBottomPadding + padding.calculateBottomPadding(),
                    onMove = { fromIndex, toIndex ->
                        reorderDraft = reorderDraft.moveItem(fromIndex, toIndex)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                else -> HapticPullToRefreshBox(
                    isRefreshing = isSyncing,
                    onRefresh = { if (!isSyncing) onBackgroundSync() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().nestedScroll(topBarScrollConnection),
                        // Keep contentPadding strictly constant when the animated top bar hides or reappears.
                        contentPadding = PaddingValues(
                            top = measuredTopBarHeight,
                            bottom = listBottomPadding + padding.calculateBottomPadding(),
                        ),
                    ) {
                        if (syncError != null) {
                            item(key = "release-sync-error") {
                                TopSyncErrorBanner(error = syncError.orEmpty(), onRetry = { if (!syncing) refreshTick++ })
                            }
                        }
                        if (!isAlbum) {
                            item(key = "playlist-search") {
                                AnimatedVisibility(
                                    visible = showPlaylistSearch,
                                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                                ) {
                                    val style = MaterialTheme.typography.bodyMedium
                                    BasicTextField(
                                        value = playlistSearchQuery,
                                        onValueChange = { playlistSearchQuery = it },
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                        decorationBox = { input ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(Icons.Rounded.Search, null, modifier = Modifier.size(20.dp))
                                                Box(Modifier.weight(1f).padding(end = 8.dp)) {
                                                    if (playlistSearchQuery.isEmpty()) {
                                                        Text(strings.playlistSearchPlaceholder, style = style,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                    input()
                                                }
                                                if (playlistSearchQuery.isNotEmpty()) {
                                                    IconButton(onClick = { playlistSearchQuery = "" }) {
                                                        Icon(Icons.Rounded.Close, contentDescription = strings.clearSearch)
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        item {
                            ReleaseHeader(
                                detail = release,
                                canPlay = displayedTracks.isNotEmpty(),
                                totalUniqueTracks = downloadCounts.total,
                                downloadedCount = downloadCounts.full,
                                inProgressCount = inProgressCount,
                                lastSyncedAt = lastSyncedAt,
                                syncing = isSyncing,
                                syncLabel = releaseSyncTask?.label ?: strings.syncingPlaylistLabel(release.title),
                                syncProgress = releaseSyncTask?.progress,
                                canEditCover = editablePlaylist != null,
                                pendingLicenseFixCount = pendingLicenseFixCount,
                                licenseFixRunning = licenseFixRunning,
                                onFixLicenses = { checkLicenses { sortedTracks } },
                                onEditCover = {
                                    quickCoverPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                onArtistClick = if (isAlbum && release.artist.isNotBlank()) {
                                    { openAlbumArtist(release) }
                                } else null,
                                resolvingArtist = resolvingArtist,
                                onShowInAppleMusic = when {
                                    !isAlbum -> null
                                    release.isLibrary && catalogAlbumDetail == null && !isCompleteSingleLibraryAlbum -> {
                                        { loadFullAlbumFromAppleMusic(release) }
                                    }
                                    !release.isLibrary && catalogUnaddedTracks.isNotEmpty() -> {
                                        { addAllTracksToLibrary(catalogUnaddedTracks) }
                                    }
                                    !release.isLibrary -> {
                                        { loadFullAlbumFromAppleMusic(release) }
                                    }
                                    else -> null
                                },
                                showInAppleMusicLabel = when {
                                    !isAlbum -> ""
                                    release.isLibrary -> strings.loadAlbumFromAppleMusic
                                    catalogUnaddedTracks.isNotEmpty() -> strings.addAllToLibraryWithCount(catalogUnaddedTracks.size)
                                    else -> strings.openOnAppleMusicWeb
                                },
                                showInAppleMusicIcon = when {
                                    release.isLibrary -> Icons.Rounded.LibraryMusic
                                    catalogUnaddedTracks.isNotEmpty() -> Icons.Rounded.LibraryAdd
                                    else -> Icons.AutoMirrored.Rounded.OpenInNew
                                },
                                resolvingAppleMusic = resolvingAppleMusic || addingAllToLibrary,
                                onPlay = {
                                    focusManager.clearFocus()
                                    if (displayedTracks.isNotEmpty()) playback.playQueue(displayedTracks, 0, origin = origin)
                                },
                                onShuffle = {
                                    focusManager.clearFocus()
                                    if (displayedTracks.isNotEmpty()) playback.playQueue(displayedTracks.shuffled(), 0, origin = origin)
                                },
                                onDownloadIconClick = {
                                    focusManager.clearFocus()
                                    if (allDownloaded) {
                                        showRemoveDownloadsConfirm = true
                                    } else {
                                        val queued = downloads.enqueueAll(uniqueTracks)
                                        AppNoticeBus.show(
                                            if (queued > 0) {
                                                strings.queuedSongsNotice(queued)
                                            } else {
                                                strings.allSongsAlreadyDownloadedNotice
                                            },
                                        )
                                    }
                                },
                            )
                        }
                        if (mergedAlbumTracks != null) {
                            item(key = "album-apple-music-banner") {
                                val onDeviceCount = remember(mergedAlbumTracks, offlineByKey, active) {
                                    mergedAlbumTracks.count { computeDownloadState(it.track, offlineByKey, active).isSaved }
                                }
                                val notOnDeviceCount = (mergedAlbumTracks.size - onDeviceCount).coerceAtLeast(0)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.LibraryMusic,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = strings.fullAppleMusicTracklistTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(
                                                onClick = { catalogAlbumDetail = null },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(strings.hide, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        Text(
                                            text = strings.albumDeviceComparisonSummary(
                                                onDevice = onDeviceCount,
                                                notOnDevice = notOnDeviceCount,
                                                notInLibrary = missingAlbumLibraryTracks.size,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (missingAlbumLibraryTracks.isNotEmpty()) {
                                            FilledTonalButton(
                                                onClick = { addAllTracksToLibrary(missingAlbumLibraryTracks) },
                                                enabled = !addingAllToLibrary,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                if (addingAllToLibrary) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.LibraryAdd,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                Spacer(Modifier.size(8.dp))
                                                Text(strings.addAllToLibraryWithCount(missingAlbumLibraryTracks.size))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (displayedTracks.isEmpty()) {
                            item {
                                if (!isAlbum && playlistSearchQuery.isNotBlank() && sortedTracks.isNotEmpty()) {
                                    EmptyState(
                                        icon = Icons.Rounded.Search,
                                        title = strings.noMatchingSongsTitle,
                                        message = strings.noMatchingSongsMessage(playlistSearchQuery.trim()),
                                    )
                                } else {
                                    EmptyState(
                                        icon = Icons.Rounded.Album,
                                        title = strings.noPlayableTracksTitle,
                                        message = strings.noPlayableTracksMessage,
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = displayedTracks,
                            key = { index, _ -> displayedTrackKeys[index] },
                            contentType = { _, _ -> "track" },
                        ) { index, track ->
                            val mergedItem: MergedAlbumTrack? = mergedAlbumTracks?.getOrNull(index)
                            val isCurrent = playingTrack?.matches(track) == true
                            val isHighlighted = highlightedTrackKey == track.stableKey
                            val removalKey = track.libraryId?.takeIf { it.isNotBlank() } ?: track.stableKey
                            val isRemoving = pendingRemovalKeys.contains(removalKey)
                            val dlState = computeDownloadState(track, offlineByKey, active)
                            val isOffline = dlState.isSaved
                            val isInLibrary = mergedItem?.inLibrary ?: (detail?.isLibrary == true || track.stableKey in addedToLibraryKeys)
                            val isAddingToLibrary = track.stableKey in addingLibraryTrackKeys
                            val showNotOnDeviceComparison = mergedItem != null && !isOffline
                            val trackStatusBadge = when {
                                !showNotOnDeviceComparison -> null
                                !isInLibrary -> "${strings.notOnDeviceTag} · ${strings.notInLibraryTag}"
                                else -> strings.notOnDeviceTag
                            }
                            val isPopularTrack = isAlbum && displayedTracks.size > 1 && popularTracks.matches(track)
                            var trackMenuOpen by remember { mutableStateOf(false) }
                            val rowShape = RoundedCornerShape(14.dp)
                            val rowModifier = if (isAlbum) {
                                sortItemAnimationModifier()
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .clip(rowShape)
                                    .background(
                                        when {
                                            isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            isPopularTrack -> MaterialTheme.colorScheme.primaryContainer.copy(
                                                alpha = if (isCurrent) 0.28f else 0.16f,
                                            )
                                            mergedItem != null && !isInLibrary && !isOffline ->
                                                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
                                            else -> Color.Transparent
                                        },
                                    )
                                    .then(
                                        if (isPopularTrack) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = MaterialTheme.colorScheme.primary.copy(
                                                    alpha = if (isCurrent) 0.55f else 0.34f,
                                                ),
                                                shape = rowShape,
                                            )
                                        } else Modifier,
                                    )
                            } else {
                                sortItemAnimationModifier()
                                    .fillMaxWidth()
                                    .background(
                                        when {
                                            isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            mergedItem != null && !isInLibrary && !isOffline ->
                                                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
                                            else -> Color.Transparent
                                        },
                                    )
                            }
                            Row(
                                modifier = rowModifier,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackRow(
                                    track = offlineDisplayTrack(track, offlineByKey),
                                    trailingNumber = if (settings.showPlaylistNumbers) {
                                        track.trackNumber.takeIf { isAlbum && it > 0 } ?: (index + 1)
                                    } else null,
                                    showArtwork = true,
                                    albumLayout = isAlbum,
                                    albumArtist = release.artist,
                                    isPopular = isPopularTrack,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && isTrackPlaying,
                                    isRemoving = isRemoving,
                                    isFavorited = track.stableKey in favoriteKeys,
                                    showFavoriteIndicator = true,
                                    showInlineDownloadButton = !isAlbum,
                                    statusBadge = trackStatusBadge,
                                    muted = mergedItem != null && !isInLibrary && !isOffline,
                                    onClick = { playback.playQueue(displayedTracks, index, origin = origin) },
                                    downloadState = dlState,
                                    downloadProgress = computeDownloadProgress(track, active),
                                    downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                                    onDownload = {
                                        handleTrackDownload(track, downloads, offline, active, strings) {
                                            AppNoticeBus.show(it, long = true)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).padding(start = if (isAlbum) 0.dp else 4.dp),
                                )
                                val showAddToLibraryAction = !isRemoving && mergedItem != null && !isInLibrary && track.playableCatalogId != null
                                val showVerticalAlbumDownload = isAlbum && !isRemoving && !isOffline
                                if (isAlbum && (showAddToLibraryAction || showVerticalAlbumDownload)) {
                                    val regionBlocked = track.regionUnavailable && !dlState.isSaved
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    ) {
                                        if (showAddToLibraryAction) {
                                            IconButton(
                                                onClick = {
                                                    view.performSoftHaptic()
                                                    addSingleTrackToLibrary(track)
                                                },
                                                enabled = !isAddingToLibrary,
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                if (isAddingToLibrary) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(15.dp),
                                                        strokeWidth = 2.dp,
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.LibraryAdd,
                                                        contentDescription = strings.addToLibrary,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (showVerticalAlbumDownload) {
                                            TrackDownloadButton(
                                                state = dlState,
                                                onClick = {
                                                    if (regionBlocked) {
                                                        AppNoticeBus.show(strings.notAvailableInRegion)
                                                    } else {
                                                        handleTrackDownload(track, downloads, offline, active, strings) {
                                                            AppNoticeBus.show(it, long = true)
                                                        }
                                                    }
                                                },
                                                progress = computeDownloadProgress(track, active),
                                                showDownloadedIcon = false,
                                                buttonSize = 30.dp,
                                            )
                                        }
                                    }
                                } else if (showAddToLibraryAction) {
                                    IconButton(
                                        onClick = {
                                            view.performSoftHaptic()
                                            addSingleTrackToLibrary(track)
                                        },
                                        enabled = !isAddingToLibrary,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        if (isAddingToLibrary) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.LibraryAdd,
                                                contentDescription = strings.addToLibrary,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                                if (!isRemoving) Box {
                                    IconButton(
                                        onClick = {
                                            trackMenuOpen = true
                                            if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(track)) }
                                        },
                                        modifier = Modifier.size(if (isAlbum) 34.dp else 38.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.MoreVert,
                                            contentDescription = "Track options",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    if (trackMenuOpen) {
                                        DropdownMenu(
                                            expanded = true,
                                            onDismissRequest = { trackMenuOpen = false },
                                        ) {
                                            val strings = LocalStrings.current
                                            FavoriteMenuItem(
                                                isFavorited = track.stableKey in favoriteKeys,
                                                onClick = {
                                                    trackMenuOpen = false
                                                    toggleFavorite(track)
                                                },
                                            )
                                            if (dlState == TrackDownloadState.NONE ||
                                                dlState == TrackDownloadState.FAILED ||
                                                dlState == TrackDownloadState.OFFLINE_PREVIEW
                                            ) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            when (dlState) {
                                                                TrackDownloadState.FAILED -> strings.retryDownload
                                                                else -> strings.downloadSongAndLyrics
                                                            },
                                                        )
                                                    },
                                                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                                    onClick = {
                                                        trackMenuOpen = false
                                                        handleTrackDownload(track, downloads, offline, active, strings) {
                                                            AppNoticeBus.show(it, long = true)
                                                        }
                                                    },
                                                )
                                            }
                                            if (dlState == TrackDownloadState.NEEDS_CONNECTION) {
                                                FixLicenseMenuItem(
                                                    onClick = {
                                                        trackMenuOpen = false
                                                        checkLicenses { listOf(track) }
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(strings.addToPlaylist) },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                                                onClick = {
                                                    trackMenuOpen = false
                                                    if (!signedIn) onRequireSignIn() else addToPlaylistTrack = track
                                                },
                                            )
                                            if (!isInLibrary || !isAlbum) {
                                                DropdownMenuItem(
                                                    text = { Text(strings.addToLibrary) },
                                                    leadingIcon = { Icon(Icons.Rounded.LibraryAdd, contentDescription = null) },
                                                    onClick = {
                                                        trackMenuOpen = false
                                                        addSingleTrackToLibrary(track)
                                                    },
                                                )
                                            }
                                            if (isOffline) {
                                                ArtworkLookupMenuItem(
                                                    onClick = {
                                                        trackMenuOpen = false
                                                        artworkLookupTrack = track
                                                    },
                                                )
                                            }
                                            DropdownMenuItem(
                                                text = { Text(strings.aboutSong) },
                                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                                onClick = {
                                                    trackMenuOpen = false
                                                    aboutSongTrack = track
                                                },
                                            )
                                            if (editablePlaylist != null) {
                                                val removeColor = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(vertical = 4.dp),
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(strings.removeFromPlaylist, color = removeColor) },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Rounded.RemoveCircleOutline,
                                                            contentDescription = null,
                                                            tint = removeColor,
                                                        )
                                                    },
                                                    onClick = {
                                                        trackMenuOpen = false
                                                        val playlist = editablePlaylist
                                                        if (pendingRemovalKeys.contains(removalKey)) return@DropdownMenuItem
                                                        pendingRemovalKeys = pendingRemovalKeys + removalKey
                                                        scope.launch {
                                                            runUiCatching { repo.removeTrackFromLibraryPlaylist(playlist.id, track) }
                                                                .onSuccess {
                                                                    val updatedRemoved = removedTracks + track
                                                                    removedTracks = updatedRemoved
                                                                    detail = detail?.withoutRemovedTracks(updatedRemoved)
                                                                    pendingRemovalKeys = pendingRemovalKeys - removalKey
                                                                    AppNoticeBus.show("${strings.removeFromPlaylist}: \"${track.title}\"")
                                                                    onPlaylistMutated()
                                                                }
                                                                .onFailure { err ->
                                                                    pendingRemovalKeys = pendingRemovalKeys - removalKey
                                                                    AppNoticeBus.show(friendlyLoadMessage(err, strings.removeFromPlaylistFailed, strings), long = true)
                                                                }
                                                        }
                                                    },
                                                )
                                            }
                                            if (isOffline) {
                                                RemoveDownloadMenuItem(
                                                    text = strings.removeDownload,
                                                    onClick = {
                                                        trackMenuOpen = false
                                                        downloads.remove(track)
                                                        AppNoticeBus.show("${strings.removeDownload}: \"${track.title}\"")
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
            }
            if (!isAlbum && !reorderMode && release != null) {
                fun runListJump(block: suspend () -> Unit) {
                    focusManager.clearFocus()
                    jumpRequest = null
                    jumpJob?.cancel()
                    jumpJob = scope.launch {
                        activeJumpCount++
                        topBarVisible.value = true
                        try {
                            block()
                        } finally {
                            activeJumpCount = (activeJumpCount - 1).coerceAtLeast(0)
                        }
                    }
                }
                ListJumpOverlay(
                    canScroll = canScroll,
                    topBarVisible = topBarVisible,
                    onJumpTop = { runListJump { listState.softGlideToTop(density) } },
                    canJumpToPlaying = playingIndex >= 0,
                    onJumpPlaying = {
                        val target = sortedTracks.getOrNull(playingIndex) ?: return@ListJumpOverlay
                        focusManager.clearFocus()
                        jumpJob?.cancel()
                        if (displayedTracks.none { it.stableKey == target.stableKey }) {
                            playlistSearchQuery = ""
                            playlistSearchRevealed = false
                        }
                        jumpRequest = target.stableKey
                    },
                    onJumpBottom = { runListJump { listState.softGlideToBottom(density) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = LocalBottomOverlayPadding.current),
                )
            }
        }
    }
}

@Composable
private fun PlaylistReorderList(
    draft: List<Pair<String, Track>>,
    initialFirstIndex: Int,
    offlineByKey: Map<String, com.sonora.music.core.OfflineTrack>,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val reorderListState = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstIndex)
    val currentDraft by rememberUpdatedState(draft)
    val currentOnMove by rememberUpdatedState(onMove)

    var draggedKey by remember { mutableStateOf<String?>(null) }
    var draggedOffsetY by remember { mutableFloatStateOf(0f) }

    fun performAnchoredMove(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex || fromIndex !in currentDraft.indices || toIndex !in currentDraft.indices) return
        val firstIdx = reorderListState.firstVisibleItemIndex
        val firstOff = reorderListState.firstVisibleItemScrollOffset
        currentOnMove(fromIndex, toIndex)
        if (fromIndex == firstIdx || toIndex == firstIdx) {
            reorderListState.requestScrollToItem(firstIdx, firstOff)
        }
    }

    fun checkAndSwapIfCrossed() {
        val activeKey = draggedKey ?: return
        val visible = reorderListState.layoutInfo.visibleItemsInfo
        val draggedInfo = visible.firstOrNull { it.key == activeKey } ?: return
        val currentIndex = currentDraft.indexOfFirst { it.first == activeKey }
        if (currentIndex < 0) return
        val draggedCenterY = draggedInfo.offset + draggedInfo.size / 2f + draggedOffsetY

        if (draggedOffsetY > 0f && currentIndex < currentDraft.lastIndex) {
            val nextKey = currentDraft[currentIndex + 1].first
            val nextInfo = visible.firstOrNull { it.key == nextKey }
            if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
                val delta = (nextInfo.offset - draggedInfo.offset).toFloat()
                performAnchoredMove(currentIndex, currentIndex + 1)
                draggedOffsetY -= delta
                view.performSoftHaptic()
            }
        } else if (draggedOffsetY < 0f && currentIndex > 0) {
            val prevKey = currentDraft[currentIndex - 1].first
            val prevInfo = visible.firstOrNull { it.key == prevKey }
            if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
                val delta = (prevInfo.offset - draggedInfo.offset).toFloat()
                performAnchoredMove(currentIndex, currentIndex - 1)
                draggedOffsetY -= delta
                view.performSoftHaptic()
            }
        }
    }

    // Smooth auto-scroll when dragging a song near the top or bottom edge of the viewport.
    LaunchedEffect(draggedKey) {
        val activeKey = draggedKey ?: return@LaunchedEffect
        val edgeZonePx = with(density) { 88.dp.toPx() }
        val maxSpeedPxPerSec = with(density) { 560.dp.toPx() }
        var lastFrameMs = -1L
        while (draggedKey == activeKey) {
            var scrollStep = 0f
            withFrameMillis { frameMs ->
                val dtSec = if (lastFrameMs < 0L) 0f else ((frameMs - lastFrameMs).coerceIn(0L, 64L) / 1000f)
                lastFrameMs = frameMs
                val info = reorderListState.layoutInfo
                val draggedInfo = info.visibleItemsInfo.firstOrNull { it.key == activeKey }
                if (draggedInfo != null && dtSec > 0f) {
                    val visualCenter = draggedInfo.offset + draggedInfo.size / 2f + draggedOffsetY
                    val contentEnd = (info.viewportEndOffset - info.afterContentPadding).toFloat()
                    scrollStep = when {
                        visualCenter < edgeZonePx && reorderListState.canScrollBackward -> {
                            val factor = ((edgeZonePx - visualCenter) / edgeZonePx).coerceIn(0f, 1f)
                            -maxSpeedPxPerSec * factor * dtSec
                        }
                        visualCenter > contentEnd - edgeZonePx && reorderListState.canScrollForward -> {
                            val factor = ((visualCenter - (contentEnd - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                            maxSpeedPxPerSec * factor * dtSec
                        }
                        else -> 0f
                    }
                }
            }
            if (scrollStep != 0f) {
                val consumed = reorderListState.scrollBy(scrollStep)
                if (consumed != 0f) {
                    checkAndSwapIfCrossed()
                }
            }
        }
    }

    LazyColumn(
        state = reorderListState,
        modifier = modifier,
        contentPadding = PaddingValues(
            top = topPadding + 4.dp,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(
            items = draft,
            key = { _, pair -> pair.first },
            contentType = { _, _ -> "reorder-track" },
        ) { index, (itemKey, rawTrack) ->
            val track = offlineDisplayTrack(rawTrack, offlineByKey)
            val isDragged = draggedKey == itemKey
            val shape = RoundedCornerShape(14.dp)
            Surface(
                shape = shape,
                color = if (isDragged) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                border = if (isDragged) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)) else null,
                shadowElevation = if (isDragged) 10.dp else 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 1.dp)
                    .zIndex(if (isDragged) 2f else 0f)
                    .then(
                        if (!isDragged) {
                            Modifier.animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = tween(170, easing = FastOutSlowInEasing),
                            )
                        } else Modifier,
                    )
                    .graphicsLayer {
                        translationY = if (isDragged) draggedOffsetY else 0f
                        val scale = if (isDragged) 1.02f else 1f
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = (index + 1).toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isDragged) FontWeight.Bold else FontWeight.Medium,
                        color = if (isDragged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.size(width = 28.dp, height = 20.dp),
                    )
                    Artwork(
                        url = track.artworkUrl,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        sizePx = 200,
                        shape = RoundedCornerShape(10.dp),
                        iconSize = 20.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isDragged) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (track.artist.isNotBlank()) {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    view.performSoftHaptic()
                                    performAnchoredMove(index, index - 1)
                                }
                            },
                            enabled = index > 0 && draggedKey == null,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Move up",
                                tint = if (index > 0 && draggedKey == null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (index < draft.lastIndex) {
                                    view.performSoftHaptic()
                                    performAnchoredMove(index, index + 1)
                                }
                            },
                            enabled = index < draft.lastIndex && draggedKey == null,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Move down",
                                tint = if (index < draft.lastIndex && draggedKey == null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .pointerInput(itemKey) {
                                    detectDragGestures(
                                        onDragStart = {
                                            view.performSoftHaptic()
                                            draggedKey = itemKey
                                            draggedOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            if (draggedKey == itemKey) {
                                                draggedOffsetY += dragAmount.y
                                                checkAndSwapIfCrossed()
                                            }
                                        },
                                        onDragEnd = {
                                            if (draggedKey == itemKey) {
                                                draggedKey = null
                                                draggedOffsetY = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            if (draggedKey == itemKey) {
                                                draggedKey = null
                                                draggedOffsetY = 0f
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (isDragged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseHeader(
    detail: ReleaseDetail,
    canPlay: Boolean = detail.tracks.isNotEmpty(),
    totalUniqueTracks: Int = detail.tracks.size,
    downloadedCount: Int = 0,
    inProgressCount: Int = 0,
    lastSyncedAt: Long? = null,
    syncing: Boolean = false,
    syncLabel: String = "",
    syncProgress: Float? = null,
    canEditCover: Boolean = false,
    pendingLicenseFixCount: Int = 0,
    licenseFixRunning: Boolean = false,
    onFixLicenses: () -> Unit = {},
    onEditCover: () -> Unit = {},
    onArtistClick: (() -> Unit)? = null,
    resolvingArtist: Boolean = false,
    onShowInAppleMusic: (() -> Unit)? = null,
    showInAppleMusicLabel: String = "",
    showInAppleMusicIcon: ImageVector = Icons.AutoMirrored.Rounded.OpenInNew,
    resolvingAppleMusic: Boolean = false,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onDownloadIconClick: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val view = LocalView.current
    val allDownloaded = totalUniqueTracks > 0 && downloadedCount >= totalUniqueTracks
    val remaining = (totalUniqueTracks - downloadedCount - inProgressCount).coerceAtLeast(0)
    val lastSyncedLabel = remember(lastSyncedAt, strings.languageCode) {
        strings.formatLastSynced(lastSyncedAt)
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SyncProgressStrip(
            visible = syncing,
            label = syncLabel,
            progress = syncProgress,
            modifier = Modifier.padding(horizontal = 0.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = detail.artworkUrl ?: detail.tracks.firstNotNullOfOrNull { it.artworkUrl },
                contentDescription = detail.title,
                modifier = Modifier
                    .size(120.dp)
                    .then(if (canEditCover) Modifier.clickable(onClick = onEditCover) else Modifier),
                shape = RoundedCornerShape(24.dp),
                sizePx = 500,
                icon = Icons.Rounded.Album,
                iconSize = 36.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = detail.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (totalUniqueTracks > 0) {
                        when {
                            inProgressCount > 0 && remaining == 0 -> Box(
                                modifier = Modifier.size(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                            allDownloaded -> Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onDownloadIconClick),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = strings.removeAllDownloads,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            else -> Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onDownloadIconClick),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = strings.download,
                                    tint = if (downloadedCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                if (detail.artist.isNotBlank()) {
                    if (onArtistClick != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = !resolvingArtist, onClick = onArtistClick)
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = detail.artist,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (resolvingArtist) {
                                Spacer(Modifier.size(4.dp))
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = strings.goToArtist,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            detail.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val meta = buildList {
                    if (detail.trackCount > 0) add(strings.trackCountText(detail.trackCount))
                    if (detail.genre.isNotBlank()) add(detail.genre)
                    if (detail.releaseDate.length >= 4) add(detail.releaseDate.take(4))
                    if (inProgressCount > 0) add(strings.downloadingProgressText(downloadedCount, totalUniqueTracks))
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!lastSyncedLabel.isNullOrBlank()) {
                    Text(
                        text = lastSyncedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
                if (pendingLicenseFixCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = strings.licenseFixNeededLabel(pendingLicenseFixCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            onClick = onFixLicenses,
                            enabled = !licenseFixRunning,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (licenseFixRunning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = strings.checkOfflineLicensesWithCount(pendingLicenseFixCount),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (inProgressCount > 0 && totalUniqueTracks > 0) {
            LinearProgressIndicator(
                progress = { (downloadedCount.toFloat() / totalUniqueTracks).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (detail.description.isNotBlank()) {
            Text(
                text = detail.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    view.performSoftHaptic()
                    onPlay()
                },
                enabled = canPlay,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(6.dp))
                Text(strings.play)
            }
            FilledTonalButton(onClick = onShuffle, enabled = canPlay, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(6.dp))
                Text(strings.shuffle)
            }
        }
        if (onShowInAppleMusic != null && showInAppleMusicLabel.isNotBlank()) {
            OutlinedButton(
                onClick = onShowInAppleMusic,
                enabled = !resolvingAppleMusic,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (resolvingAppleMusic) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = showInAppleMusicIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.size(8.dp))
                Text(showInAppleMusicLabel)
            }
        }
    }
}

fun handleTrackDownload(
    track: Track,
    downloads: DownloadRepository,
    offline: List<com.sonora.music.core.OfflineTrack>,
    active: Map<String, com.sonora.music.download.DownloadProgress>,
    strings: SonoraStrings = EnglishStrings,
    onFeedback: ((String) -> Unit)? = null,
) {
    if (track.regionUnavailable) {
        onFeedback?.invoke(strings.notAvailableInRegion)
        return
    }
    val state = computeDownloadState(track, offline, active)
    when (state) {
        TrackDownloadState.NONE -> downloads.enqueue(track)
        TrackDownloadState.FAILED -> {
            val failure = active.progressFor(track)
            val reason = when {
                failure?.connectionFailed == true -> strings.noInternet
                failure?.licenseFailed == true -> strings.offlineLicenseDownloadFailed
                else -> failure?.message?.trim().orEmpty()
            }
            downloads.retry(track)
            onFeedback?.invoke(strings.retryingDownloadToast(reason))
        }
        TrackDownloadState.OFFLINE_PREVIEW -> {
            downloads.enqueue(track)
            onFeedback?.invoke(strings.downloadingFullTrackToast)
        }
        else -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartsScreen(
    type: String,
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    signedIn: Boolean,
    onRequireSignIn: () -> Unit,
    focusTrackKey: String? = null,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val title = when (type) {
        "songs" -> strings.topSongs
        "albums" -> strings.topAlbums
        else -> strings.topPlaylists
    }
    var data by remember(type) { mutableStateOf<ChartsData?>(null) }
    var loading by remember(type) { mutableStateOf(true) }
    var error by remember(type) { mutableStateOf<String?>(null) }
    var syncing by remember(type) { mutableStateOf(false) }
    var syncError by remember(type) { mutableStateOf<String?>(null) }
    var refreshTick by remember(type) { mutableIntStateOf(0) }
    var artworkLookupTrack by remember { mutableStateOf<Track?>(null) }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val active by downloads.active.collectAsStateWithLifecycle()
    val checkLicenses = rememberLicenseCheck(downloads, signedIn, onRequireSignIn)
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val scope = rememberCoroutineScope()
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggle(repo, signedIn, onRequireSignIn)

    LaunchedEffect(data?.songs, signedIn) {
        val songs = data?.songs.orEmpty()
        if (signedIn && songs.isNotEmpty()) {
            repo.refreshSongFavorites(songs.take(50))
        }
    }

    LaunchedEffect(focusTrackKey, data?.songs?.size) {
        val key = focusTrackKey ?: return@LaunchedEffect
        val songs = data?.songs ?: return@LaunchedEffect
        val idx = songs.indexOfFirst { it.stableKey == key }
        if (idx >= 0) listState.softGlideToItem(idx, density)
    }

    LaunchedEffect(type, refreshTick) {
        val force = refreshTick > 0
        if (data == null) data = repo.peekCharts(type)
        loading = data == null
        if (force) {
            syncing = true
            syncError = null
        }
        error = null
        runUiCatching { repo.loadCharts(type, force = force) }
            .onSuccess { data = it; syncError = null; error = null }
            .onFailure { failure ->
                if (data == null) {
                    error = friendlyLoadMessage(failure, "Could not load charts.", strings)
                } else {
                    syncError = null
                    error = null
                    showTransientLoadFailure(context, failure, "Could not load charts.", strings)
                }
            }
        loading = false
        syncing = false
    }
    PeriodicSync(MusicRepository.SYNC_INTERVAL_MS, enabled = data != null) {
        refreshTick++
    }

    val listBottomPadding = LocalBottomOverlayPadding.current + 16.dp

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Apple Music · ${storefrontName(repo.activeStorefront())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back) }
                },
                actions = {
                    TopSyncAction(
                        syncing = syncing,
                        onSync = { if (!syncing) refreshTick++ },
                        contentDescription = "Sync chart",
                    )
                },
            )
        },
    ) { padding ->
        val charts = data
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && charts == null -> AppLoading(label = strings.loadingChartLabel, modifier = Modifier.align(Alignment.Center))
                error != null && charts == null -> ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                charts == null -> Unit
                else -> HapticPullToRefreshBox(
                    isRefreshing = syncing,
                    onRefresh = { if (!syncing) refreshTick++ },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                    ) {
                        if (syncError != null) {
                            item(key = "charts-sync-error") {
                                TopSyncErrorBanner(error = syncError.orEmpty(), onRetry = { if (!syncing) refreshTick++ })
                            }
                        }
                        when (type) {
                            "songs" -> itemsIndexed(
                                charts.songs,
                                key = { index, t -> "${t.stableKey}-$index" },
                                contentType = { _, _ -> "track" },
                            ) { index, track ->
                                val isCurrent = activeTrackKey == track.stableKey
                                TrackRow(
                                    track = offlineDisplayTrack(track, offlineByKey),
                                    trailingNumber = index + 1,
                                    showArtwork = true,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && isTrackPlaying,
                                    onClick = { playback.playQueue(charts.songs, index, origin = PlaybackOrigin.ChartsOrigin(type)) },
                                    downloadState = computeDownloadState(track, offlineByKey, active),
                                    downloadProgress = computeDownloadProgress(track, active),
                                    downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                                    onDownload = {
                                        handleTrackDownload(track, downloads, offline, active, strings) {
                                            AppNoticeBus.show(it, long = true)
                                        }
                                    },
                                    onRemoveDownload = { downloads.remove(track) },
                                    onArtworkLookup = { artworkLookupTrack = track },
                                    onFixLicense = { checkLicenses { listOf(track) } },
                                    isFavorited = track.stableKey in favoriteKeys,
                                    onToggleFavorite = { toggleFavorite(track) },
                                    onMenuOpened = { if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(track)) } },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            "albums" -> itemsIndexed(charts.albums, key = { index, a -> "${a.id}-$index" }) { index, album ->
                                SimpleChartRow(
                                    rank = index + 1,
                                    title = album.title,
                                    subtitle = album.artist,
                                    artworkUrl = album.artworkUrl,
                                    onClick = { onOpenAlbum(album) },
                                )
                            }
                            else -> itemsIndexed(charts.playlists, key = { index, p -> "${p.id}-$index" }) { index, playlist ->
                                SimpleChartRow(
                                    rank = index + 1,
                                    title = playlist.title,
                                    subtitle = playlist.curator,
                                    artworkUrl = playlist.artworkUrl,
                                    onClick = { onOpenPlaylist(playlist) },
                                )
                            }
                        }
                        if (charts.songs.isEmpty() && charts.albums.isEmpty() && charts.playlists.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = Icons.Rounded.Album,
                                    title = strings.chartEmptyTitle,
                                    message = strings.chartEmptyMessage,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    artworkLookupTrack?.let { track ->
        OfflineArtworkLookupDialog(
            track = track,
            downloads = downloads,
            playback = playback,
            onDismiss = { artworkLookupTrack = null },
        )
    }
}

@Composable
private fun SimpleChartRow(
    rank: Int,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
        Artwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.size(60.dp),
            sizePx = 200,
            shape = RoundedCornerShape(14.dp),
            icon = Icons.Rounded.Album,
            iconSize = 24.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    artistId: String,
    initialName: String,
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    signedIn: Boolean,
    onRequireSignIn: () -> Unit,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
) {
    var detail by remember(artistId) { mutableStateOf<ArtistDetail?>(null) }
    var loading by remember(artistId) { mutableStateOf(true) }
    var syncing by remember(artistId) { mutableStateOf(false) }
    var error by remember(artistId) { mutableStateOf<String?>(null) }
    var refreshTick by remember(artistId) { mutableIntStateOf(0) }
    var artworkLookupTrack by remember { mutableStateOf<Track?>(null) }
    var showAllTopTracks by remember(artistId) { mutableStateOf(false) }
    var albumsGrid by remember(artistId) { mutableStateOf(false) }
    var bioExpanded by remember(artistId) { mutableStateOf(false) }
    var showAllSongs by remember(artistId) { mutableStateOf(false) }
    var allSongs by remember(artistId) { mutableStateOf<List<Track>>(emptyList()) }
    var allSongsNextOffset by remember(artistId) { mutableIntStateOf(0) }
    var allSongsHasMore by remember(artistId) { mutableStateOf(false) }
    var allSongsLoading by remember(artistId) { mutableStateOf(false) }
    var allSongsLoadingMore by remember(artistId) { mutableStateOf(false) }
    var allSongsError by remember(artistId) { mutableStateOf<String?>(null) }
    var allSongsLoadedOnce by remember(artistId) { mutableStateOf(false) }

    val context = LocalContext.current
    val strings = LocalStrings.current
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val active by downloads.active.collectAsStateWithLifecycle()
    val checkLicenses = rememberLicenseCheck(downloads, signedIn, onRequireSignIn)
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val scope = rememberCoroutineScope()
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggle(repo, signedIn, onRequireSignIn)

    BackHandler(enabled = showAllSongs) { showAllSongs = false }

    fun fetchArtistSongsPage(reset: Boolean) {
        if (reset && allSongsLoading) return
        if (!reset && (allSongsLoadingMore || !allSongsHasMore)) return
        scope.launch {
            if (reset) {
                allSongsLoading = true
                allSongsError = null
            } else {
                allSongsLoadingMore = true
            }
            val offset = if (reset) 0 else allSongsNextOffset
            runUiCatching { repo.loadArtistSongs(artistId, offset = offset, limit = 100) }
                .onSuccess { page ->
                    val merged = if (reset) page.tracks else (allSongs + page.tracks).distinctBy { it.stableKey }
                    allSongs = merged
                    allSongsNextOffset = page.nextOffset
                    allSongsHasMore = page.hasMore
                    allSongsLoadedOnce = true
                    allSongsError = null
                    if (signedIn && page.tracks.isNotEmpty()) {
                        repo.refreshSongFavorites(page.tracks.take(50))
                    }
                }
                .onFailure { err ->
                    val msg = friendlyLoadMessage(err, strings.somethingWentWrong, strings)
                    if (reset && allSongs.isEmpty()) {
                        allSongsError = msg
                    } else {
                        AppNoticeBus.show(msg, long = true)
                    }
                }
            allSongsLoading = false
            allSongsLoadingMore = false
        }
    }

    LaunchedEffect(showAllSongs, artistId) {
        if (showAllSongs && !allSongsLoadedOnce && !allSongsLoading) {
            fetchArtistSongsPage(reset = true)
        }
    }

    LaunchedEffect(detail?.topSongs, signedIn) {
        val songs = detail?.topSongs.orEmpty()
        if (signedIn && songs.isNotEmpty()) {
            repo.refreshSongFavorites(songs.take(50))
        }
    }

    LaunchedEffect(artistId, refreshTick) {
        val force = refreshTick > 0
        if (detail == null) loading = true
        if (force) syncing = true
        error = null
        runUiCatching { repo.loadArtist(artistId) }
            .onSuccess { detail = it; error = null }
            .onFailure { failure ->
                if (detail == null) {
                    error = friendlyLoadMessage(failure, "Could not load this artist.", strings)
                } else {
                    error = null
                    showTransientLoadFailure(context, failure, "Could not load this artist.", strings)
                }
            }
        loading = false
        syncing = false
    }

    val listBottomPadding = LocalBottomOverlayPadding.current + 16.dp
    val artistTitle = detail?.artist?.name ?: initialName

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (showAllSongs) strings.allSongs else artistTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showAllSongs) {
                            Text(
                                text = artistTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (showAllSongs) showAllSongs = false else onBack()
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    TopSyncAction(
                        syncing = if (showAllSongs) allSongsLoading else syncing,
                        onSync = {
                            if (showAllSongs) {
                                if (!allSongsLoading) fetchArtistSongsPage(reset = true)
                            } else if (!syncing) {
                                refreshTick++
                            }
                        },
                        contentDescription = "Sync artist",
                    )
                },
            )
        },
    ) { padding ->
        val info = detail
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = showAllSongs,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val dir = if (targetState) 1 else -1
                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { dir * it / 8 } + fadeIn(tween(180)))
                        .togetherWith(
                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * it / 10 } + fadeOut(tween(140)),
                        )
                },
                label = "artistSubViewTransition",
            ) { viewingAllSongs ->
                if (viewingAllSongs) {
                    when {
                        allSongsLoading && allSongs.isEmpty() -> AppLoading(
                            label = strings.allSongs,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        allSongsError != null && allSongs.isEmpty() -> ErrorState(
                            allSongsError.orEmpty(),
                            onRetry = { fetchArtistSongsPage(reset = true) },
                            modifier = Modifier.align(Alignment.Center),
                        )
                        allSongs.isEmpty() -> EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = strings.artistEmptyTitle,
                            message = strings.artistEmptyMessage,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = listBottomPadding),
                        ) {
                            item(key = "artist-all-songs-actions") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = strings.trackCountText(allSongs.size) + if (allSongsHasMore) "+" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Button(
                                            onClick = { playback.playQueue(allSongs, 0) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(strings.play, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        FilledTonalButton(
                                            onClick = { playback.playQueue(allSongs.shuffled(), 0) },
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(strings.shuffle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                            item(key = "artist-all-songs-spacer") { Spacer(Modifier.height(6.dp)) }
                            itemsIndexed(
                                items = allSongs,
                                key = { index, t -> "all-${t.stableKey}-$index" },
                                contentType = { _, _ -> "track" },
                            ) { index, track ->
                                val isCurrent = activeTrackKey == track.stableKey
                                TrackRow(
                                    track = offlineDisplayTrack(track, offlineByKey),
                                    showArtwork = true,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && isTrackPlaying,
                                    onClick = { playback.playQueue(allSongs, index) },
                                    downloadState = computeDownloadState(track, offlineByKey, active),
                                    downloadProgress = computeDownloadProgress(track, active),
                                    downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                                    onDownload = {
                                        handleTrackDownload(track, downloads, offline, active, strings) {
                                            AppNoticeBus.show(it, long = true)
                                        }
                                    },
                                    onRemoveDownload = { downloads.remove(track) },
                                    onArtworkLookup = { artworkLookupTrack = track },
                                    onFixLicense = { checkLicenses { listOf(track) } },
                                    isFavorited = track.stableKey in favoriteKeys,
                                    onToggleFavorite = { toggleFavorite(track) },
                                    onMenuOpened = { if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(track)) } },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            if (allSongsHasMore) {
                                item(key = "artist-load-more-songs") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        FilledTonalButton(
                                            onClick = { fetchArtistSongsPage(reset = false) },
                                            enabled = !allSongsLoadingMore,
                                        ) {
                                            if (allSongsLoadingMore) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                                Spacer(Modifier.size(8.dp))
                                            }
                                            Text(strings.loadMoreSongs)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    when {
                        loading && info == null -> AppLoading(label = strings.loadingArtistLabel, modifier = Modifier.align(Alignment.Center))
                        error != null && info == null -> ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                        info == null -> Unit
                        else -> HapticPullToRefreshBox(
                            isRefreshing = syncing,
                            onRefresh = { if (!syncing) refreshTick++ },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val initialTopCount = 5
                            val displayedTopSongs = if (showAllTopTracks) info.topSongs else info.topSongs.take(initialTopCount)
                            val hasMoreTopTracks = info.topSongs.size > initialTopCount
                            val metaLine = remember(info.genres, info.origin, info.bornOrFormed) {
                                listOfNotNull(
                                    info.genres.take(2).joinToString(" · ").takeIf { it.isNotBlank() },
                                    info.origin.takeIf { it.isNotBlank() },
                                    info.bornOrFormed.takeIf { it.isNotBlank() },
                                ).joinToString(" · ")
                            }
                            val hasAboutInfo = info.bio.isNotBlank() ||
                                info.genres.isNotEmpty() ||
                                info.origin.isNotBlank() ||
                                info.bornOrFormed.isNotBlank()

                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = listBottomPadding),
                            ) {
                                if (error != null) {
                                    item(key = "artist-sync-error") {
                                        TopSyncErrorBanner(error = error.orEmpty(), onRetry = { if (!syncing) refreshTick++ })
                                    }
                                }
                                item(key = "artist-hero") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Artwork(
                                            url = info.artist.artworkUrl,
                                            contentDescription = info.artist.name,
                                            modifier = Modifier.size(144.dp),
                                            shape = CircleShape,
                                            sizePx = 600,
                                            iconSize = 44.dp,
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = info.artist.name,
                                                style = MaterialTheme.typography.headlineSmall,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                            )
                                            if (metaLine.isNotBlank()) {
                                                Text(
                                                    text = metaLine,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                        ) {
                                            if (info.topSongs.isNotEmpty()) {
                                                Button(
                                                    onClick = { playback.playQueue(info.topSongs, 0) },
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.size(6.dp))
                                                    Text(
                                                        strings.playTopSongs,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            FilledTonalButton(
                                                onClick = { showAllSongs = true },
                                                modifier = if (info.topSongs.isNotEmpty()) Modifier.weight(1f) else Modifier,
                                            ) {
                                                Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.size(6.dp))
                                                Text(
                                                    strings.allSongs,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (info.topSongs.isNotEmpty()) {
                                    item(key = "artist-top-header") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = strings.topSongs,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = { showAllSongs = true }) {
                                                Text(strings.allSongs)
                                            }
                                        }
                                    }
                                    itemsIndexed(
                                        displayedTopSongs,
                                        key = { index, t -> "${t.stableKey}-$index" },
                                        contentType = { _, _ -> "track" },
                                    ) { index, track ->
                                        val isCurrent = activeTrackKey == track.stableKey
                                        TrackRow(
                                            track = offlineDisplayTrack(track, offlineByKey),
                                            trailingNumber = index + 1,
                                            showArtwork = true,
                                            isCurrent = isCurrent,
                                            isPlaying = isCurrent && isTrackPlaying,
                                            onClick = { playback.playQueue(info.topSongs, index) },
                                            downloadState = computeDownloadState(track, offlineByKey, active),
                                            downloadProgress = computeDownloadProgress(track, active),
                                            downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                                            onDownload = {
                                                handleTrackDownload(track, downloads, offline, active, strings) {
                                                    AppNoticeBus.show(it, long = true)
                                                }
                                            },
                                            onRemoveDownload = { downloads.remove(track) },
                                            onArtworkLookup = { artworkLookupTrack = track },
                                            onFixLicense = { checkLicenses { listOf(track) } },
                                            isFavorited = track.stableKey in favoriteKeys,
                                            onToggleFavorite = { toggleFavorite(track) },
                                            onMenuOpened = { if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(track)) } },
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        )
                                    }
                                    if (hasMoreTopTracks) {
                                        item(key = "artist-top-expand") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                OutlinedButton(
                                                    onClick = { showAllTopTracks = !showAllTopTracks },
                                                ) {
                                                    Icon(
                                                        imageVector = if (showAllTopTracks) {
                                                            Icons.Rounded.KeyboardArrowUp
                                                        } else {
                                                            Icons.Rounded.KeyboardArrowDown
                                                        },
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(Modifier.size(6.dp))
                                                    Text(
                                                        if (showAllTopTracks) {
                                                            strings.showLess
                                                        } else {
                                                            strings.showMoreTopTracks(info.topSongs.size)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (info.albums.isNotEmpty()) {
                                    item(key = "artist-albums-header") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = strings.albums,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f),
                                            )
                                            IconButton(onClick = { albumsGrid = !albumsGrid }) {
                                                Icon(
                                                    imageVector = if (albumsGrid) {
                                                        Icons.AutoMirrored.Rounded.ViewList
                                                    } else {
                                                        Icons.Rounded.GridView
                                                    },
                                                    contentDescription = strings.albumsLayoutToggleLabel(albumsGrid),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    if (albumsGrid) {
                                        val albumRows = info.albums.chunked(2)
                                        itemsIndexed(
                                            items = albumRows,
                                            key = { rowIndex, row -> "artist-album-grid-$rowIndex-${row.firstOrNull()?.id}" },
                                        ) { _, row ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                row.forEach { album ->
                                                    ArtistAlbumGridCard(
                                                        album = album,
                                                        onClick = { onOpenAlbum(album) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (row.size < 2) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    } else {
                                        item(key = "artist-albums-row") {
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                itemsIndexed(info.albums, key = { index, album -> "album-${album.id}-$index" }) { _, album ->
                                                    AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                                                }
                                            }
                                        }
                                    }
                                }

                                if (hasAboutInfo) {
                                    item(key = "artist-about-card") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                text = strings.aboutArtistTitle,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 4.dp),
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(24.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    if (info.origin.isNotBlank() || info.bornOrFormed.isNotBlank() || info.genres.isNotEmpty()) {
                                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            if (info.origin.isNotBlank()) {
                                                                ArtistMetaRow(strings.artistOriginLabel, info.origin)
                                                            }
                                                            if (info.bornOrFormed.isNotBlank()) {
                                                                ArtistMetaRow(strings.artistFormedLabel, info.bornOrFormed)
                                                            }
                                                            if (info.genres.isNotEmpty()) {
                                                                ArtistMetaRow(strings.genreLabel, info.genres.joinToString(", "))
                                                            }
                                                        }
                                                    }
                                                    if (info.bio.isNotBlank()) {
                                                        val isLongBio = info.bio.length > 260 || info.bio.count { it == '\n' } >= 4
                                                        Text(
                                                            text = info.bio,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = if (bioExpanded || !isLongBio) Int.MAX_VALUE else 5,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (isLongBio) {
                                                            TextButton(
                                                                onClick = { bioExpanded = !bioExpanded },
                                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                            ) {
                                                                Text(if (bioExpanded) strings.showLess else strings.readMore)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (info.topSongs.isEmpty() && info.albums.isEmpty() && !hasAboutInfo) {
                                    item(key = "artist-empty") {
                                        EmptyState(
                                            icon = Icons.Rounded.Album,
                                            title = strings.artistEmptyTitle,
                                            message = strings.artistEmptyMessage,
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

    artworkLookupTrack?.let { track ->
        OfflineArtworkLookupDialog(
            track = track,
            downloads = downloads,
            playback = playback,
            onDismiss = { artworkLookupTrack = null },
        )
    }
}

@Composable
private fun ArtistAlbumGridCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val subtitle = remember(album.releaseDate, album.trackCount, album.artist, strings.languageCode) {
        val year = album.releaseDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }
        val count = album.trackCount.takeIf { it > 0 }?.let { strings.trackCountText(it) }
        listOfNotNull(year, count).joinToString(" · ").ifBlank { album.artist }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Artwork(
            url = album.artworkUrl,
            contentDescription = album.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(20.dp),
            icon = Icons.Rounded.Album,
            iconSize = 36.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ArtistMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
