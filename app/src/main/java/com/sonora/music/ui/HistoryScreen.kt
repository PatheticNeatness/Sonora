package com.sonora.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.AppleSession
import com.sonora.music.core.Artist
import com.sonora.music.core.Track
import com.sonora.music.core.downloadIndex
import com.sonora.music.data.HistoryDayEntry
import com.sonora.music.data.ListeningHistoryStore
import com.sonora.music.data.MostPlayedEntry
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.buildHistoryDayGroups
import com.sonora.music.data.buildMostPlayedEntries
import com.sonora.music.data.localDayStartMs
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HistoryScreen(
    history: ListeningHistoryStore,
    repo: MusicRepository,
    downloads: DownloadRepository,
    playback: PlaybackCoordinator,
    session: AppleSession?,
    focusTrackKey: String? = null,
    onFocusHandled: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onSignIn: () -> Unit,
    onOpenArtist: (Artist) -> Unit = {},
    onLibraryMutated: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val signedIn = session != null

    val historyData by history.data.collectAsStateWithLifecycle()
    val offline by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offline) { offline.downloadIndex() }
    val activeDownloads by downloads.active.collectAsStateWithLifecycle()
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val currentSong by playback.currentSong.collectAsStateWithLifecycle()
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggle(repo, signedIn, onSignIn)
    val checkLicenses = rememberLicenseCheck(downloads, signedIn, onSignIn)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val currentTab = if (selectedTab in 0..1) selectedTab else 0
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var aboutSongTrack by remember { mutableStateOf<Track?>(null) }
    var artworkLookupTrack by remember { mutableStateOf<Track?>(null) }

    // Refresh the reference clock whenever the user resumes the app so "Today"/"Yesterday" stay current.
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMs = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(historyData.events.firstOrNull()?.playedAt) {
        nowMs = System.currentTimeMillis()
    }

    val hasAnyHistory = historyData.stats.isNotEmpty()
    val showSearchField = hasAnyHistory && (searchOpen || searchQuery.isNotBlank())
    val dayGroups = remember(historyData, searchQuery) {
        buildHistoryDayGroups(historyData, searchQuery)
    }
    val mostPlayed = remember(historyData, searchQuery) {
        buildMostPlayedEntries(historyData, searchQuery)
    }
    val recentQueueTracks = remember(dayGroups) {
        dayGroups.flatMap { group -> group.entries.map { it.track } }
    }
    val recentIndexByDayEntry = remember(dayGroups) {
        val map = HashMap<Pair<Long, String>, Int>()
        var idx = 0
        for (group in dayGroups) {
            for (entry in group.entries) {
                map[group.dayStartMs to entry.trackKey] = idx++
            }
        }
        map
    }
    val mostPlayedTracks = remember(mostPlayed) { mostPlayed.map { it.track } }

    val listState = remember(currentTab) { LazyListState() }
    val topBarVisible = remember(currentTab) { mutableStateOf(true) }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val defaultHeaderTopPadding = statusBarTop + if (hasAnyHistory) 124.dp else 68.dp
    var measuredHeaderHeightDp by remember(hasAnyHistory) { mutableStateOf(0.dp) }
    val bottomOverlayPadding = LocalBottomOverlayPadding.current

    LaunchedEffect(listState, currentTab) {
        topBarVisible.value = true
        snapshotFlow { listState.isScrollInProgress to listState.canScrollBackward }
            .distinctUntilChanged()
            .collect { (scrolling, canScrollBack) ->
                if (scrolling) {
                    if (showSearchField) focusManager.clearFocus()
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

    LaunchedEffect(focusTrackKey, currentTab, dayGroups, mostPlayed) {
        val key = focusTrackKey ?: return@LaunchedEffect
        if (currentTab == 0) {
            var itemOffset = 0
            var foundIndex = -1
            for (group in dayGroups) {
                itemOffset++ // date header
                val inGroup = group.entries.indexOfFirst { it.trackKey == key || it.track.stableKey == key }
                if (inGroup >= 0) {
                    foundIndex = itemOffset + inGroup
                    break
                }
                itemOffset += group.entries.size
            }
            if (foundIndex >= 0) {
                listState.softGlideToItem(foundIndex, density)
                onFocusHandled()
            }
        } else {
            val idx = mostPlayed.indexOfFirst { it.trackKey == key || it.track.stableKey == key }
            if (idx >= 0) {
                listState.softGlideToItem(idx, density)
                onFocusHandled()
            }
        }
    }

    aboutSongTrack?.let { track ->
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
                onLibraryMutated()
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(strings.clearHistoryConfirmTitle) },
            text = { Text(strings.clearHistoryConfirmMessage) },
            confirmButton = {
                Button(onClick = {
                    showClearConfirm = false
                    searchOpen = false
                    searchQuery = ""
                    history.clear()
                    AppNoticeBus.show(strings.historyClearedNotice)
                }) { Text(strings.clear) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text(strings.cancel) }
            },
        )
    }

    val todayStartMs = remember(nowMs) { localDayStartMs(nowMs) }

    Scaffold(
        modifier = Modifier.fillMaxSize().dismissKeyboardOnTapOutside(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AnimatedVisibility(
                visible = topBarVisible.value || !hasAnyHistory || showSearchField,
                enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } +
                    fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            if (size.height > 0 && !showSearchField) {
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
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = strings.listeningHistoryTitle,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (hasAnyHistory) {
                                    Text(
                                        text = strings.historySummary(
                                            totalPlays = historyData.totalPlayCount,
                                            uniqueTracks = historyData.uniqueTrackCount,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        },
                        actions = {
                            if (hasAnyHistory) {
                                IconButton(
                                    onClick = {
                                        if (showSearchField) {
                                            searchOpen = false
                                            searchQuery = ""
                                            focusManager.clearFocus()
                                        } else {
                                            searchOpen = true
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (showSearchField) Icons.Rounded.Close else Icons.Rounded.Search,
                                        contentDescription = if (showSearchField) strings.clearSearch else strings.tabSearch,
                                    )
                                }
                                Box {
                                    IconButton(onClick = { showOverflowMenu = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false },
                                    ) {
                                        val subtleRed = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                        DropdownMenuItem(
                                            text = { Text(strings.clearHistory, color = subtleRed) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.Delete,
                                                    contentDescription = null,
                                                    tint = subtleRed,
                                                )
                                            },
                                            colors = MenuDefaults.itemColors(
                                                textColor = subtleRed,
                                                leadingIconColor = subtleRed,
                                            ),
                                            onClick = {
                                                showOverflowMenu = false
                                                showClearConfirm = true
                                            },
                                        )
                                    }
                                }
                            }
                        },
                    )
                    if (hasAnyHistory) {
                        AnimatedVisibility(
                            visible = showSearchField,
                            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
                        ) {
                            val style = MaterialTheme.typography.bodyMedium
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                decorationBox = { input ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 46.dp)
                                            .padding(start = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Box(Modifier.weight(1f).padding(end = 8.dp)) {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    text = strings.historySearchPlaceholder,
                                                    style = style,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            input()
                                        }
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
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
                            val modeTabs = listOf(strings.historyRecentTab, strings.historyMostPlayedTab)
                            modeTabs.forEachIndexed { index, label ->
                                SegmentedButton(
                                    selected = currentTab == index,
                                    onClick = { selectedTab = index },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modeTabs.size),
                                ) {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        },
    ) { _ ->
        val listTopPadding = maxOf(defaultHeaderTopPadding, measuredHeaderHeightDp) +
            if (showSearchField) 52.dp else 0.dp

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().dismissKeyboardOnScroll(),
            contentPadding = PaddingValues(top = listTopPadding, bottom = bottomOverlayPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!hasAnyHistory) {
                item(key = "history-empty") {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        title = strings.noHistoryYet,
                        message = strings.noHistoryMessage,
                        modifier = Modifier.padding(top = 36.dp),
                    )
                }
            } else if (currentTab == 0) {
                if (dayGroups.isEmpty()) {
                    item(key = "history-recent-no-results") {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.noHistorySearchResults,
                            message = strings.noResultsHint,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                } else {
                    dayGroups.forEach { group ->
                        val isToday = group.dayStartMs == todayStartMs
                        item(key = "day-header-${group.dayStartMs}") {
                            HistoryDaySectionHeader(
                                dateLabel = strings.formatHistoryDayHeader(group.dayStartMs, nowMs),
                                playCountLabel = strings.playCountText(group.totalPlaysOnDay),
                            )
                        }
                        itemsIndexed(
                            items = group.entries,
                            key = { _, entry -> "day-${group.dayStartMs}-${entry.trackKey}" },
                        ) { _, entry ->
                            val displayTrack = offlineDisplayTrack(entry.track, offlineByKey)
                            val isCurrent = activeTrackKey == entry.track.stableKey
                            val dlState = computeDownloadState(entry.track, offlineByKey, activeDownloads)
                            val queueIndex = recentIndexByDayEntry[group.dayStartMs to entry.trackKey] ?: 0
                            val timeLabel = buildString {
                                append(strings.formatHistoryTime(entry.lastPlayedAtOnDay))
                                if (entry.dayPlayCount > 1 && entry.dayPlayCount < entry.totalPlayCount) {
                                    append(" · ")
                                    append(strings.historyDayPlaysBadge(entry.dayPlayCount, isToday))
                                }
                            }
                            HistoryTrackRow(
                                track = displayTrack,
                                dateTimeLabel = timeLabel,
                                totalPlayCount = entry.totalPlayCount,
                                rank = null,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isTrackPlaying,
                                downloadState = dlState,
                                isFavorited = entry.track.stableKey in favoriteKeys,
                                signedIn = signedIn,
                                onClick = {
                                    focusManager.clearFocus()
                                    playback.playQueue(
                                        recentQueueTracks,
                                        queueIndex,
                                        origin = PlaybackOrigin.HistoryOrigin,
                                    )
                                },
                                onMenuOpened = {
                                    if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(entry.track)) }
                                },
                                onToggleFavorite = { toggleFavorite(entry.track) },
                                onAboutSong = { aboutSongTrack = entry.track },
                                onDownload = {
                                    handleTrackDownload(entry.track, downloads, offline, activeDownloads, strings) {
                                        AppNoticeBus.show(it, long = true)
                                    }
                                },
                                onFixLicense = { checkLicenses { listOf(entry.track) } },
                                onAddToPlaylist = {
                                    if (!signedIn) onSignIn() else addToPlaylistTrack = entry.track
                                },
                                onAddToLibrary = {
                                    if (!signedIn) {
                                        onSignIn()
                                    } else {
                                        scope.launch {
                                            runUiCatching { repo.addSongToLibrary(entry.track) }
                                                .onSuccess { AppNoticeBus.show("${strings.addToLibrary}: \"${entry.track.title}\"") }
                                                .onFailure { AppNoticeBus.show(it.message ?: strings.somethingWentWrong, long = true) }
                                        }
                                    }
                                },
                                onArtworkLookup = { artworkLookupTrack = entry.track },
                                onRemoveFromHistory = { history.removeTrack(entry.trackKey) },
                                onRemoveDownload = {
                                    downloads.remove(entry.track)
                                    AppNoticeBus.show("${strings.removeDownload}: \"${entry.track.title}\"")
                                },
                            )
                        }
                    }
                }
            } else {
                if (mostPlayed.isEmpty()) {
                    item(key = "history-top-no-results") {
                        EmptyState(
                            icon = Icons.Rounded.Search,
                            title = strings.noHistorySearchResults,
                            message = strings.noResultsHint,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                } else {
                    itemsIndexed(
                        items = mostPlayed,
                        key = { _, entry -> "top-${entry.trackKey}" },
                    ) { index, entry ->
                        val displayTrack = offlineDisplayTrack(entry.track, offlineByKey)
                        val isCurrent = activeTrackKey == entry.track.stableKey
                        val dlState = computeDownloadState(entry.track, offlineByKey, activeDownloads)
                        HistoryTrackRow(
                            track = displayTrack,
                            dateTimeLabel = strings.formatHistoryDateTime(entry.lastPlayedAt, nowMs),
                            totalPlayCount = entry.playCount,
                            rank = index + 1,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isTrackPlaying,
                            downloadState = dlState,
                            isFavorited = entry.track.stableKey in favoriteKeys,
                            signedIn = signedIn,
                            onClick = {
                                focusManager.clearFocus()
                                playback.playQueue(
                                    mostPlayedTracks,
                                    index,
                                    origin = PlaybackOrigin.HistoryOrigin,
                                )
                            },
                            onMenuOpened = {
                                if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(entry.track)) }
                            },
                            onToggleFavorite = { toggleFavorite(entry.track) },
                            onAboutSong = { aboutSongTrack = entry.track },
                            onDownload = {
                                handleTrackDownload(entry.track, downloads, offline, activeDownloads, strings) {
                                    AppNoticeBus.show(it, long = true)
                                }
                            },
                            onFixLicense = { checkLicenses { listOf(entry.track) } },
                            onAddToPlaylist = {
                                if (!signedIn) onSignIn() else addToPlaylistTrack = entry.track
                            },
                            onAddToLibrary = {
                                if (!signedIn) {
                                    onSignIn()
                                } else {
                                    scope.launch {
                                        runUiCatching { repo.addSongToLibrary(entry.track) }
                                            .onSuccess { AppNoticeBus.show("${strings.addToLibrary}: \"${entry.track.title}\"") }
                                            .onFailure { AppNoticeBus.show(it.message ?: strings.somethingWentWrong, long = true) }
                                    }
                                }
                            },
                            onArtworkLookup = { artworkLookupTrack = entry.track },
                            onRemoveFromHistory = { history.removeTrack(entry.trackKey) },
                            onRemoveDownload = {
                                downloads.remove(entry.track)
                                AppNoticeBus.show("${strings.removeDownload}: \"${entry.track.title}\"")
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryDaySectionHeader(
    dateLabel: String,
    playCountLabel: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(10.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = playCountLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun HistoryTrackRow(
    track: Track,
    dateTimeLabel: String,
    totalPlayCount: Int,
    rank: Int?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    downloadState: TrackDownloadState,
    isFavorited: Boolean,
    signedIn: Boolean,
    onClick: () -> Unit,
    onMenuOpened: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAboutSong: () -> Unit,
    onDownload: () -> Unit,
    onFixLicense: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onAddToLibrary: () -> Unit,
    onArtworkLookup: () -> Unit,
    onRemoveFromHistory: () -> Unit,
    onRemoveDownload: () -> Unit,
) {
    val strings = LocalStrings.current
    val isOffline = downloadState.isSaved
    var menuOpen by remember { mutableStateOf(false) }
    val subtitleText = remember(track.artist, track.album) {
        when {
            track.artist.isBlank() -> track.album
            track.album.isBlank() || track.album == track.artist -> track.artist
            else -> "${track.artist} · ${track.album}"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (rank != null) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (rank <= 3) FontWeight.Bold else FontWeight.Medium,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(24.dp),
            )
        }
        Artwork(
            url = track.artworkUrl,
            contentDescription = null,
            modifier = Modifier.size(52.dp),
            sizePx = 200,
            shape = RoundedCornerShape(12.dp),
            iconSize = 22.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.isExplicit) {
                    Icon(
                        imageVector = Icons.Rounded.Explicit,
                        contentDescription = "Explicit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isOffline) {
                    Icon(
                        imageVector = if (downloadState == TrackDownloadState.NEEDS_CONNECTION) {
                            Icons.Rounded.CloudDone
                        } else {
                            Icons.Rounded.ArrowCircleDown
                        },
                        contentDescription = null,
                        tint = if (downloadState == TrackDownloadState.OFFLINE_FULL) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f)
                        },
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = strings.playCountText(totalPlayCount),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
                if (dateTimeLabel.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(11.5.dp),
                        )
                        Text(
                            text = dateTimeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (isCurrent) {
            TrackPlayingIndicator(isPlaying = isPlaying)
        }
        Box {
            IconButton(
                onClick = {
                    menuOpen = true
                    onMenuOpened()
                },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = strings.moreOptions,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (menuOpen) {
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { menuOpen = false },
                ) {
                    FavoriteMenuItem(
                        isFavorited = isFavorited,
                        onClick = {
                            menuOpen = false
                            onToggleFavorite()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(strings.aboutSong) },
                        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onAboutSong()
                        },
                    )
                    if (downloadState == TrackDownloadState.NONE ||
                        downloadState == TrackDownloadState.FAILED ||
                        downloadState == TrackDownloadState.OFFLINE_PREVIEW
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (downloadState == TrackDownloadState.FAILED) {
                                        strings.retryDownload
                                    } else {
                                        strings.downloadSongAndLyrics
                                    },
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onDownload()
                            },
                        )
                    }
                    if (downloadState == TrackDownloadState.NEEDS_CONNECTION) {
                        FixLicenseMenuItem(
                            onClick = {
                                menuOpen = false
                                onFixLicense()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(strings.addToPlaylist) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onAddToPlaylist()
                        },
                    )
                    if (signedIn) {
                        DropdownMenuItem(
                            text = { Text(strings.addToLibrary) },
                            leadingIcon = { Icon(Icons.Rounded.LibraryAdd, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onAddToLibrary()
                            },
                        )
                    }
                    if (isOffline) {
                        ArtworkLookupMenuItem(
                            onClick = {
                                menuOpen = false
                                onArtworkLookup()
                            },
                        )
                    }
                    if (!isOffline) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                    }
                    val removeColor = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                    DropdownMenuItem(
                        text = { Text(strings.removeFromHistory, color = removeColor) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.RemoveCircleOutline,
                                contentDescription = null,
                                tint = removeColor,
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = removeColor,
                            leadingIconColor = removeColor,
                        ),
                        onClick = {
                            menuOpen = false
                            onRemoveFromHistory()
                        },
                    )
                    if (isOffline) {
                        RemoveDownloadMenuItem(
                            text = strings.removeDownload,
                            onClick = {
                                menuOpen = false
                                onRemoveDownload()
                            },
                        )
                    }
                }
            }
        }
    }
}
