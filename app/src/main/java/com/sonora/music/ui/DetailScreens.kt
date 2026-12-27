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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.Playlist
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.Track
import com.sonora.music.data.ArtistDetail
import com.sonora.music.data.ChartsData
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    ReleaseScreen(
        title = playlist.title,
        loadKey = "playlist:${playlist.isLibrary}:${playlist.id}",
        initial = repo.peekPlaylist(playlist.id, playlist.isLibrary),
        load = { force -> repo.loadPlaylist(playlist.id, playlist.isLibrary, force) },
        playback = playback,
        downloads = downloads,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    album: Album,
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    ReleaseScreen(
        title = album.title,
        loadKey = "album:${album.isLibrary}:${album.id}",
        initial = repo.peekAlbum(album.id, album.isLibrary),
        load = { force -> repo.loadAlbum(album.id, album.isLibrary, force) },
        playback = playback,
        downloads = downloads,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseScreen(
    title: String,
    loadKey: String,
    initial: ReleaseDetail?,
    load: suspend (force: Boolean) -> ReleaseDetail,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    var detail by remember(loadKey) { mutableStateOf(initial) }
    var loading by remember(loadKey) { mutableStateOf(initial == null) }
    var error by remember(loadKey) { mutableStateOf<String?>(null) }
    var syncing by remember(loadKey) { mutableStateOf(false) }
    var syncError by remember(loadKey) { mutableStateOf<String?>(null) }
    var refreshTick by remember(loadKey) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val playbackState by playback.state.collectAsStateWithLifecycle()
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val active by downloads.active.collectAsStateWithLifecycle()

    LaunchedEffect(loadKey, refreshTick) {
        val force = refreshTick > 0
        if (detail == null) loading = true
        if (force) {
            syncing = true
            syncError = null
        }
        error = null
        runCatching { load(force) }
            .onSuccess { detail = it; syncError = null }
            .onFailure {
                val message = it.message ?: "Could not load this release."
                if (detail == null) error = message else syncError = message
            }
        loading = false
        syncing = false
    }
    PeriodicSync(MusicRepository.SYNC_INTERVAL_MS, enabled = detail != null) {
        refreshTick++
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasMiniPlayer = playbackState.nowPlaying != null
    val listBottomPadding = navBottom + if (hasMiniPlayer) 96.dp else 28.dp

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(detail?.title ?: title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (detail != null) {
                        TopSyncAction(
                            syncing = syncing,
                            onSync = { if (!syncing) refreshTick++ },
                            contentDescription = "Sync playlist",
                        )
                    }
                },
            )
        },
    ) { padding ->
        val release = detail
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && release == null -> AppLoading(label = "Loading tracks…", modifier = Modifier.align(Alignment.Center))
                error != null && release == null -> ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                release == null -> Unit
                else -> PullToRefreshBox(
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
                            item(key = "release-sync-error") {
                                TopSyncErrorBanner(error = syncError.orEmpty(), onRetry = { if (!syncing) refreshTick++ })
                            }
                        }
                        item {
                            ReleaseHeader(
                                detail = release,
                                onPlay = { if (release.tracks.isNotEmpty()) playback.playQueue(release.tracks, 0) },
                                onShuffle = {
                                    if (release.tracks.isNotEmpty()) playback.playQueue(release.tracks.shuffled(), 0)
                                },
                            )
                        }
                        if (release.tracks.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = Icons.Rounded.Album,
                                    title = "No playable tracks",
                                    message = "This release did not include any tracks Apple can play in this storefront.",
                                )
                            }
                        }
                        itemsIndexed(release.tracks, key = { index, track -> "${track.stableKey}-$index" }) { index, track ->
                            val isCurrent = playbackState.nowPlaying?.track?.stableKey == track.stableKey
                            TrackRow(
                                track = track,
                                trailingNumber = index + 1,
                                showArtwork = true,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && playbackState.isPlaying,
                                onClick = { playback.playQueue(release.tracks, index) },
                                downloadState = computeDownloadState(track, offline, active),
                                onDownload = { handleTrackDownload(track, downloads, offline, active) },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
            if (hasMiniPlayer) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                ) {
                    MiniPlayerBar(
                        state = playbackState,
                        onOpen = onOpenNowPlaying,
                        onTogglePlay = { playback.togglePlayPause() },
                        onNext = { playback.next() },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseHeader(
    detail: ReleaseDetail,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = detail.artworkUrl ?: detail.tracks.firstNotNullOfOrNull { it.artworkUrl },
                contentDescription = detail.title,
                modifier = Modifier.size(120.dp),
                shape = RoundedCornerShape(24.dp),
                sizePx = 500,
                icon = Icons.Rounded.Album,
                iconSize = 36.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(detail.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (detail.artist.isNotBlank()) {
                    Text(detail.artist, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val meta = buildList {
                    if (detail.trackCount > 0) add("${detail.trackCount} tracks")
                    if (detail.genre.isNotBlank()) add(detail.genre)
                    if (detail.releaseDate.length >= 4) add(detail.releaseDate.take(4))
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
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
            Button(onClick = onPlay, enabled = detail.tracks.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(6.dp))
                Text("Play")
            }
            FilledTonalButton(onClick = onShuffle, enabled = detail.tracks.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(6.dp))
                Text("Shuffle")
            }
        }
    }
}

fun handleTrackDownload(
    track: Track,
    downloads: DownloadRepository,
    offline: List<com.sonora.music.core.OfflineTrack>,
    active: Map<String, com.sonora.music.download.DownloadProgress>,
) {
    when (computeDownloadState(track, offline, active)) {
        TrackDownloadState.NONE -> downloads.enqueue(track)
        TrackDownloadState.FAILED -> downloads.retry(track)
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
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
) {
    val title = when (type) {
        "songs" -> "Top Songs"
        "albums" -> "Top Albums"
        else -> "Top Playlists"
    }
    val cached = remember(type) { repo.peekCharts(type) }
    var data by remember(type) { mutableStateOf(cached) }
    var loading by remember(type) { mutableStateOf(cached == null) }
    var error by remember(type) { mutableStateOf<String?>(null) }
    var syncing by remember(type) { mutableStateOf(false) }
    var syncError by remember(type) { mutableStateOf<String?>(null) }
    var refreshTick by remember(type) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val active by downloads.active.collectAsStateWithLifecycle()
    val playbackState by playback.state.collectAsStateWithLifecycle()

    LaunchedEffect(type, refreshTick) {
        val force = refreshTick > 0
        if (data == null) loading = true
        if (force) {
            syncing = true
            syncError = null
        }
        error = null
        runCatching { repo.loadCharts(type, force = force) }
            .onSuccess { data = it; syncError = null }
            .onFailure {
                val message = it.message ?: "Could not load charts."
                if (data == null) error = message else syncError = message
            }
        loading = false
        syncing = false
    }
    PeriodicSync(MusicRepository.SYNC_INTERVAL_MS, enabled = data != null) {
        refreshTick++
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasMiniPlayer = playbackState.nowPlaying != null
    val listBottomPadding = navBottom + if (hasMiniPlayer) 96.dp else 28.dp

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
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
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
                loading && charts == null -> AppLoading(label = "Loading chart…", modifier = Modifier.align(Alignment.Center))
                error != null && charts == null -> ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                charts == null -> Unit
                else -> PullToRefreshBox(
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
                            "songs" -> itemsIndexed(charts.songs, key = { index, t -> "${t.stableKey}-$index" }) { index, track ->
                                val isCurrent = playbackState.nowPlaying?.track?.stableKey == track.stableKey
                                TrackRow(
                                    track = track,
                                    trailingNumber = index + 1,
                                    showArtwork = true,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && playbackState.isPlaying,
                                    onClick = { playback.playQueue(charts.songs, index) },
                                    downloadState = computeDownloadState(track, offline, active),
                                    onDownload = { handleTrackDownload(track, downloads, offline, active) },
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
                                    title = "Chart is empty",
                                    message = "Apple Music returned no items for this chart in the selected storefront.",
                                )
                            }
                        }
                    }
                }
            }
            if (hasMiniPlayer) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                ) {
                    MiniPlayerBar(
                        state = playbackState,
                        onOpen = onOpenNowPlaying,
                        onTogglePlay = { playback.togglePlayPause() },
                        onNext = { playback.next() },
                    )
                }
            }
        }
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
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
) {
    var detail by remember(artistId) { mutableStateOf<ArtistDetail?>(null) }
    var loading by remember(artistId) { mutableStateOf(true) }
    var syncing by remember(artistId) { mutableStateOf(false) }
    var error by remember(artistId) { mutableStateOf<String?>(null) }
    var refreshTick by remember(artistId) { mutableIntStateOf(0) }
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val active by downloads.active.collectAsStateWithLifecycle()
    val playbackState by playback.state.collectAsStateWithLifecycle()

    LaunchedEffect(artistId, refreshTick) {
        val force = refreshTick > 0
        if (detail == null) loading = true
        if (force) syncing = true
        error = null
        runCatching { repo.loadArtist(artistId) }
            .onSuccess { detail = it }
            .onFailure { error = it.message ?: "Could not load this artist." }
        loading = false
        syncing = false
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasMiniPlayer = playbackState.nowPlaying != null
    val listBottomPadding = navBottom + if (hasMiniPlayer) 96.dp else 28.dp

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(detail?.artist?.name ?: initialName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    TopSyncAction(
                        syncing = syncing,
                        onSync = { if (!syncing) refreshTick++ },
                        contentDescription = "Sync artist",
                    )
                },
            )
        },
    ) { padding ->
        val info = detail
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && info == null -> AppLoading(label = "Loading artist…", modifier = Modifier.align(Alignment.Center))
                error != null && info == null -> ErrorState(error.orEmpty(), onRetry = { refreshTick++ }, modifier = Modifier.align(Alignment.Center))
                info == null -> Unit
                else -> PullToRefreshBox(
                    isRefreshing = syncing,
                    onRefresh = { if (!syncing) refreshTick++ },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                    ) {
                        if (error != null) {
                            item(key = "artist-sync-error") {
                                TopSyncErrorBanner(error = error.orEmpty(), onRetry = { if (!syncing) refreshTick++ })
                            }
                        }
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Artwork(
                                    url = info.artist.artworkUrl,
                                    contentDescription = info.artist.name,
                                    modifier = Modifier.size(140.dp),
                                    shape = CircleShape,
                                    sizePx = 600,
                                    iconSize = 44.dp,
                                )
                                Text(info.artist.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                                if (info.topSongs.isNotEmpty()) {
                                    Button(onClick = { playback.playQueue(info.topSongs, 0) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Play top songs")
                                    }
                                }
                            }
                        }
                        if (info.topSongs.isNotEmpty()) {
                            item { SectionHeader(title = "Top Songs") }
                            itemsIndexed(info.topSongs, key = { index, t -> "${t.stableKey}-$index" }) { index, track ->
                                val isCurrent = playbackState.nowPlaying?.track?.stableKey == track.stableKey
                                TrackRow(
                                    track = track,
                                    trailingNumber = index + 1,
                                    showArtwork = true,
                                    isCurrent = isCurrent,
                                    isPlaying = isCurrent && playbackState.isPlaying,
                                    onClick = { playback.playQueue(info.topSongs, index) },
                                    downloadState = computeDownloadState(track, offline, active),
                                    onDownload = { handleTrackDownload(track, downloads, offline, active) },
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                        if (info.albums.isNotEmpty()) {
                            item { SectionHeader(title = "Albums") }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(info.albums, key = { it.id }) { album ->
                                        AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                                    }
                                }
                            }
                        }
                        if (info.topSongs.isEmpty() && info.albums.isEmpty()) {
                            item {
                                EmptyState(
                                    icon = Icons.Rounded.Album,
                                    title = "Nothing here yet",
                                    message = "Apple Music did not return songs or albums for this artist.",
                                )
                            }
                        }
                    }
                }
            }
            if (hasMiniPlayer) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                ) {
                    MiniPlayerBar(
                        state = playbackState,
                        onOpen = onOpenNowPlaying,
                        onTogglePlay = { playback.togglePlayPause() },
                        onNext = { playback.next() },
                    )
                }
            }
        }
    }
}
