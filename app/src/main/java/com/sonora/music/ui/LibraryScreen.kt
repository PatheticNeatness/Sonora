package com.sonora.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.AlbumSortOption
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Playlist
import com.sonora.music.core.PlaylistSortOption
import com.sonora.music.core.SongSortOption
import com.sonora.music.core.Track
import com.sonora.music.core.sortedByOption
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repo: MusicRepository,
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
) {
    val token = session?.mediaUserToken
    val scope = rememberCoroutineScope()
    val settings by prefs.settings.collectAsStateWithLifecycle()
    val cached = remember(token) { if (token != null) repo.peekLibrary() else null }
    var data by remember(token) { mutableStateOf(cached) }
    var loading by remember(token) { mutableStateOf(token != null && cached == null) }
    var error by remember(token) { mutableStateOf<String?>(null) }
    var syncing by remember(token) { mutableStateOf(false) }
    var syncError by remember(token) { mutableStateOf<String?>(null) }
    var refreshTick by remember(token) { mutableIntStateOf(0) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSongsMenu by remember { mutableStateOf(false) }
    var showRemoveAllSongDownloadsConfirm by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var aboutSongTrack by remember { mutableStateOf<Track?>(null) }
    var actionNotice by remember { mutableStateOf<String?>(null) }
    var pendingFocusTrackKey by remember { mutableStateOf<String?>(null) }
    val listState = remember(selectedTab) { LazyListState() }
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val active by downloads.active.collectAsStateWithLifecycle()
    val playbackState by playback.state.collectAsStateWithLifecycle()
    val overridesState by repo.playlistOverrides.data.collectAsStateWithLifecycle()

    val librarySongs = data?.songs.orEmpty()
    val uniqueLibrarySongs = remember(librarySongs) { librarySongs.distinctBy { it.stableKey } }
    val downloadedLibrarySongsCount = uniqueLibrarySongs.count { t ->
        val st = computeDownloadState(t, offline, active)
        st == TrackDownloadState.OFFLINE_FULL || st == TrackDownloadState.OFFLINE_PREVIEW
    }
    val allLibrarySongsDownloaded = uniqueLibrarySongs.isNotEmpty() && downloadedLibrarySongsCount >= uniqueLibrarySongs.size

    LaunchedEffect(actionNotice) {
        if (actionNotice != null) {
            delay(3200)
            actionNotice = null
        }
    }

    LaunchedEffect(focusRequest) {
        if (focusRequest != null) {
            selectedTab = focusRequest.first
            pendingFocusTrackKey = focusRequest.second
            onFocusHandled()
        }
    }

    LaunchedEffect(pendingFocusTrackKey, selectedTab, data?.songs?.size, settings.librarySongSort) {
        val key = pendingFocusTrackKey ?: return@LaunchedEffect
        val songs = data?.songs?.sortedByOption(settings.librarySongSort) ?: return@LaunchedEffect
        if (selectedTab != 1) return@LaunchedEffect
        val idx = songs.indexOfFirst { it.stableKey == key }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
            pendingFocusTrackKey = null
        }
    }

    LaunchedEffect(token, refreshTick, revision) {
        if (token == null) {
            data = null
            error = null
            syncing = false
            loading = false
            return@LaunchedEffect
        }
        val force = refreshTick > 0 || revision > 0
        if (data == null) loading = true
        if (force) {
            syncing = true
            syncError = null
        }
        error = null
        runCatching { repo.loadLibrary(force = force) }
            .onSuccess { data = it; syncError = null }
            .onFailure {
                val message = it.message ?: "Could not load your library."
                if (data == null) error = message else syncError = message
            }
        loading = false
        syncing = false
    }
    BackgroundCacheVerifier(
        intervalMs = MusicRepository.VERIFY_INTERVAL_MS,
        enabled = token != null && data != null && !loading && !syncing,
    ) {
        repo.verifyLibraryIfStale()?.let { updated -> data = updated }
    }

    aboutSongTrack?.let { track ->
        val activeQuality = playbackState.nowPlaying?.takeIf { it.track.stableKey == track.stableKey }?.quality
        AboutSongSheet(
            track = track,
            repo = repo,
            downloads = downloads,
            activePlaybackQuality = activeQuality,
            onDismiss = { aboutSongTrack = null },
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
            title = "New playlist",
            initialName = "",
            initialDescription = "",
            initialCoverUrl = null,
            hasCustomCover = false,
            confirmLabel = "Create",
            onDismiss = { showCreatePlaylist = false },
            onSubmit = { name, desc, pickedCover, _ ->
                showCreatePlaylist = false
                scope.launch {
                    runCatching {
                        repo.createLibraryPlaylist(name = name, description = desc, coverUri = pickedCover)
                    }.onSuccess { created ->
                        actionNotice = "Created playlist \"${created.title}\""
                        refreshTick++
                    }.onFailure { err ->
                        actionNotice = err.message ?: "Could not create playlist."
                    }
                }
            },
        )
    }

    editingPlaylist?.let { target ->
        val hasCustomCover = overridesState.overrides[target.id]?.coverUri != null
        PlaylistEditorDialog(
            title = "Edit playlist",
            initialName = target.title,
            initialDescription = target.description,
            initialCoverUrl = target.artworkUrl,
            hasCustomCover = hasCustomCover,
            confirmLabel = "Save",
            onDismiss = { editingPlaylist = null },
            onSubmit = { name, desc, pickedCover, clearCover ->
                editingPlaylist = null
                scope.launch {
                    runCatching {
                        repo.editLibraryPlaylist(
                            playlistId = target.id,
                            name = name,
                            description = desc,
                            coverUri = pickedCover,
                            clearCover = clearCover,
                        )
                    }.onSuccess { res ->
                        actionNotice = res.message
                        refreshTick++
                    }.onFailure { err ->
                        actionNotice = err.message ?: "Could not update playlist."
                    }
                }
            },
        )
    }

    if (showRemoveAllSongDownloadsConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveAllSongDownloadsConfirm = false },
            title = { Text("Remove all song downloads?") },
            text = {
                Text("Remove all $downloadedLibrarySongsCount downloaded song${if (downloadedLibrarySongsCount == 1) "" else "s"} (and their offline lyrics) from your Library songs?")
            },
            confirmButton = {
                Button(onClick = {
                    showRemoveAllSongDownloadsConfirm = false
                    val removed = downloads.removeAll(uniqueLibrarySongs)
                    actionNotice = "Removed $removed download${if (removed == 1) "" else "s"} from Library songs"
                }) { Text("Remove all") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveAllSongDownloadsConfirm = false }) { Text("Cancel") }
            },
        )
    }

    deletingPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            title = { Text("Remove \"${target.title}\"?") },
            text = {
                Text("Sonora will attempt to delete this playlist from your Apple Music library. If Apple's web API restricts deletion, it will be hidden locally in Sonora.")
            },
            confirmButton = {
                Button(onClick = {
                    deletingPlaylist = null
                    scope.launch {
                        runCatching { repo.deleteLibraryPlaylist(target.id) }
                            .onSuccess { res ->
                                actionNotice = res.message
                                refreshTick++
                            }
                            .onFailure { err ->
                                actionNotice = err.message ?: "Could not remove playlist."
                            }
                    }
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Your Library", fontWeight = FontWeight.SemiBold)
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
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                when (selectedTab) {
                                    0 -> PlaylistSortOption.entries.forEach { option ->
                                        val activeSort = settings.libraryPlaylistSort == option
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    option.label,
                                                    fontWeight = if (activeSort) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            trailingIcon = if (activeSort) {
                                                { Icon(Icons.Rounded.Check, contentDescription = "Selected") }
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
                                                    option.label,
                                                    fontWeight = if (activeSort) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            trailingIcon = if (activeSort) {
                                                { Icon(Icons.Rounded.Check, contentDescription = "Selected") }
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
                                                    option.label,
                                                    fontWeight = if (activeSort) FontWeight.SemiBold else FontWeight.Normal,
                                                )
                                            },
                                            trailingIcon = if (activeSort) {
                                                { Icon(Icons.Rounded.Check, contentDescription = "Selected") }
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
                        if (selectedTab == 0) {
                            IconButton(onClick = { showCreatePlaylist = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = "New playlist")
                            }
                        }
                        TopSyncAction(
                            syncing = syncing,
                            onSync = { if (!syncing) refreshTick++ },
                            contentDescription = "Sync library",
                        )
                        if (selectedTab == 1 && uniqueLibrarySongs.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { showSongsMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Songs options")
                                }
                                DropdownMenu(
                                    expanded = showSongsMenu,
                                    onDismissRequest = { showSongsMenu = false },
                                ) {
                                    if (!allLibrarySongsDownloaded) {
                                        DropdownMenuItem(
                                            text = { Text("Download all songs") },
                                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                            onClick = {
                                                showSongsMenu = false
                                                val queued = downloads.enqueueAll(uniqueLibrarySongs)
                                                actionNotice = if (queued > 0) {
                                                    "Queued $queued song${if (queued == 1) "" else "s"} (with lyrics) for download"
                                                } else {
                                                    "All library songs are already downloaded or in progress"
                                                }
                                            },
                                        )
                                    }
                                    if (downloadedLibrarySongsCount > 0) {
                                        val removeLabel = if (allLibrarySongsDownloaded) {
                                            "Remove all downloads"
                                        } else {
                                            "Remove all downloads ($downloadedLibrarySongsCount)"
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
        },
    ) { padding ->
        if (session == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SignInPromptCard(
                        onSignIn = onSignIn,
                        title = "Your Apple Music library",
                        message = "Sign in with your Apple ID to see your playlists, saved songs and albums, then stream or download them.",
                    )
                    EmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Nothing to show yet",
                        message = "Once signed in, your library appears here.",
                    )
                }
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                val tabs = listOf("Playlists", "Songs", "Albums")
                tabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    ) { Text(label, maxLines = 1) }
                }
            }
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
            val library = data
            when {
                loading && library == null -> Box(Modifier.fillMaxSize()) {
                    AppLoading(label = "Loading your library…", modifier = Modifier.align(Alignment.Center))
                }
                error != null && library == null -> Box(Modifier.fillMaxSize()) {
                    ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                }
                library == null -> Unit
                else -> keyedLibraryContent(
                    tab = selectedTab,
                    data = library.copy(
                        playlists = library.playlists.sortedByOption(settings.libraryPlaylistSort),
                        songs = library.songs.sortedByOption(settings.librarySongSort),
                        albums = library.albums.sortedByOption(settings.libraryAlbumSort),
                    ),
                    playback = playback,
                    downloads = downloads,
                    playbackState = playbackState,
                    offline = offline,
                    active = active,
                    hiddenCount = overridesState.hiddenIds.size,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenAlbum = onOpenAlbum,
                    onCreatePlaylist = { showCreatePlaylist = true },
                    onDownloadPlaylist = { playlist ->
                        actionNotice = "Preparing \"${playlist.title}\" for download…"
                        scope.launch {
                            runCatching { repo.loadPlaylist(playlist.id, library = true, force = false) }
                                .onSuccess { detail ->
                                    val queued = downloads.enqueueAll(detail.tracks)
                                    actionNotice = when {
                                        detail.tracks.isEmpty() -> "No tracks in \"${playlist.title}\""
                                        queued > 0 -> "Queued $queued song${if (queued == 1) "" else "s"} from \"${playlist.title}\""
                                        else -> "All songs in \"${playlist.title}\" are already downloaded"
                                    }
                                }
                                .onFailure { err ->
                                    actionNotice = err.message ?: "Could not load playlist tracks for download."
                                }
                        }
                    },
                    onRemovePlaylistDownloads = { playlist ->
                        scope.launch {
                            runCatching { repo.loadPlaylist(playlist.id, library = true, force = false) }
                                .onSuccess { detail ->
                                    val removed = downloads.removeAll(detail.tracks)
                                    actionNotice = if (removed > 0) {
                                        "Removed $removed download${if (removed == 1) "" else "s"} from \"${playlist.title}\""
                                    } else {
                                        "No downloaded songs in \"${playlist.title}\""
                                    }
                                }
                                .onFailure { err ->
                                    actionNotice = err.message ?: "Could not check playlist downloads."
                                }
                        }
                    },
                    onEditPlaylist = { editingPlaylist = it },
                    onDeletePlaylist = { deletingPlaylist = it },
                    onAddSongToPlaylist = { addToPlaylistTrack = it },
                    onAboutSong = { aboutSongTrack = it },
                    onRemoveSongDownload = { track ->
                        downloads.remove(track.stableKey)
                        actionNotice = "Removed download for \"${track.title}\""
                    },
                    onRestoreHidden = {
                        repo.restoreHiddenPlaylists()
                        refreshTick++
                    },
                    listState = listState,
                    syncing = syncing,
                    syncError = syncError,
                    onSync = { if (!syncing) refreshTick++ },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun keyedLibraryContent(
    tab: Int,
    data: LibraryData,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    playbackState: com.sonora.music.playback.PlaybackUiState,
    offline: List<com.sonora.music.core.OfflineTrack>,
    active: Map<String, com.sonora.music.download.DownloadProgress>,
    hiddenCount: Int,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onCreatePlaylist: () -> Unit,
    onDownloadPlaylist: (Playlist) -> Unit,
    onRemovePlaylistDownloads: (Playlist) -> Unit,
    onEditPlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    onAddSongToPlaylist: (Track) -> Unit,
    onAboutSong: (Track) -> Unit,
    onRemoveSongDownload: (Track) -> Unit,
    onRestoreHidden: () -> Unit,
    listState: LazyListState,
    syncing: Boolean,
    syncError: String?,
    onSync: () -> Unit,
) {
    val bottomOverlayPadding = LocalBottomOverlayPadding.current
    PullToRefreshBox(
        isRefreshing = syncing,
        onRefresh = { if (!syncing) onSync() },
        modifier = Modifier.fillMaxSize(),
    ) {
        when (tab) {
            0 -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomOverlayPadding + 16.dp),
            ) {
                if (syncError != null) {
                    item(key = "library-playlists-error") {
                        TopSyncErrorBanner(error = syncError, onRetry = { if (!syncing) onSync() })
                    }
                }
                item(key = "library-playlists-new") {
                    FilledTonalButton(
                        onClick = onCreatePlaylist,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create new playlist")
                    }
                }
                if (data.playlists.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "No library playlists",
                            message = "Create a playlist above or save one to your Apple Music library.",
                        )
                    }
                }
                itemsIndexed(data.playlists, key = { index, p -> "${p.id}-$index" }) { _, playlist ->
                    LibraryPlaylistRow(
                        playlist = playlist,
                        onClick = { onOpenPlaylist(playlist) },
                        onDownload = { onDownloadPlaylist(playlist) },
                        onRemoveDownloads = { onRemovePlaylistDownloads(playlist) },
                        onEdit = { onEditPlaylist(playlist) },
                        onDelete = { onDeletePlaylist(playlist) },
                    )
                }
                if (hiddenCount > 0) {
                    item(key = "library-playlists-restore-hidden") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(onClick = onRestoreHidden) {
                                Text("Restore $hiddenCount hidden playlist${if (hiddenCount == 1) "" else "s"}")
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomOverlayPadding + 16.dp),
            ) {
                if (syncError != null) {
                    item(key = "library-songs-error") {
                        TopSyncErrorBanner(error = syncError, onRetry = { if (!syncing) onSync() })
                    }
                }
                if (data.songs.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "No saved songs",
                            message = "Songs added to your library will be listed here.",
                        )
                    }
                }
                itemsIndexed(data.songs, key = { index, t -> "${t.stableKey}-$index" }) { index, track ->
                    val isCurrent = playbackState.nowPlaying?.track?.stableKey == track.stableKey
                    val dlState = computeDownloadState(track, offline, active)
                    val isOffline = dlState == TrackDownloadState.OFFLINE_FULL || dlState == TrackDownloadState.OFFLINE_PREVIEW
                    var trackMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && playbackState.isPlaying,
                            onClick = { playback.playQueue(data.songs, index, origin = PlaybackOrigin.LibrarySongsOrigin) },
                            downloadState = dlState,
                            downloadProgress = computeDownloadProgress(track, active),
                            downloadQualityTag = computeDownloadQualityTag(track, offline),
                            onDownload = { handleTrackDownload(track, downloads, offline, active) },
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        Box {
                            IconButton(
                                onClick = { trackMenuOpen = true },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "Track options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = trackMenuOpen,
                                onDismissRequest = { trackMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("About song") },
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
                                                    TrackDownloadState.FAILED -> "Retry download"
                                                    TrackDownloadState.OFFLINE_PREVIEW -> "Download full song & lyrics"
                                                    else -> "Download song & lyrics"
                                                },
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                        onClick = {
                                            trackMenuOpen = false
                                            handleTrackDownload(track, downloads, offline, active)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Add to playlist") },
                                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                                    onClick = {
                                        trackMenuOpen = false
                                        onAddSongToPlaylist(track)
                                    },
                                )
                                if (isOffline) {
                                    RemoveDownloadMenuItem(
                                        text = "Remove download",
                                        onClick = {
                                            trackMenuOpen = false
                                            onRemoveSongDownload(track)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomOverlayPadding + 16.dp),
            ) {
                if (syncError != null) {
                    item(key = "library-albums-error") {
                        TopSyncErrorBanner(error = syncError, onRetry = { if (!syncing) onSync() })
                    }
                }
                if (data.albums.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Album,
                            title = "No saved albums",
                            message = "Albums added to your Apple Music library will appear here.",
                        )
                    }
                }
                itemsIndexed(data.albums, key = { index, a -> "${a.id}-$index" }) { _, album ->
                    SimpleLibraryRow(
                        title = album.title,
                        subtitle = listOf(album.artist, album.trackCount.takeIf { it > 0 }?.let { "$it tracks" })
                            .filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                        artworkUrl = album.artworkUrl,
                        onClick = { onOpenAlbum(album) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownloads: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val subtitle = listOf(
        playlist.curator.takeIf { it.isNotBlank() },
        playlist.trackCount.takeIf { it > 0 }?.let { "$it tracks" },
    ).filterNotNull().joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            url = playlist.artworkUrl,
            contentDescription = playlist.title,
            modifier = Modifier.size(60.dp),
            shape = RoundedCornerShape(14.dp),
            icon = Icons.Rounded.Album,
            iconSize = 24.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(playlist.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist options")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Download entire playlist") },
                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onDownload()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Edit playlist & cover") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Remove playlist") },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
                RemoveDownloadMenuItem(
                    text = "Remove all downloads",
                    onClick = {
                        menuOpen = false
                        onRemoveDownloads()
                    },
                )
            }
        }
    }
}

@Composable
private fun SimpleLibraryRow(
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
        Artwork(
            url = artworkUrl,
            contentDescription = title,
            modifier = Modifier.size(60.dp),
            shape = RoundedCornerShape(14.dp),
            icon = Icons.Rounded.Album,
            iconSize = 24.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
