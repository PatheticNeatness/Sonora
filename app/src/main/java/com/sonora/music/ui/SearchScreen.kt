package com.sonora.music.ui

import com.sonora.music.core.downloadIndex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.Artist
import com.sonora.music.core.Playlist
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.SearchData
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    prefs: AppPrefs,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingTerm by remember { mutableStateOf("") }
    var searchedTerm by remember { mutableStateOf("") }
    var searchTick by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<SearchData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var artworkLookupTrack by remember { mutableStateOf<com.sonora.music.core.Track?>(null) }
    val recentSearches by prefs.recentSearches.collectAsStateWithLifecycle()
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val active by downloads.active.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val checkLicenses = rememberLicenseCheck(downloads, signedIn, onSignIn)

    fun submit(term: String) {
        val clean = term.trim()
        if (clean.isBlank()) return
        pendingTerm = clean
        searchedTerm = clean
        searchTick++
        focusManager.clearFocus()
        scope.launch { prefs.addRecentSearch(clean) }
    }

    LaunchedEffect(searchTick) {
        if (searchTick == 0 || pendingTerm.isBlank()) return@LaunchedEffect
        loading = true
        error = null
        runUiCatching { repo.search(pendingTerm) }
            .onSuccess { results = it; error = null }
            .onFailure { failure ->
                error = friendlyLoadMessage(failure, "Search failed.", strings)
            }
        loading = false
    }

    val bottomOverlayPadding = LocalBottomOverlayPadding.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(title = { Text(strings.tabSearch, fontWeight = FontWeight.SemiBold) })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .dismissKeyboardOnScroll()
                .dismissKeyboardOnTapOutside(),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = {
                    Text(
                        text = strings.searchPlaceholder,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.clearSearch)
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(query) }),
            )
            when {
                loading -> Box(Modifier.fillMaxSize()) {
                    AppLoading(label = strings.searchingAppleMusic, modifier = Modifier.align(Alignment.Center))
                }
                error != null -> Box(Modifier.fillMaxSize()) {
                    ErrorState(
                        message = error.orEmpty(),
                        onRetry = { if (pendingTerm.isNotBlank()) searchTick++ },
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                results == null && searchedTerm.isBlank() -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomOverlayPadding + 16.dp),
                ) {
                    if (recentSearches.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    strings.recentSearches,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { prefs.clearRecentSearches() }) { Text(strings.clear) }
                            }
                        }
                        item {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                recentSearches.forEach { term ->
                                    AssistChip(
                                        onClick = {
                                            query = term
                                            submit(term)
                                        },
                                        label = { Text(term) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.searchAppleMusicTitle,
                            message = strings.searchAppleMusicMessage,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
                results != null -> SearchResults(
                    data = results!!,
                    searchTerm = searchedTerm,
                    repo = repo,
                    playback = playback,
                    downloads = downloads,
                    offline = offline,
                    active = active,
                    signedIn = signedIn,
                    onSignIn = onSignIn,
                    onOpenPlaylist = { focusManager.clearFocus(); onOpenPlaylist(it) },
                    onOpenAlbum = { focusManager.clearFocus(); onOpenAlbum(it) },
                    onOpenArtist = { focusManager.clearFocus(); onOpenArtist(it) },
                    onArtworkLookup = { artworkLookupTrack = it },
                    onFixLicense = { track -> checkLicenses { listOf(track) } },
                )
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
private fun SearchResults(
    data: SearchData,
    searchTerm: String,
    repo: MusicRepository,
    playback: PlaybackCoordinator,
    downloads: DownloadRepository,
    offline: List<com.sonora.music.core.OfflineTrack>,
    active: Map<String, com.sonora.music.download.DownloadProgress>,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onArtworkLookup: (com.sonora.music.core.Track) -> Unit,
    onFixLicense: (com.sonora.music.core.Track) -> Unit,
) {
    val bottomOverlayPadding = LocalBottomOverlayPadding.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggle(repo, signedIn, onSignIn)

    LaunchedEffect(data.songs, signedIn) {
        if (signedIn && data.songs.isNotEmpty()) {
            repo.refreshSongFavorites(data.songs.take(15))
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomOverlayPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (data.songs.isNotEmpty()) {
            item { SectionHeader(title = strings.songs) }
            itemsIndexed(
                data.songs.take(8),
                key = { index, t -> "song-${t.stableKey}-$index" },
                contentType = { _, _ -> "track" },
            ) { index, track ->
                val isCurrent = activeTrackKey == track.stableKey
                TrackRow(
                    track = offlineDisplayTrack(track, offlineByKey),
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && isTrackPlaying,
                    onClick = { playback.playQueue(data.songs, index) },
                    downloadState = computeDownloadState(track, offlineByKey, active),
                    downloadProgress = computeDownloadProgress(track, active),
                    downloadQualityTag = computeDownloadQualityTag(track, offlineByKey),
                    onDownload = {
                        handleTrackDownload(track, downloads, offline, active, strings) {
                            AppNoticeBus.show(it, long = true)
                        }
                    },
                    onRemoveDownload = { downloads.remove(track) },
                    onArtworkLookup = { onArtworkLookup(track) },
                    onFixLicense = { onFixLicense(track) },
                    isFavorited = track.stableKey in favoriteKeys,
                    onToggleFavorite = { toggleFavorite(track) },
                    onMenuOpened = { if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(track)) } },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        if (data.albums.isNotEmpty()) {
            item { SectionHeader(title = strings.albums) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(data.albums, key = { index, album -> "album-${album.id}-$index" }) { _, album ->
                        AlbumCard(album = album, onClick = { onOpenAlbum(album) })
                    }
                }
            }
        }
        if (data.playlists.isNotEmpty()) {
            item { SectionHeader(title = strings.playlists) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(data.playlists, key = { index, playlist -> "playlist-${playlist.id}-$index" }) { _, playlist ->
                        PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                    }
                }
            }
        }
        if (data.artists.isNotEmpty()) {
            item { SectionHeader(title = strings.artists) }
            itemsIndexed(data.artists, key = { index, artist -> "artist-${artist.id}-$index" }) { _, artist ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenArtist(artist) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Artwork(
                        url = artist.artworkUrl,
                        contentDescription = artist.name,
                        modifier = Modifier.size(52.dp),
                        sizePx = 200,
                        shape = CircleShape,
                        icon = Icons.Rounded.Person,
                        iconSize = 24.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(artist.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(strings.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (data.songs.isEmpty() && data.albums.isEmpty() && data.playlists.isEmpty() && data.artists.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Album,
                    title = strings.noResultsFor(searchTerm),
                    message = strings.noResultsHint,
                )
            }
        }
    }
}
