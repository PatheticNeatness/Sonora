package com.sonora.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Playlist
import com.sonora.music.data.LibraryData
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    session: AppleSession?,
    storefront: String,
    onSignIn: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
) {
    val token = session?.mediaUserToken
    val cached = remember(token) { if (token != null) repo.peekLibrary() else null }
    var data by remember(token) { mutableStateOf(cached) }
    var loading by remember(token) { mutableStateOf(token != null && cached == null) }
    var error by remember(token) { mutableStateOf<String?>(null) }
    var syncing by remember(token) { mutableStateOf(false) }
    var syncError by remember(token) { mutableStateOf<String?>(null) }
    var refreshTick by remember(token) { mutableIntStateOf(0) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val listState = remember(selectedTab) { LazyListState() }
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val active by downloads.active.collectAsStateWithLifecycle()
    val playbackState by playback.state.collectAsStateWithLifecycle()

    LaunchedEffect(token, refreshTick) {
        if (token == null) {
            data = null
            error = null
            syncing = false
            loading = false
            return@LaunchedEffect
        }
        val force = refreshTick > 0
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
    PeriodicSync(MusicRepository.SYNC_INTERVAL_MS, enabled = token != null && data != null) {
        refreshTick++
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
                        TopSyncAction(
                            syncing = syncing,
                            onSync = { if (!syncing) refreshTick++ },
                            contentDescription = "Sync library",
                        )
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
                    data = library,
                    playback = playback,
                    downloads = downloads,
                    playbackState = playbackState,
                    offline = offline,
                    active = active,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenAlbum = onOpenAlbum,
                    onRetry = { refreshTick++ },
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
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onRetry: () -> Unit,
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
                if (data.playlists.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.LibraryMusic,
                            title = "No library playlists",
                            message = "Playlists saved to your Apple Music library will show up here.",
                        )
                    }
                }
                itemsIndexed(data.playlists, key = { index, p -> "${p.id}-$index" }) { _, playlist ->
                    SimpleLibraryRow(
                        title = playlist.title,
                        subtitle = listOf(
                            playlist.curator.takeIf { it.isNotBlank() },
                            playlist.trackCount.takeIf { it > 0 }?.let { "$it tracks" },
                        ).filterNotNull().joinToString(" · "),
                        artworkUrl = playlist.artworkUrl,
                        onClick = { onOpenPlaylist(playlist) },
                    )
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
                    TrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        onClick = { playback.playQueue(data.songs, index) },
                        downloadState = computeDownloadState(track, offline, active),
                        onDownload = { handleTrackDownload(track, downloads, offline, active) },
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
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
