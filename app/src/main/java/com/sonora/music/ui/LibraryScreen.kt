package com.sonora.music.ui

import com.sonora.music.core.downloadIndex
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.AlbumQualityBadge
import com.sonora.music.core.AlbumQualityTier
import com.sonora.music.core.AlbumSortOption
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Artist
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.SongDownloadFilter
import com.sonora.music.core.SongSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.downloadFor
import com.sonora.music.core.filterLibraryAlbums
import com.sonora.music.core.resolveAlbumQualityBadges
import com.sonora.music.core.sortedByOption
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.SyncCompletion
import com.sonora.music.data.SyncCoordinator
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Track.isSameLibraryEntry(removed: Track): Boolean {
    val removedLibraryId = removed.libraryId?.takeIf { it.isNotBlank() }
    if (removedLibraryId != null) return libraryId == removedLibraryId
    val removedCatalogId = removed.playableCatalogId?.takeIf { it.isNotBlank() }
    if (removedCatalogId != null) return playableCatalogId == removedCatalogId
    return id == removed.id
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryScreen(
    repo: MusicRepository,
    sync: SyncCoordinator,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    prefs: AppPrefs,
    session: AppleSession?,
    storefront: String,
    revision: Int = 0,
    focusRequest: Pair<Int, String>? = null,
    onFocusHandled: () -> Unit = {},
    onSignIn: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit = {},
) {
    val token = session?.mediaUserToken
    val checkLicenses = rememberLicenseCheck(downloads, session != null, onSignIn)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val strings = LocalStrings.current
    val settings by prefs.settings.collectAsStateWithLifecycle()
    val activeSyncTasks by sync.activeTasks.collectAsStateWithLifecycle()
    val librarySyncTask = activeSyncTasks[SyncCoordinator.KEY_LIBRARY]
    val cacheKey = "${token.orEmpty()}:$storefront"
    var data by remember(cacheKey) { mutableStateOf<LibraryData?>(null) }
    var lastSyncedAt by remember(cacheKey) { mutableStateOf<Long?>(null) }
    var loading by remember(cacheKey) { mutableStateOf(token != null) }
    var error by remember(cacheKey) { mutableStateOf<String?>(null) }
    var syncing by remember(cacheKey) { mutableStateOf(false) }
    var syncError by remember(cacheKey) { mutableStateOf<String?>(null) }
    var refreshTick by remember(cacheKey) { mutableIntStateOf(0) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val currentTab = if (selectedTab in 0..2) selectedTab else 0
    var songDownloadFilter by rememberSaveable { mutableStateOf(SongDownloadFilter.ALL) }
    val isSyncing = syncing || librarySyncTask != null
    var showSortMenu by remember { mutableStateOf(false) }
    var showSongsMenu by remember { mutableStateOf(false) }
    var showRemoveAllSongDownloadsConfirm by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var removeDownloadsPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var aboutSongTrack by remember { mutableStateOf<Track?>(null) }
    var artworkLookupTrack by remember { mutableStateOf<Track?>(null) }
    var actionNotice by remember { mutableStateOf<String?>(null) }
    var pendingFocusTrackKey by remember { mutableStateOf<String?>(null) }
    var pendingSongRemovalKeys by remember(cacheKey) { mutableStateOf<Set<String>>(emptySet()) }
    var removedSongs by remember(cacheKey) { mutableStateOf<List<Track>>(emptyList()) }
    val listState = remember(currentTab) { LazyListState() }
    val topBarVisible = remember(currentTab) { mutableStateOf(true) }
    val canScroll = remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    var activeJumpCount by remember(currentTab) { mutableIntStateOf(0) }
    var jumpJob by remember(currentTab) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val defaultHeaderTopPadding = statusBarTop + 124.dp
    var measuredHeaderHeightDp by remember { mutableStateOf(0.dp) }
    var songsSearchQuery by remember(cacheKey, currentTab) { mutableStateOf("") }
    var songsSearchRevealed by remember(cacheKey, currentTab) { mutableStateOf(false) }
    var albumsSearchQuery by remember(cacheKey, currentTab) { mutableStateOf("") }
    var albumsSearchRevealed by remember(cacheKey, currentTab) { mutableStateOf(false) }
    var enrichedAlbumTraits by remember(cacheKey) { mutableStateOf(false) }
    val songsSearchRevealThresholdPx = with(density) { 44.dp.toPx() }
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val pendingLicenseDirs = remember(offline) {
        offline.filter { it.requiresOnlineLicense }.map { it.dirName }.sorted()
    }
    var pendingLicenseCounts by remember(cacheKey) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    val active by downloads.active.collectAsStateWithLifecycle()
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val currentPlayingSong by playback.currentSong.collectAsStateWithLifecycle()
    val overridesState by repo.playlistOverrides.data.collectAsStateWithLifecycle()

    fun LibraryData.withoutRemovedSongs(): LibraryData {
        if (removedSongs.isEmpty()) return this
        val filtered = songs.filterNot { candidate -> removedSongs.any { it.isSameLibraryEntry(candidate) } }
        return if (filtered.size == songs.size) this else copy(songs = filtered)
    }

    val librarySongs = data?.songs.orEmpty()
    val uniqueLibrarySongs = remember(librarySongs) { librarySongs.distinctBy { it.stableKey } }
    val songCounts = remember(uniqueLibrarySongs, offlineByKey, active) {
        collectionDownloads(uniqueLibrarySongs, offlineByKey, active)
    }
    val downloadedLibrarySongsCount = songCounts.saved
    val allLibrarySongsDownloaded = songCounts.allFull

    var confirmLibraryRemoval by remember(cacheKey) { mutableStateOf<Track?>(null) }
    confirmLibraryRemoval?.let { track ->
        AlertDialog(
            onDismissRequest = { confirmLibraryRemoval = null },
            title = { Text(strings.removeFromLibrary) },
            text = { Text("“${track.title}” · ${track.artist}\n\n${strings.cloudRemovalWarning}") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLibraryRemoval = null
                    val key = track.libraryId?.takeIf { it.isNotBlank() } ?: track.stableKey
                    if (key !in pendingSongRemovalKeys) {
                        pendingSongRemovalKeys = pendingSongRemovalKeys + key
                        scope.launch {
                            runUiCatching { repo.removeSongFromLibrary(track) }
                                .onSuccess {
                                    pendingSongRemovalKeys = pendingSongRemovalKeys - key
                                    removedSongs = removedSongs + track
                                    data = data?.let { library ->
                                        library.copy(songs = library.songs.filterNot { it.isSameLibraryEntry(track) })
                                    }
                                    actionNotice = "${strings.removeFromLibrary}: \"${track.title}\""
                                }
                                .onFailure { err ->
                                    pendingSongRemovalKeys = pendingSongRemovalKeys - key
                                    actionNotice = friendlyLoadMessage(err, strings.removeFromLibraryFailed, strings)
                                }
                        }
                    }
                }) { Text(strings.removeFromLibrary, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLibraryRemoval = null }) { Text(strings.cancel) }
            },
        )
    }

    LaunchedEffect(actionNotice) {
        if (actionNotice != null) {
            delay(3200)
            actionNotice = null
        }
    }

    LaunchedEffect(focusRequest) {
        if (focusRequest != null) {
            if (focusRequest.first == 1) {
                songsSearchQuery = ""
                songsSearchRevealed = false
                songDownloadFilter = SongDownloadFilter.ALL
            } else if (focusRequest.first == 2) {
                albumsSearchQuery = ""
                albumsSearchRevealed = false
            }
            selectedTab = focusRequest.first
            pendingFocusTrackKey = focusRequest.second
            onFocusHandled()
        }
    }

    LaunchedEffect(
        pendingFocusTrackKey,
        currentTab,
        data?.songs?.size,
        settings.librarySongSort,
        syncError,
        songDownloadFilter,
        songsSearchQuery,
        offlineByKey,
    ) {
        val key = pendingFocusTrackKey ?: return@LaunchedEffect
        val songs = data?.songs?.sortedByOption(settings.librarySongSort) ?: return@LaunchedEffect
        if (currentTab != 1) return@LaunchedEffect
        val displayed = filterLibrarySongs(songs, songsSearchQuery, songDownloadFilter, offlineByKey)
        val idx = displayed.indexOfFirst { it.stableKey == key }
        if (idx >= 0) {
            val headers = (if (syncError != null) 1 else 0) + (if (songs.isNotEmpty()) 1 else 0)
            jumpJob?.cancel()
            activeJumpCount++
            topBarVisible.value = true
            try {
                listState.softGlideToItem(idx + headers, density)
            } finally {
                activeJumpCount = (activeJumpCount - 1).coerceAtLeast(0)
                pendingFocusTrackKey = null
            }
        }
    }

    LaunchedEffect(currentTab, listState) {
        topBarVisible.value = true
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.canScrollBackward,
                showSortMenu || showSongsMenu || songsSearchQuery.isNotBlank() || albumsSearchQuery.isNotBlank() || activeJumpCount > 0,
            )
        }
            .distinctUntilChanged()
            .collect { (scrolling, canScrollBack, keepOpen) ->
                if (keepOpen) {
                    topBarVisible.value = true
                } else if (scrolling) {
                    if (currentTab == 1 || currentTab == 2) focusManager.clearFocus()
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
    val songsSearchConnection = remember(cacheKey, currentTab, listState, songsSearchRevealThresholdPx) {
        object : NestedScrollConnection {
            private var pullDistance = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentTab != 1 && currentTab != 2) return Offset.Zero
                val revealed = if (currentTab == 1) songsSearchRevealed else albumsSearchRevealed
                // Intercept the initial downward overscroll at the top of Songs or Albums to reveal search
                // without also triggering PullToRefreshBox.
                if (source == NestedScrollSource.UserInput &&
                    !revealed &&
                    !listState.canScrollBackward &&
                    available.y > 0f
                ) {
                    pullDistance += available.y
                    if (!topBarVisible.value) topBarVisible.value = true
                    if (pullDistance >= songsSearchRevealThresholdPx) {
                        if (currentTab == 1) songsSearchRevealed = true else albumsSearchRevealed = true
                        pullDistance = 0f
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (currentTab != 1 && currentTab != 2) return Offset.Zero
                val revealed = if (currentTab == 1) songsSearchRevealed else albumsSearchRevealed
                val query = if (currentTab == 1) songsSearchQuery else albumsSearchQuery
                if (revealed && query.isBlank() &&
                    source == NestedScrollSource.UserInput && consumed.y < -8f
                ) {
                    if (currentTab == 1) songsSearchRevealed = false else albumsSearchRevealed = false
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

    LaunchedEffect(currentTab, token, data?.albums?.size, loading, isSyncing, enrichedAlbumTraits) {
        if (currentTab != 2 || token == null || loading || isSyncing || enrichedAlbumTraits) return@LaunchedEffect
        val albums = data?.albums.orEmpty()
        if (albums.isEmpty() || albums.any { it.audioTraits.isNotEmpty() }) return@LaunchedEffect
        enrichedAlbumTraits = true
        runUiCatching { repo.loadLibrary(force = true) }
            .onSuccess { loaded ->
                if (removedSongs.isNotEmpty()) {
                    removedSongs = removedSongs.filter { removed ->
                        loaded.songs.any { it.isSameLibraryEntry(removed) }
                    }
                }
                data = loaded.withoutRemovedSongs()
                lastSyncedAt = repo.lastLibrarySyncedAt()
            }
    }

    LaunchedEffect(cacheKey, token) {
        if (token == null) return@LaunchedEffect
        sync.completions.collect { event ->
            when (event) {
                is SyncCompletion.LibrarySuccess -> {
                    if (removedSongs.isNotEmpty()) {
                        removedSongs = removedSongs.filter { removed ->
                            event.data.songs.any { it.isSameLibraryEntry(removed) }
                        }
                    }
                    data = event.data.withoutRemovedSongs()
                    lastSyncedAt = event.syncedAt
                    syncError = null
                    error = null
                    loading = false
                }
                is SyncCompletion.Failure -> if (event.key == SyncCoordinator.KEY_LIBRARY) {
                    if (data == null) {
                        error = friendlyLoadMessage(event.error, "Could not load your library.", strings)
                    } else {
                        showTransientLoadFailure(context, event.error, "Could not load your library.", strings)
                    }
                    loading = false
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(token, storefront, refreshTick, revision) {
        if (token == null) {
            data = null
            lastSyncedAt = null
            error = null
            syncing = false
            loading = false
            return@LaunchedEffect
        }
        val force = refreshTick > 0 || revision > 0
        if (data == null) {
            data = repo.peekLibrary()?.withoutRemovedSongs()
            lastSyncedAt = repo.lastLibrarySyncedAt()
        }
        loading = data == null
        if (force) {
            syncing = true
            syncError = null
        }
        error = null
        runUiCatching { repo.loadLibrary(force = force) }
            .onSuccess { loaded ->
                if (removedSongs.isNotEmpty()) {
                    removedSongs = removedSongs.filter { removed ->
                        loaded.songs.any { it.isSameLibraryEntry(removed) }
                    }
                }
                data = loaded.withoutRemovedSongs()
                lastSyncedAt = repo.lastLibrarySyncedAt()
                syncError = null
                error = null
            }
            .onFailure { failure ->
                if (data == null) {
                    error = friendlyLoadMessage(failure, "Could not load your library.", strings)
                } else {
                    syncError = null
                    error = null
                    showTransientLoadFailure(context, failure, "Could not load your library.", strings)
                }
            }
        loading = false
        syncing = false
    }
    BackgroundCacheVerifier(
        intervalMs = MusicRepository.VERIFY_INTERVAL_MS,
        enabled = token != null && data != null && !loading && !isSyncing && pendingSongRemovalKeys.isEmpty(),
    ) {
        repo.verifyLibraryIfStale()?.let { updated ->
            if (removedSongs.isNotEmpty()) {
                removedSongs = removedSongs.filter { removed ->
                    updated.songs.any { it.isSameLibraryEntry(removed) }
                }
            }
            data = updated.withoutRemovedSongs()
            lastSyncedAt = repo.lastLibrarySyncedAt()
        }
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
            onApplied = { actionNotice = strings.artworkUpdated },
        )
    }

    addToPlaylistTrack?.let { track ->
        AddToPlaylistDialog(
            track = track,
            repo = repo,
            onDismiss = { addToPlaylistTrack = null },
            onFeedback = {
                actionNotice = it
                refreshTick++
            },
        )
    }

    if (showCreatePlaylist) {
        PlaylistEditorDialog(
            title = strings.newPlaylist,
            initialName = "",
            initialDescription = "",
            initialCoverUrl = null,
            hasCustomCover = false,
            confirmLabel = strings.create,
            onDismiss = { showCreatePlaylist = false },
            onSubmit = { name, desc, pickedCover, _, _ ->
                showCreatePlaylist = false
                scope.launch {
                    runUiCatching {
                        repo.createLibraryPlaylist(name = name, description = desc, coverUri = pickedCover)
                    }.onSuccess { created ->
                        actionNotice = strings.createdPlaylistNotice(created.title)
                        refreshTick++
                    }.onFailure { err ->
                        actionNotice = err.message ?: strings.somethingWentWrong
                    }
                }
            },
        )
    }

    editingPlaylist?.let { target ->
        val hasCustomCover = overridesState.overrides[target.id]?.coverUri != null
        PlaylistEditorDialog(
            title = strings.editPlaylist,
            initialName = target.title,
            initialDescription = target.description,
            initialCoverUrl = target.artworkUrl,
            hasCustomCover = hasCustomCover,
            confirmLabel = strings.save,
            onDismiss = { editingPlaylist = null },
            allowLocalEdit = true,
            onSubmit = { name, desc, pickedCover, clearCover, localOnly ->
                editingPlaylist = null
                scope.launch {
                    runUiCatching {
                        repo.editLibraryPlaylist(
                            playlistId = target.id,
                            name = name,
                            description = desc,
                            coverUri = pickedCover,
                            clearCover = clearCover,
                            localOnly = localOnly,
                        )
                    }.onSuccess { res ->
                        actionNotice = res.message
                        if (localOnly) data = repo.peekLibrary() ?: data else refreshTick++
                    }.onFailure { err ->
                        actionNotice = err.message ?: strings.somethingWentWrong
                    }
                }
            },
        )
    }

    if (showRemoveAllSongDownloadsConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveAllSongDownloadsConfirm = false },
            title = { Text(strings.removeLibrarySongDownloadsTitle) },
            text = {
                Text(strings.removeLibrarySongDownloadsConfirmText(downloadedLibrarySongsCount))
            },
            confirmButton = {
                Button(onClick = {
                    showRemoveAllSongDownloadsConfirm = false
                    val removed = downloads.removeAll(uniqueLibrarySongs)
                    actionNotice = strings.removedDownloadsNotice(removed, strings.songs)
                }) { Text(strings.removeAll) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveAllSongDownloadsConfirm = false }) { Text(strings.cancel) }
            },
        )
    }

    deletingPlaylist?.let { target ->
        DeletePlaylistDialog(
            title = target.title,
            onDismiss = { deletingPlaylist = null },
        ) { localOnly ->
            deletingPlaylist = null
            scope.launch {
                runUiCatching { repo.deleteLibraryPlaylist(target.id, localOnly) }
                    .onSuccess { res ->
                        actionNotice = res.message
                        if (localOnly) data = repo.peekLibrary() ?: data else refreshTick++
                    }
                    .onFailure { err -> actionNotice = err.message ?: strings.somethingWentWrong }
            }
        }
    }

    removeDownloadsPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { removeDownloadsPlaylist = null },
            title = { Text(strings.removeAllDownloadsTitle) },
            text = { Text(strings.removePlaylistDownloadsConfirmText(target.title)) },
            confirmButton = {
                Button(onClick = {
                    removeDownloadsPlaylist = null
                    scope.launch {
                        runUiCatching { repo.loadPlaylist(target.id, library = true, force = false) }
                            .onSuccess { detail ->
                                val removed = downloads.removeAll(detail.tracks)
                                actionNotice = if (removed > 0) {
                                    strings.removedDownloadsNotice(removed, target.title)
                                } else {
                                    strings.noDownloadedSongsInPlaylistNotice(target.title)
                                }
                            }
                            .onFailure { err ->
                                actionNotice = err.message ?: strings.somethingWentWrong
                            }
                    }
                }) { Text(strings.removeAll) }
            },
            dismissButton = {
                TextButton(onClick = { removeDownloadsPlaylist = null }) { Text(strings.cancel) }
            },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().dismissKeyboardOnTapOutside(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AnimatedVisibility(
                visible = topBarVisible.value || session == null,
                enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } +
                    fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (size.height > 0 && session != null && !songsSearchRevealed &&
                                songsSearchQuery.isBlank() && !albumsSearchRevealed &&
                                albumsSearchQuery.isBlank() && actionNotice.isNullOrBlank() && !isSyncing
                            ) {
                                measuredHeaderHeightDp = with(density) { size.height.toDp() }
                            }
                        }
                        .background(
                            Brush.verticalGradient(
                                0f to MaterialTheme.colorScheme.background,
                                0.80f to MaterialTheme.colorScheme.background.copy(alpha = 0.95f),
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
                    Column {
                        Text(strings.yourLibrary, fontWeight = FontWeight.SemiBold)
                        if (session != null) {
                            Text(
                                "Apple Music · ${storefrontName(storefront)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (session != null) {
                        if (currentTab in 0..2) Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = strings.sortBy)
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                when (currentTab) {
                                    0 -> PlaylistSortOption.entries.forEach { option ->
                                        val activeSort = settings.libraryPlaylistSort == option
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    strings.playlistSortLabel(option),
                                                    fontWeight = if (activeSort) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            trailingIcon = if (activeSort) {
                                                { Icon(Icons.Rounded.Check, contentDescription = strings.selected) }
                                            } else null,
                                            onClick = {
                                                showSortMenu = false
                                                prefs.setLibraryPlaylistSort(option)
                                            },
                                        )
                                    }
                                    1 -> SongSortOption.entries.forEach { option ->
                                        val activeSort = settings.librarySongSort == option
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
                                                prefs.setLibrarySongSort(option)
                                            },
                                        )
                                    }
                                    else -> AlbumSortOption.entries.forEach { option ->
                                        val activeSort = settings.libraryAlbumSort == option
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    strings.albumSortLabel(option),
                                                    fontWeight = if (activeSort) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            trailingIcon = if (activeSort) {
                                                { Icon(Icons.Rounded.Check, contentDescription = strings.selected) }
                                            } else null,
                                            onClick = {
                                                showSortMenu = false
                                                prefs.setLibraryAlbumSort(option)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (currentTab == 0) {
                            IconButton(onClick = { showCreatePlaylist = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = strings.newPlaylist)
                            }
                        }
                        TopSyncAction(
                            syncing = isSyncing,
                            onSync = {
                                if (!isSyncing) {
                                    view.performSoftHaptic()
                                    sync.syncLibrary()
                                }
                            },
                            contentDescription = strings.syncHome,
                        )
                        if (currentTab == 1 && uniqueLibrarySongs.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { showSongsMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                                }
                                DropdownMenu(
                                    expanded = showSongsMenu,
                                    onDismissRequest = { showSongsMenu = false },
                                ) {
                                    if (!allLibrarySongsDownloaded) {
                                        DropdownMenuItem(
                                            text = { Text(strings.downloadAllSongs) },
                                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                            onClick = {
                                                showSongsMenu = false
                                                val queued = downloads.enqueueAll(uniqueLibrarySongs)
                                                actionNotice = if (queued > 0) {
                                                    "${strings.download}: $queued"
                                                } else {
                                                    strings.downloadedAudio
                                                }
                                            },
                                        )
                                    }
                                    if (downloadedLibrarySongsCount > 0) {
                                        val removeLabel = if (allLibrarySongsDownloaded) {
                                            strings.removeAllDownloads
                                        } else {
                                            "${strings.removeAllDownloads} ($downloadedLibrarySongsCount)"
                                        }
                                        RemoveDownloadMenuItem(
                                            text = removeLabel,
                                            showDividerAbove = !allLibrarySongsDownloaded,
                                            onClick = {
                                                showSongsMenu = false
                                                showRemoveAllSongDownloadsConfirm = true
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )
                    if (session != null) {
                        val activeTabSearchVisible =
                            (currentTab == 1 && (songsSearchRevealed || songsSearchQuery.isNotBlank())) ||
                                (currentTab == 2 && (albumsSearchRevealed || albumsSearchQuery.isNotBlank()))
                        val activeTabSearchQuery = if (currentTab == 1) songsSearchQuery else albumsSearchQuery
                        val activeTabSearchPlaceholder = if (currentTab == 1) {
                            strings.librarySongsSearchPlaceholder
                        } else {
                            strings.libraryAlbumsSearchPlaceholder
                        }
                        AnimatedVisibility(
                            visible = activeTabSearchVisible,
                            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                        ) {
                            val style = MaterialTheme.typography.bodyMedium
                            BasicTextField(
                                value = activeTabSearchQuery,
                                onValueChange = { updated ->
                                    if (currentTab == 1) songsSearchQuery = updated else albumsSearchQuery = updated
                                },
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
                                            if (activeTabSearchQuery.isEmpty()) {
                                                Text(
                                                    activeTabSearchPlaceholder,
                                                    style = style,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            input()
                                        }
                                        if (activeTabSearchQuery.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    if (currentTab == 1) songsSearchQuery = "" else albumsSearchQuery = ""
                                                },
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = strings.clearSearch)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            val tabs = listOf(strings.playlists, strings.songs, strings.albums)
                            tabs.forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = currentTab == index,
                                    onClick = { selectedTab = index },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                                ) {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        SyncProgressStrip(
                            visible = isSyncing,
                            label = librarySyncTask?.label ?: strings.syncingLibraryLabel,
                            progress = librarySyncTask?.progress,
                        )
                        if (!actionNotice.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = actionNotice.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        },
    ) { padding ->
        if (session == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SignInPromptCard(
                        onSignIn = onSignIn,
                        title = strings.signInForLibraryTitle,
                        message = strings.signInForLibraryMessage,
                    )
                    EmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = strings.yourLibrary,
                        message = strings.signInForLibraryMessage,
                    )
                }
            }
            return@Scaffold
        }

        val searchHeaderOpen =
            (currentTab == 1 && (songsSearchRevealed || songsSearchQuery.isNotBlank())) ||
                (currentTab == 2 && (albumsSearchRevealed || albumsSearchQuery.isNotBlank()))
        val listTopPadding = maxOf(defaultHeaderTopPadding, measuredHeaderHeightDp) +
            if (searchHeaderOpen) 54.dp else 0.dp

        Box(modifier = Modifier.fillMaxSize()) {
            val library = data
            val pinnedPlaylistIdSet = remember(settings.pinnedPlaylistIds) { settings.pinnedPlaylistIds.toSet() }
            val sortedLibrary = remember(
                library,
                settings.pinnedPlaylistIds,
                settings.libraryPlaylistSort,
                settings.librarySongSort,
                settings.libraryAlbumSort,
            ) {
                library?.copy(
                    playlists = sortPlaylistsWithPinned(
                        library.playlists,
                        settings.pinnedPlaylistIds,
                        settings.libraryPlaylistSort,
                    ),
                    songs = library.songs.sortedByOption(settings.librarySongSort),
                    albums = library.albums.sortedByOption(settings.libraryAlbumSort),
                )
            }
            val recentLibraryItems = remember(library?.playlists, library?.albums) {
                buildRecentLibraryItems(library?.playlists.orEmpty(), library?.albums.orEmpty())
            }
            val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
            val toggleFavorite = rememberFavoriteToggle(
                repo = repo,
                signedIn = session != null,
                onSignIn = onSignIn,
                onFeedback = { actionNotice = it },
            )
            LaunchedEffect(currentTab, sortedLibrary?.songs, token) {
                if (token != null && currentTab == 1) {
                    val songs = sortedLibrary?.songs.orEmpty()
                    if (songs.isNotEmpty()) {
                        repo.refreshSongFavorites(songs.take(100))
                        songs.drop(100).chunked(150).forEach { batch ->
                            repo.refreshSongFavorites(batch)
                        }
                    }
                }
            }
            LaunchedEffect(sortedLibrary?.playlists, pendingLicenseDirs, token) {
                val playlists = sortedLibrary?.playlists.orEmpty()
                if (token == null || playlists.isEmpty() || pendingLicenseDirs.isEmpty()) {
                    if (pendingLicenseCounts.isNotEmpty()) pendingLicenseCounts = emptyMap()
                    return@LaunchedEffect
                }
                pendingLicenseCounts = withContext(Dispatchers.IO) {
                    coroutineScope {
                        playlists.map { playlist ->
                            async {
                                val tracks = repo.peekPlaylist(playlist.id, library = true)?.tracks
                                    ?: return@async null
                                val count = downloads.pendingLicenseCount(tracks)
                                if (count > 0) playlist.id to count else null
                            }
                        }.awaitAll().filterNotNull().toMap()
                    }
                }
            }
            when {
                loading && sortedLibrary == null -> Box(Modifier.fillMaxSize()) {
                    AppLoading(label = strings.loadingLibrary, modifier = Modifier.align(Alignment.Center))
                }
                error != null && sortedLibrary == null -> Box(Modifier.fillMaxSize()) {
                    ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                }
                sortedLibrary == null -> Unit
                else -> KeyedLibraryContent(
                    tab = currentTab,
                    data = sortedLibrary,
                    songsSearchQuery = songsSearchQuery,
                    albumsSearchQuery = albumsSearchQuery,
                    songsScrollConnection = songsSearchConnection,
                    recentItems = recentLibraryItems,
                    pinnedPlaylistIds = pinnedPlaylistIdSet,
                    recentlyAddedGrid = settings.recentlyAddedGrid,
                    onTogglePinPlaylist = { playlist ->
                        if (playlist.id in pinnedPlaylistIdSet) {
                            prefs.unpinPlaylist(playlist.id)
                        } else {
                            prefs.pinPlaylist(playlist.id)
                        }
                    },
                    onToggleRecentlyAddedLayout = { prefs.setRecentlyAddedGrid(!settings.recentlyAddedGrid) },
                    playback = playback,
                    downloads = downloads,
                    activeTrackKey = activeTrackState.first,
                    playingTrack = currentPlayingSong?.track,
                    isTrackPlaying = activeTrackState.second,
                    pendingSongRemovalKeys = pendingSongRemovalKeys,
                    offline = offline,
                    offlineByKey = offlineByKey,
                    active = active,
                    hiddenCount = overridesState.hiddenIds.size,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenAlbum = onOpenAlbum,
                    onDownloadPlaylist = { playlist ->
                        actionNotice = strings.preparingPlaylistDownloadNotice(playlist.title)
                        scope.launch {
                            runUiCatching { repo.loadPlaylist(playlist.id, library = true, force = false) }
                                .onSuccess { detail ->
                                    val queued = downloads.enqueueAll(detail.tracks)
                                    actionNotice = when {
                                        detail.tracks.isEmpty() -> strings.noTracksInPlaylistNotice(playlist.title)
                                        queued > 0 -> strings.queuedPlaylistSongsNotice(queued, playlist.title)
                                        else -> strings.allPlaylistSongsAlreadyDownloadedNotice(playlist.title)
                                    }
                                }
                                .onFailure { err ->
                                    actionNotice = err.message ?: strings.somethingWentWrong
                                }
                        }
                    },
                    pendingLicenseCounts = pendingLicenseCounts,
                    onCheckPlaylistLicenses = { playlist ->
                        checkLicenses { repo.loadPlaylist(playlist.id, library = true, force = false).tracks }
                    },
                    onRemovePlaylistDownloads = { playlist -> removeDownloadsPlaylist = playlist },
                    onEditPlaylist = { editingPlaylist = it },
                    onDeletePlaylist = { deletingPlaylist = it },
                    onAddSongToPlaylist = { addToPlaylistTrack = it },
                    onAboutSong = { aboutSongTrack = it },
                    onArtworkLookup = { artworkLookupTrack = it },
                    onFixSongLicense = { track -> checkLicenses { listOf(track) } },
                    favoriteKeys = favoriteKeys,
                    onToggleFavorite = toggleFavorite,
                    onSongMenuOpened = { track ->
                        if (token != null) scope.launch { repo.refreshSongFavorites(listOf(track)) }
                    },
                    onRemoveSongDownload = { track ->
                        downloads.remove(track)
                        actionNotice = strings.removedSongDownloadNotice(track.title)
                    },
                    onRemoveSongFromLibrary = { confirmLibraryRemoval = it },
                    onRestoreHidden = {
                        scope.launch {
                            repo.restoreHiddenPlaylists()
                            refreshTick++
                        }
                    },
                    listState = listState,
                    topContentPadding = listTopPadding,
                    syncing = isSyncing,
                    lastSyncedAt = lastSyncedAt,
                    songDownloadFilter = songDownloadFilter,
                    onSongDownloadFilterChange = { songDownloadFilter = it },
                    syncError = syncError,
                    onSync = { if (!isSyncing) sync.syncLibrary() },
                )
            }
            if (sortedLibrary != null && (currentTab == 1 || currentTab == 2)) {
                val playingLibrarySong = remember(sortedLibrary.songs, currentPlayingSong?.track) {
                    val playing = currentPlayingSong?.track ?: return@remember null
                    sortedLibrary.songs.firstOrNull { it.matches(playing) }
                }
                fun runLibraryJump(block: suspend () -> Unit) {
                    focusManager.clearFocus()
                    pendingFocusTrackKey = null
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
                    showJumpPlaying = currentTab == 1,
                    canJumpToPlaying = currentTab == 1 && playingLibrarySong != null,
                    onJumpPlaying = {
                        val target = playingLibrarySong ?: return@ListJumpOverlay
                        focusManager.clearFocus()
                        jumpJob?.cancel()
                        val visibleNow = filterLibrarySongs(
                            songs = sortedLibrary.songs,
                            query = songsSearchQuery,
                            downloadFilter = songDownloadFilter,
                            offlineByKey = offlineByKey,
                        )
                        if (visibleNow.none { it.stableKey == target.stableKey }) {
                            songsSearchQuery = ""
                            songsSearchRevealed = false
                            val isOffline = offlineByKey.downloadFor(target) != null
                            val hiddenByFilter = (songDownloadFilter == SongDownloadFilter.DOWNLOADED && !isOffline) ||
                                (songDownloadFilter == SongDownloadFilter.NOT_DOWNLOADED && isOffline)
                            if (hiddenByFilter) songDownloadFilter = SongDownloadFilter.ALL
                        }
                        pendingFocusTrackKey = target.stableKey
                    },
                    onJumpTop = { runLibraryJump { listState.softGlideToTop(density) } },
                    onJumpBottom = { runLibraryJump { listState.softGlideToBottom(density) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = LocalBottomOverlayPadding.current),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeyedLibraryContent(
    tab: Int,
    data: LibraryData,
    songsSearchQuery: String,
    albumsSearchQuery: String,
    songsScrollConnection: NestedScrollConnection,
    recentItems: List<RecentLibraryItem>,
    pinnedPlaylistIds: Set<String>,
    recentlyAddedGrid: Boolean,
    onTogglePinPlaylist: (Playlist) -> Unit,
    onToggleRecentlyAddedLayout: () -> Unit,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    activeTrackKey: String?,
    playingTrack: Track?,
    isTrackPlaying: Boolean,
    pendingSongRemovalKeys: Set<String>,
    offline: List<com.sonora.music.core.OfflineTrack>,
    offlineByKey: Map<String, com.sonora.music.core.OfflineTrack>,
    active: Map<String, com.sonora.music.download.DownloadProgress>,
    pendingLicenseCounts: Map<String, Int>,
    hiddenCount: Int,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onDownloadPlaylist: (Playlist) -> Unit,
    onCheckPlaylistLicenses: (Playlist) -> Unit,
    onRemovePlaylistDownloads: (Playlist) -> Unit,
    onEditPlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onAddSongToPlaylist: (Track) -> Unit,
    onAboutSong: (Track) -> Unit,
    onArtworkLookup: (Track) -> Unit,
    onFixSongLicense: (Track) -> Unit,
    favoriteKeys: Set<String>,
    onToggleFavorite: (Track) -> Unit,
    onSongMenuOpened: (Track) -> Unit,
    onRemoveSongDownload: (Track) -> Unit,
    onRemoveSongFromLibrary: (Track) -> Unit,
    onRestoreHidden: () -> Unit,
    listState: LazyListState,
    topContentPadding: Dp,
    syncing: Boolean,
    lastSyncedAt: Long?,
    songDownloadFilter: SongDownloadFilter,
    onSongDownloadFilterChange: (SongDownloadFilter) -> Unit,
    syncError: String?,
    onSync: () -> Unit,
) {
    val bottomOverlayPadding = LocalBottomOverlayPadding.current
    val strings = LocalStrings.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val recentGridRows = remember(recentItems) { recentItems.chunked(2) }
    val lastSyncedLabel = remember(lastSyncedAt, strings.languageCode) {
        strings.formatLastSynced(lastSyncedAt)
    }
    val offlineSongsCount = remember(data.songs, offlineByKey) {
        data.songs.count { offlineByKey.downloadFor(it) != null }
    }
    val totalPlaylistTracks = remember(data.playlists) {
        data.playlists.sumOf { it.trackCount.coerceAtLeast(0) }
    }
    val totalAlbumTracks = remember(data.albums) {
        data.albums.sumOf { it.trackCount.coerceAtLeast(0) }
    }
    val displayedAlbums = remember(data.albums, albumsSearchQuery) {
        filterLibraryAlbums(data.albums, albumsSearchQuery)
    }
    val offlineAlbumQualities = remember(offline) {
        val byId = mutableMapOf<String, MutableList<AudioQualityInfo>>()
        val byNameArtist = mutableMapOf<String, MutableList<AudioQualityInfo>>()
        for (entry in offline) {
            val quality = entry.quality?.takeIf { it.hasAnyInfo } ?: continue
            val aid = entry.track.albumId?.trim()?.takeIf { it.isNotBlank() }
            if (aid != null) {
                byId.getOrPut(aid) { mutableListOf() }.add(quality)
            }
            val albumName = entry.track.album.trim().lowercase()
            val artistName = entry.track.artist.trim().lowercase()
            if (albumName.isNotBlank()) {
                byNameArtist.getOrPut("$albumName|$artistName") { mutableListOf() }.add(quality)
                byNameArtist.getOrPut("$albumName|") { mutableListOf() }.add(quality)
            }
        }
        byId to byNameArtist
    }
    val displayedSongs = remember(data.songs, songsSearchQuery, songDownloadFilter, offlineByKey) {
        filterLibrarySongs(data.songs, songsSearchQuery, songDownloadFilter, offlineByKey)
    }
    val playlistKeys = remember(data.playlists) { stableOccurrenceKeys(data.playlists) { it.id } }
    val displayedSongKeys = remember(displayedSongs) { stableOccurrenceKeys(displayedSongs) { it.stableKey } }
    val displayedAlbumKeys = remember(displayedAlbums) { stableOccurrenceKeys(displayedAlbums) { it.id } }
    HapticPullToRefreshBox(
        isRefreshing = syncing,
        onRefresh = { if (!syncing) onSync() },
        modifier = Modifier.fillMaxSize(),
    ) {
        when (tab) {
            0 -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = topContentPadding, bottom = bottomOverlayPadding + 16.dp),
            ) {
                    if (syncError != null) {
                        item(key = "library-playlists-error") {
                            TopSyncErrorBanner(error = syncError, onRetry = { if (!syncing) onSync() })
                        }
                    }
                    if (data.playlists.isNotEmpty() || !lastSyncedLabel.isNullOrBlank()) {
                        item(key = "library-playlists-summary") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = strings.playlistsCountSummary(data.playlists.size, totalPlaylistTracks),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (!lastSyncedLabel.isNullOrBlank()) {
                                    Text(
                                        text = lastSyncedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                if (data.playlists.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = strings.noPlaylistsYet,
                            message = strings.noPlaylistsMessage,
                        )
                    }
                }
                itemsIndexed(data.playlists, key = { index, _ -> playlistKeys[index] }) { _, playlist ->
                    LibraryPlaylistRow(
                        playlist = playlist,
                        isPinned = playlist.id in pinnedPlaylistIds,
                        onTogglePin = { onTogglePinPlaylist(playlist) },
                        onClick = { onOpenPlaylist(playlist) },
                        onDownload = { onDownloadPlaylist(playlist) },
                        pendingLicenseFixCount = pendingLicenseCounts[playlist.id] ?: 0,
                        onCheckLicenses = { onCheckPlaylistLicenses(playlist) },
                        onRemoveDownloads = { onRemovePlaylistDownloads(playlist) },
                        onEdit = { onEditPlaylist(playlist) },
                        onDelete = { onDeletePlaylist(playlist) },
                        modifier = sortItemAnimationModifier(),
                    )
                }
                if (hiddenCount > 0) {
                    item(key = "library-playlists-restore-hidden") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(onClick = onRestoreHidden) {
                                Text("${strings.restoreHiddenPlaylists} ($hiddenCount)")
                            }
                        }
                    }
                }
                item(key = "library-recent-header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 18.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.recentlyAdded,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onToggleRecentlyAddedLayout) {
                            Icon(
                                imageVector = if (recentlyAddedGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = strings.recentlyAddedLayoutToggleLabel(recentlyAddedGrid),
                            )
                        }
                    }
                }
                if (recentItems.isEmpty()) {
                    item(key = "library-recent-empty") {
                        Text(
                            text = strings.nothingRecentlyAddedMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                } else if (recentlyAddedGrid) {
                    itemsIndexed(
                        items = recentGridRows,
                        key = { index, row -> "recent-grid:$index:${row.firstOrNull()?.key}" },
                    ) { _, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { item ->
                                RecentLibraryGridCard(
                                    item = item,
                                    onClick = {
                                        when (item) {
                                            is RecentLibraryItem.AlbumItem -> onOpenAlbum(item.album)
                                            is RecentLibraryItem.PlaylistItem -> onOpenPlaylist(item.playlist)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size < 2) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    itemsIndexed(recentItems, key = { index, item -> "recent:$index:${item.key}" }) { _, item ->
                        when (item) {
                            is RecentLibraryItem.PlaylistItem -> LibraryPlaylistRow(
                                playlist = item.playlist,
                                isPinned = item.playlist.id in pinnedPlaylistIds,
                                onTogglePin = { onTogglePinPlaylist(item.playlist) },
                                onClick = { onOpenPlaylist(item.playlist) },
                                onDownload = { onDownloadPlaylist(item.playlist) },
                                pendingLicenseFixCount = pendingLicenseCounts[item.playlist.id] ?: 0,
                                onCheckLicenses = { onCheckPlaylistLicenses(item.playlist) },
                                onRemoveDownloads = { onRemovePlaylistDownloads(item.playlist) },
                                onEdit = { onEditPlaylist(item.playlist) },
                                onDelete = { onDeletePlaylist(item.playlist) },
                            )
                            is RecentLibraryItem.AlbumItem -> SimpleLibraryRow(
                                title = item.album.title,
                                subtitle = listOf(
                                    item.album.artist,
                                    item.album.trackCount.takeIf { it > 0 }?.let { strings.trackCountText(it) },
                                ).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                                artworkUrl = item.album.artworkUrl,
                                onClick = { onOpenAlbum(item.album) },
                            )
                        }
                    }
                }
            }
            1 -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().nestedScroll(songsScrollConnection),
                contentPadding = PaddingValues(top = topContentPadding, bottom = bottomOverlayPadding + 16.dp),
            ) {
                if (syncError != null) {
                    item(key = "library-songs-error") {
                        TopSyncErrorBanner(error = syncError, onRetry = { if (!syncing) onSync() })
                    }
                }
                if (data.songs.isNotEmpty()) {
                    item(key = "library-songs-summary-filter") {
                        Column(
                            modifier = Modifier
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
                                    text = strings.songsOfflineSummary(data.songs.size, offlineSongsCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!lastSyncedLabel.isNullOrBlank()) {
                                    Text(
                                        text = lastSyncedLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SongDownloadFilter.entries.forEach { filter ->
                                        val selected = songDownloadFilter == filter
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSongDownloadFilterChange(filter) },
                                            label = {
                                                Text(
                                                    text = strings.songDownloadFilterLabel(filter),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (data.songs.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = strings.noLibrarySongsYet,
                            message = strings.noLibrarySongsMessage,
                        )
                    }
                } else if (songsSearchQuery.isNotBlank() && displayedSongs.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.noMatchingSongsTitle,
                            message = strings.noMatchingLibrarySongsMessage(songsSearchQuery.trim()),
                        )
                    }
                } else if (displayedSongs.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Download,
                            title = if (songDownloadFilter == SongDownloadFilter.DOWNLOADED) {
                                strings.noDownloadedSongsTitle
                            } else {
                                strings.allSongsDownloadedTitle
                            },
                            message = if (songDownloadFilter == SongDownloadFilter.DOWNLOADED) {
                                strings.noDownloadedSongsMessage
                            } else {
                                strings.allSongsDownloadedMessage
                            },
                            actionLabel = strings.showAllSongs,
                            onAction = { onSongDownloadFilterChange(SongDownloadFilter.ALL) },
                        )
                    }
                }
                itemsIndexed(
                    items = displayedSongs,
                    key = { index, _ -> displayedSongKeys[index] },
                    contentType = { _, _ -> "track" },
                ) { index, track ->
                    val isCurrent = playingTrack?.matches(track) == true || activeTrackKey == track.stableKey
                    val removalKey = track.libraryId?.takeIf { it.isNotBlank() } ?: track.stableKey
                    val isRemoving = removalKey in pendingSongRemovalKeys
                    val dlState = computeDownloadState(track, offlineByKey, active)
                    val isOffline = dlState.isSaved
                    var trackMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = sortItemAnimationModifier().fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackRow(
                            track = offlineDisplayTrack(track, offlineByKey),
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isTrackPlaying,
                            isRemoving = isRemoving,
                            isFavorited = track.stableKey in favoriteKeys,
                            showFavoriteIndicator = true,
                            onClick = {
                                focusManager.clearFocus()
                                playback.playQueue(displayedSongs, index, origin = PlaybackOrigin.LibrarySongsOrigin)
                            },
                            downloadState = dlState,
                            downloadProgress = computeDownloadProgress(track, active),
                            downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                            onDownload = {
                                handleTrackDownload(track, downloads, offline, active, strings) {
                                    AppNoticeBus.show(it, long = true)
                                }
                            },
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        if (!isRemoving) Box {
                            IconButton(
                                onClick = {
                                    trackMenuOpen = true
                                    onSongMenuOpened(track)
                                },
                                modifier = Modifier.size(38.dp),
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
                                    FavoriteMenuItem(
                                        isFavorited = track.stableKey in favoriteKeys,
                                        onClick = {
                                            trackMenuOpen = false
                                            onToggleFavorite(track)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.aboutSong) },
                                        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                        onClick = {
                                            trackMenuOpen = false
                                            onAboutSong(track)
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
                                                onFixSongLicense(track)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(strings.addToPlaylist) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                                        onClick = {
                                            trackMenuOpen = false
                                            onAddSongToPlaylist(track)
                                        },
                                    )
                                    if (isOffline) {
                                        ArtworkLookupMenuItem(
                                            onClick = {
                                                trackMenuOpen = false
                                                onArtworkLookup(track)
                                            },
                                        )
                                        RemoveDownloadMenuItem(
                                            text = strings.removeDownload,
                                            onClick = {
                                                trackMenuOpen = false
                                                onRemoveSongDownload(track)
                                            },
                                        )
                                    }
                                    RemoveDownloadMenuItem(
                                        text = strings.removeFromLibrary,
                                        showDividerAbove = true,
                                        onClick = {
                                            trackMenuOpen = false
                                            onRemoveSongFromLibrary(track)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            2 -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().nestedScroll(songsScrollConnection),
                contentPadding = PaddingValues(top = topContentPadding, bottom = bottomOverlayPadding + 16.dp),
            ) {
                if (syncError != null) {
                    item(key = "library-albums-error") {
                        TopSyncErrorBanner(error = syncError, onRetry = { if (!syncing) onSync() })
                    }
                }
                if (data.albums.isNotEmpty() || !lastSyncedLabel.isNullOrBlank()) {
                    item(key = "library-albums-summary") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = strings.albumsCountSummary(data.albums.size, totalAlbumTracks),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (!lastSyncedLabel.isNullOrBlank()) {
                                Text(
                                    text = lastSyncedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (data.albums.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Album,
                            title = strings.noLibraryAlbumsYet,
                            message = strings.noLibraryAlbumsMessage,
                        )
                    }
                } else if (albumsSearchQuery.isNotBlank() && displayedAlbums.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.noMatchingAlbumsTitle,
                            message = strings.noMatchingLibraryAlbumsMessage(albumsSearchQuery.trim()),
                        )
                    }
                }
                itemsIndexed(displayedAlbums, key = { index, _ -> displayedAlbumKeys[index] }) { _, album ->
                    val (byId, byNameArtist) = offlineAlbumQualities
                    val localQualities = remember(album, offlineAlbumQualities) {
                        val titleKey = album.title.trim().lowercase()
                        val artistKey = album.artist.trim().lowercase()
                        byId[album.catalogId.orEmpty()]
                            ?: byId[album.id]
                            ?: byNameArtist["$titleKey|$artistKey"]
                            ?: byNameArtist["$titleKey|"]
                            ?: emptyList()
                    }
                    val qualityBadges = remember(album.audioTraits, localQualities) {
                        resolveAlbumQualityBadges(album.audioTraits, localQualities)
                    }
                    SimpleLibraryRow(
                        title = album.title,
                        subtitle = listOf(album.artist, album.trackCount.takeIf { it > 0 }?.let { strings.trackCountText(it) })
                            .filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                        artworkUrl = album.artworkUrl,
                        qualityBadges = qualityBadges,
                        modifier = sortItemAnimationModifier(),
                        onClick = {
                            focusManager.clearFocus()
                            onOpenAlbum(album)
                        },
                    )
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    pendingLicenseFixCount: Int = 0,
    onCheckLicenses: () -> Unit,
    onRemoveDownloads: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val licenseFixRunning = LocalLicenseProgress.current != null
    var menuOpen by remember { mutableStateOf(false) }
    val subtitle = listOf(
        playlist.curator.takeIf { it.isNotBlank() },
        playlist.trackCount.takeIf { it >= 0 }?.let { strings.trackCountText(it) },
    ).filterNotNull().joinToString(" · ")
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            url = playlist.artworkUrl,
            contentDescription = playlist.title,
            modifier = Modifier.size(60.dp),
            sizePx = 200,
            shape = RoundedCornerShape(14.dp),
            icon = Icons.Rounded.Album,
            iconSize = 24.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    playlist.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (pendingLicenseFixCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = strings.licenseFixNeededLabel(pendingLicenseFixCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        onClick = onCheckLicenses,
                        enabled = !licenseFixRunning,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (licenseFixRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = strings.checkOfflineLicensesWithCount(pendingLicenseFixCount),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
            }
            if (menuOpen) {
                DropdownMenu(expanded = true, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(strings.pinToTopLabel(isPinned)) },
                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onTogglePin()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(strings.downloadPlaylist) },
                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDownload()
                        },
                    )
                    if (pendingLicenseFixCount > 0) {
                        DropdownMenuItem(
                            text = { Text(strings.checkOfflineLicensesWithCount(pendingLicenseFixCount)) },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            enabled = !licenseFixRunning,
                            onClick = {
                                menuOpen = false
                                onCheckLicenses()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(strings.editPlaylist) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(strings.deletePlaylist) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                    RemoveDownloadMenuItem(
                        text = strings.removeAllDownloads,
                        onClick = {
                            menuOpen = false
                            onRemoveDownloads()
                        },
                    )
                }
            }
        }
    }
}

internal fun sortPlaylistsWithPinned(
    playlists: List<Playlist>,
    pinnedIds: List<String>,
    option: PlaylistSortOption,
): List<Playlist> {
    val sorted = playlists.sortedByOption(option)
    if (pinnedIds.isEmpty()) return sorted
    val byId = sorted.associateBy { it.id }
    val pinned = pinnedIds.distinct().mapNotNull { byId[it] }
    if (pinned.isEmpty()) return sorted
    val pinnedSet = pinned.mapTo(mutableSetOf()) { it.id }
    return pinned + sorted.filterNot { it.id in pinnedSet }
}

@Composable
private fun RecentLibraryGridCard(
    item: RecentLibraryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val title: String
    val subtitle: String
    val artworkUrl: String?
    when (item) {
        is RecentLibraryItem.AlbumItem -> {
            title = item.album.title
            subtitle = item.album.artist
            artworkUrl = item.album.artworkUrl
        }
        is RecentLibraryItem.PlaylistItem -> {
            title = item.playlist.title
            subtitle = item.playlist.trackCount.takeIf { it >= 0 }
                ?.let { strings.trackCountText(it) }
                ?: item.playlist.curator
            artworkUrl = item.playlist.artworkUrl
        }
    }
    Column(
        modifier = modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(4.dp),
    ) {
        Artwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            icon = Icons.Rounded.Album,
            iconSize = 32.dp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal sealed interface RecentLibraryItem {
    val key: String
    val dateAdded: String
    val addedOrder: Int
    val originalIndex: Int

    data class PlaylistItem(val playlist: Playlist, override val originalIndex: Int) : RecentLibraryItem {
        override val key: String get() = "playlist:${playlist.id}"
        override val dateAdded: String get() = playlist.dateAdded
        override val addedOrder: Int get() = playlist.addedOrder
    }

    data class AlbumItem(val album: Album, override val originalIndex: Int) : RecentLibraryItem {
        override val key: String get() = "album:${album.id}"
        override val dateAdded: String get() = album.dateAdded
        override val addedOrder: Int get() = album.addedOrder
    }
}

internal fun buildRecentLibraryItems(
    playlists: List<Playlist>,
    albums: List<Album>,
): List<RecentLibraryItem> {
    val entries = buildList {
        albums.forEachIndexed { index, album -> add(RecentLibraryItem.AlbumItem(album, index)) }
        playlists.forEachIndexed { index, playlist -> add(RecentLibraryItem.PlaylistItem(playlist, index)) }
    }
    return entries
        .distinctBy { it.key }
        .sortedWith(
            compareByDescending<RecentLibraryItem> { it.dateAdded.isNotBlank() }
                .thenByDescending { it.dateAdded }
                .thenBy { if (it.addedOrder >= 0) it.addedOrder else Int.MAX_VALUE }
                .thenByDescending { it.originalIndex },
        )
}

@Composable
private fun SimpleLibraryRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    qualityBadges: List<AlbumQualityBadge> = emptyList(),
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.size(60.dp),
            sizePx = 200,
            shape = RoundedCornerShape(14.dp),
            icon = Icons.Rounded.Album,
            iconSize = 24.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (qualityBadges.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    qualityBadges.take(2).forEach { badge ->
                        val (bg, fg, icon) = when (badge.tier) {
                            AlbumQualityTier.HI_RES_LOSSLESS, AlbumQualityTier.LOSSLESS -> Triple(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.onPrimaryContainer,
                                Icons.Rounded.GraphicEq,
                            )
                            AlbumQualityTier.DOLBY_ATMOS, AlbumQualityTier.SPATIAL -> Triple(
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                                MaterialTheme.colorScheme.onTertiaryContainer,
                                Icons.Rounded.SurroundSound,
                            )
                            AlbumQualityTier.LOSSY -> Triple(
                                MaterialTheme.colorScheme.surfaceContainerHighest,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                null,
                            )
                        }
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (icon != null) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = fg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                                Text(
                                    text = badge.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = fg,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun filterLibrarySongs(
    songs: List<Track>,
    query: String,
    downloadFilter: SongDownloadFilter,
    offlineByKey: Map<String, com.sonora.music.core.OfflineTrack>,
): List<Track> {
    val byFilter = when (downloadFilter) {
        SongDownloadFilter.ALL -> songs
        SongDownloadFilter.DOWNLOADED -> songs.filter { offlineByKey.downloadFor(it) != null }
        SongDownloadFilter.NOT_DOWNLOADED -> songs.filter { offlineByKey.downloadFor(it) == null }
    }
    if (query.isBlank()) return byFilter
    val terms = query.trim().lowercase()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    return byFilter.filter { track ->
        val haystack = listOf(track.title, track.album, track.artist)
            .joinToString(" ")
            .lowercase()
        terms.all { haystack.contains(it) }
    }
}
