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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Artist
import com.sonora.music.core.Playlist
import com.sonora.music.data.HomeData
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    session: AppleSession?,
    storefront: String,
    onSignIn: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenCharts: (String) -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val cacheKey = "${session?.mediaUserToken.orEmpty()}:$storefront"
    val cached = remember(cacheKey) { repo.peekHome() }
    var data by remember(cacheKey) { mutableStateOf(cached) }
    var loading by remember(cacheKey) { mutableStateOf(cached == null) }
    var syncing by remember(cacheKey) { mutableStateOf(false) }
    var error by remember(cacheKey) { mutableStateOf<String?>(null) }
    var refreshTick by remember(cacheKey) { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var artworkLookupTrack by remember { mutableStateOf<com.sonora.music.core.Track?>(null) }
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offline) { offline.associateBy { it.track.stableKey } }
    val active by downloads.active.collectAsStateWithLifecycle()
    val activeTrackState by remember(playback) {
        playback.state
            .map { it.nowPlaying?.track?.stableKey to it.isPlaying }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = playback.state.value.nowPlaying?.track?.stableKey to playback.state.value.isPlaying,
    )
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val signedIn = session != null
    val hasPersonalizedHome = signedIn && !data?.shelves.isNullOrEmpty()

    LaunchedEffect(refreshTick, session?.mediaUserToken, storefront) {
        val force = refreshTick > 0
        if (data == null) loading = true
        if (force) syncing = true
        error = null
        runUiCatching { repo.loadHome(force = force) }
            .onSuccess { data = it; error = null }
            .onFailure { failure ->
                if (!isSilentNetworkFailure(context, failure)) {
                    if (data == null) {
                        error = friendlyLoadMessage(failure, "Could not load Home.", strings)
                    } else {
                        error = null
                        showTransientLoadFailure(context, failure, "Could not load Home.", strings)
                    }
                }
            }
        loading = false
        syncing = false
    }
    BackgroundCacheVerifier(
        intervalMs = MusicRepository.VERIFY_INTERVAL_MS,
        enabled = data != null && !loading && !syncing,
    ) {
        repo.verifyHomeIfStale()?.let { updated -> data = updated }
    }

    val bottomOverlayPadding = LocalBottomOverlayPadding.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Sonora", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasPersonalizedHome) {
                                "${strings.listenNow} · ${storefrontName(storefront)}"
                            } else {
                                "${strings.appleMusicCharts} · ${storefrontName(storefront)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    TopSyncAction(
                        syncing = syncing,
                        onSync = { if (!syncing) refreshTick++ },
                        contentDescription = if (hasPersonalizedHome) strings.syncHome else strings.syncCharts,
                    )
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            shape = RoundedCornerShape(24.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 4.dp,
                            shadowElevation = 8.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(232.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            showMenu = false
                                            onOpenSettings()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Settings,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.settings,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = strings.settingsSubtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (!signedIn) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                showMenu = false
                                                onSignIn()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AccountCircle,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = strings.signIn,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = strings.signInSubtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                            modifier = Modifier.size(18.dp),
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
        val home = data
        when {
            loading && home == null -> Box(Modifier.fillMaxSize().padding(padding)) {
                AppLoading(label = strings.loadingHome, modifier = Modifier.align(Alignment.Center))
            }
            error != null && home == null -> Box(Modifier.fillMaxSize().padding(padding)) {
                ErrorState(
                    message = error.orEmpty(),
                    onRetry = { refreshTick++ },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            home == null -> Unit
            else -> PullToRefreshBox(
                isRefreshing = syncing,
                onRefresh = { if (!syncing) refreshTick++ },
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = bottomOverlayPadding + 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!signedIn) {
                        item {
                            SignInPromptCard(
                                onSignIn = onSignIn,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (error != null) {
                        item {
                            TopSyncErrorBanner(
                                error = error.orEmpty(),
                                onRetry = { refreshTick++ },
                            )
                        }
                    }
                    if (signedIn && home.shelves.isNotEmpty()) {
                        home.shelves.forEach { shelf ->
                            item(key = "shelf-title-${shelf.id}") {
                                SectionHeader(title = shelf.title)
                            }
                            item(key = "shelf-row-${shelf.id}") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(
                                        shelf.items,
                                        key = { index, item ->
                                            "shelf-${shelf.id}-$index-${item.album?.id ?: item.playlist?.id.orEmpty()}"
                                        },
                                    ) { _, item ->
                                        val album = item.album
                                        val playlist = item.playlist
                                        when {
                                            album != null -> AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                                            playlist != null -> PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val topSongs = home.topSongs
                    if (topSongs.isNotEmpty()) {
                        item {
                            HeroSongCard(
                                track = offlineDisplayTrack(topSongs.first(), offlineByKey),
                                downloadState = computeDownloadState(topSongs.first(), offlineByKey, active),
                                downloadProgress = computeDownloadProgress(topSongs.first(), active),
                                onPlay = { playback.playQueue(topSongs, 0) },
                                onDownload = { handleTrackDownload(topSongs.first(), downloads, offline, active) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        item {
                            SectionHeader(title = strings.topSongs, onSeeAll = { onOpenCharts("songs") })
                        }
                        val chartRows = topSongs.drop(1).take(6)
                        itemsIndexed(
                            chartRows,
                            key = { index, track ->
                                val first = chartRows.indexOfFirst { it.stableKey == track.stableKey }
                                if (first == index) "top-${track.stableKey}" else "top-${track.stableKey}-$index"
                            },
                            contentType = { _, _ -> "track" },
                        ) { index, track ->
                            val isCurrent = activeTrackKey == track.stableKey
                            TrackRow(
                                track = offlineDisplayTrack(track, offlineByKey),
                                trailingNumber = index + 2,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isTrackPlaying,
                                onClick = { playback.playQueue(topSongs, index + 1) },
                                downloadState = computeDownloadState(track, offlineByKey, active),
                                downloadProgress = computeDownloadProgress(track, active),
                                downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                                onDownload = { handleTrackDownload(track, downloads, offline, active) },
                                onRemoveDownload = { downloads.remove(track.stableKey) },
                                onArtworkLookup = { artworkLookupTrack = track },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    if (home.topAlbums.isNotEmpty()) {
                        item { SectionHeader(title = strings.topAlbums, onSeeAll = { onOpenCharts("albums") }) }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(home.topAlbums, key = { index, album -> "album-${album.id}-$index" }) { _, album ->
                                    AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                                }
                            }
                        }
                    }
                    if (home.topPlaylists.isNotEmpty()) {
                        item { SectionHeader(title = strings.topPlaylists, onSeeAll = { onOpenCharts("playlists") }) }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(home.topPlaylists, key = { index, playlist -> "playlist-${playlist.id}-$index" }) { _, playlist ->
                                    PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                                }
                            }
                        }
                    }
                    if (signedIn && home.recentlyPlayed.isNotEmpty()) {
                        item { SectionHeader(title = strings.recentlyPlayed) }
                        val recentTracks = home.recentlyPlayed.take(6)
                        itemsIndexed(
                            recentTracks,
                            key = { index, track ->
                                val first = recentTracks.indexOfFirst { it.stableKey == track.stableKey }
                                if (first == index) "recent-${track.stableKey}" else "recent-${track.stableKey}-$index"
                            },
                            contentType = { _, _ -> "track" },
                        ) { _, track ->
                            val isCurrent = activeTrackKey == track.stableKey
                            TrackRow(
                                track = offlineDisplayTrack(track, offlineByKey),
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isTrackPlaying,
                                onClick = { playback.playTrack(track, home.recentlyPlayed) },
                                downloadState = computeDownloadState(track, offlineByKey, active),
                                downloadProgress = computeDownloadProgress(track, active),
                                downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                                onDownload = { handleTrackDownload(track, downloads, offline, active) },
                                onRemoveDownload = { downloads.remove(track.stableKey) },
                                onArtworkLookup = { artworkLookupTrack = track },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    if (signedIn && home.libraryPlaylists.isNotEmpty()) {
                        item { SectionHeader(title = strings.yourLibrary) }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(home.libraryPlaylists, key = { index, playlist -> "lib-${playlist.id}-$index" }) { _, playlist ->
                                    PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                                }
                            }
                        }
                    }
                    if (topSongs.isEmpty() && home.topAlbums.isEmpty() && home.topPlaylists.isEmpty() && home.shelves.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.Album,
                                title = strings.noChartsYet,
                                message = strings.noChartsMessage,
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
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
fun HeroSongCard(
    track: com.sonora.music.core.Track,
    downloadState: TrackDownloadState,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    downloadProgress: Float? = null,
) {
    val strings = LocalStrings.current
    Card(
        modifier = modifier.fillMaxWidth().clickable(onClick = onPlay),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Artwork(
                    url = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(132.dp),
                    shape = RoundedCornerShape(26.dp),
                    sizePx = 500,
                    iconSize = 40.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.chartRankOne,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPlay, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.playFullChart)
                }
                TrackDownloadButton(state = downloadState, onClick = onDownload, progress = downloadProgress)
            }
        }
    }
}

@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 152.dp,
) {
    Column(
        modifier = modifier.width(width).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(4.dp),
    ) {
        Artwork(
            url = album.artworkUrl,
            contentDescription = album.title,
            modifier = Modifier.fillMaxWidth().height(width),
            shape = RoundedCornerShape(22.dp),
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
        Text(
            text = album.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
