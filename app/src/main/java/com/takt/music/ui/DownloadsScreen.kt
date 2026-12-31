package com.takt.music.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DensitySmall
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.takt.music.core.AppleSession
import com.takt.music.core.NetworkState
import com.takt.music.core.OfflineKind
import com.takt.music.core.OfflineTrack
import com.takt.music.core.Track
import com.takt.music.core.formatBytes
import com.takt.music.data.MusicRepository
import com.takt.music.download.DownloadProgress
import com.takt.music.download.DownloadRepository
import com.takt.music.download.DownloadStatus
import com.takt.music.download.LicenseProgress
import com.takt.music.download.LicenseStep
import com.takt.music.playback.PlaybackCoordinator
import com.takt.music.playback.PlaybackOrigin
import kotlinx.coroutines.launch

internal val LocalLicenseProgress = compositionLocalOf<LicenseProgress?> { null }

internal fun LicenseStep.label(strings: TaktStrings) = when (this) {
    LicenseStep.WAITING -> strings.waitingForInternet
    LicenseStep.QUEUED -> strings.queued
    LicenseStep.CHECKING -> strings.checkingOfflineLicenses
}

/** Downloads uses a null filter. Both playlist menus use the complete playlist. */
@Composable
internal fun rememberLicenseCheck(
    downloads: DownloadRepository,
    signedIn: Boolean,
    onSignIn: () -> Unit,
): (suspend () -> List<Track>?) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val strings = LocalStrings.current
    var checking by remember { mutableStateOf(false) }
    fun notify(message: String) = AppNoticeBus.show(message, long = true)
    return { loadTracks ->
        when {
            !signedIn -> onSignIn()
            checking || downloads.licenseProgress.value != null -> notify(strings.licenseCheckAlreadyRunning)
            else -> {
                checking = true
                scope.launch {
                    try {
                        runUiCatching { downloads.enqueueLicenseCheck(loadTracks()) }
                            .onSuccess { result ->
                                notify(when {
                                    result.alreadyRunning -> strings.licenseCheckAlreadyRunning
                                    result.queued == 0 -> strings.licenseCheckResult(0, 0)
                                    !NetworkState.isOnline(context) -> strings.waitingForInternet
                                    else -> strings.checkingOfflineLicenses
                                })
                            }
                            .onFailure { notify(friendlyLoadMessage(it, strings.somethingWentWrong, strings)) }
                    } finally {
                        checking = false
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    repo: MusicRepository,
    downloads: DownloadRepository,
    playback: PlaybackCoordinator,
    session: AppleSession?,
    compactMode: Boolean = false,
    onToggleCompactMode: () -> Unit = {},
    focusTrackKey: String? = null,
    onFocusHandled: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onSignIn: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val signedIn = session != null
    val favoriteKeys by repo.favoriteTrackKeys.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggle(repo, signedIn, onSignIn)
    val indexFailed by downloads.indexFailed.collectAsStateWithLifecycle()
    val saved by downloads.downloads.collectAsStateWithLifecycle()
    val checkLicenses = rememberLicenseCheck(downloads, session != null, onSignIn)
    val licenseProgress = LocalLicenseProgress.current
    val activeMap by downloads.active.collectAsStateWithLifecycle()
    val workerEnabled by downloads.workerEnabled.collectAsStateWithLifecycle()
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val active = remember(activeMap) { activeMap.values.toList() }
    val savedTracks = remember(saved) { saved.map { it.track } }
    val totalBytes = remember(saved) { saved.sumOf { it.bytes } }
    var showMenu by remember { mutableStateOf(false) }
    var showRemoveAllConfirm by remember { mutableStateOf(false) }
    var artworkLookupTrack by remember { mutableStateOf<com.takt.music.core.Track?>(null) }

    val bottomOverlayPadding = LocalBottomOverlayPadding.current
    val strings = LocalStrings.current

    artworkLookupTrack?.let { lookupTrack ->
        OfflineArtworkLookupDialog(
            track = lookupTrack,
            downloads = downloads,
            playback = playback,
            onDismiss = { artworkLookupTrack = null },
            onApplied = { AppNoticeBus.show(strings.artworkUpdated) },
        )
    }

    if (showRemoveAllConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveAllConfirm = false },
            title = { Text(strings.removeAllDownloadsTitle) },
            text = {
                Text(strings.removeAllDownloadsConfirmText(saved.size, formatBytes(totalBytes)))
            },
            confirmButton = {
                Button(onClick = {
                    showRemoveAllConfirm = false
                    downloads.removeAll(saved.map { it.track })
                }) { Text(strings.removeAll) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveAllConfirm = false }) { Text(strings.cancel) }
            },
        )
    }

    LaunchedEffect(focusTrackKey, saved.size) {
        val key = focusTrackKey ?: return@LaunchedEffect
        val idx = saved.indexOfFirst { it.track.stableKey == key }
        if (idx >= 0) {
            val offset = (if (session == null) 1 else 0) + (if (active.isNotEmpty()) active.size + 1 else 0) + 1
            listState.softGlideToItem((offset + idx).coerceAtLeast(0), density)
            onFocusHandled()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                        }
                    }
                },
                title = {
                    Column {
                        Text(strings.tabDownloads, fontWeight = FontWeight.SemiBold)
                        if (saved.isNotEmpty()) {
                            Text(
                                if (licenseProgress == null) strings.savedCountSummary(saved.size, formatBytes(totalBytes))
                                else "${licenseProgress.done}/${licenseProgress.total} · ${licenseProgress.step.label(strings)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (saved.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                view.performSoftHaptic()
                                onToggleCompactMode()
                            },
                        ) {
                            Icon(
                                imageVector = if (compactMode) Icons.Rounded.ViewAgenda else Icons.Rounded.DensitySmall,
                                contentDescription = if (compactMode) strings.downloadsFullView else strings.downloadsCompactView,
                            )
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(strings.checkOfflineLicenses) },
                                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        checkLicenses { null }
                                    },
                                )
                                RemoveDownloadMenuItem(
                                    text = strings.removeAllDownloads,
                                    onClick = {
                                        showMenu = false
                                        showRemoveAllConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomOverlayPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 0.dp else 4.dp),
        ) {
            if (session == null) {
                item {
                    SignInPromptCard(
                        onSignIn = onSignIn,
                        title = strings.signInForOfflineTitle,
                        message = strings.signInForOfflineMessage,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (active.isNotEmpty()) {
                item { SectionHeader(title = strings.inProgress) }
                if (!workerEnabled && active.any { it.status != DownloadStatus.FAILED }) {
                    item { Button(onClick = downloads::resumePending) { Text(strings.retryDownload) } }
                }
                items(active, key = { "active-${it.trackKey}" }) { item ->
                    DownloadActiveCard(
                        item = item,
                        onRetry = { downloads.retry(item.track) },
                        onDismiss = { downloads.dismissError(item.trackKey) },
                        onCancel = { downloads.cancelPending(item.trackKey) },
                    )
                }
            }
            if (indexFailed) {
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(strings.indexRecovery, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = downloads::retryIndexLoad) { Text(strings.retry) }
                    }
                }
            } else if (saved.isEmpty() && active.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Download,
                        title = strings.noDownloadsYet,
                        message = strings.noDownloadsMessage,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            if (saved.isNotEmpty()) {
                item { SectionHeader(title = strings.savedOnDevice) }
                itemsIndexed(saved, key = { index, entry -> "saved-${entry.track.stableKey}-$index" }) { index, entry ->
                    val isCurrent = activeTrackKey == entry.track.stableKey
                    val licenseStep = if (entry.requiresOnlineLicense) licenseProgress?.stepFor(entry.track) else null
                    var rowMenuOpen by remember { mutableStateOf(false) }
                    val qualityTag = entry.quality?.shortTag()?.takeIf { it.isNotBlank() }
                    val lyricsTag = if (entry.hasLyrics) strings.lyricsLabel else null
                    val fullLabel = licenseStep?.label(strings)
                        ?: if (entry.requiresOnlineLicense) strings.needsOnlineLicense else strings.offlineAudio
                    val statusSummary = if (entry.kind == OfflineKind.FULL) {
                        listOfNotNull(fullLabel, qualityTag, lyricsTag, formatBytes(entry.bytes)).joinToString(" · ")
                    } else {
                        listOfNotNull(strings.previewClip, qualityTag, lyricsTag, formatBytes(entry.bytes)).joinToString(" · ")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { playback.playQueue(savedTracks, index, origin = PlaybackOrigin.DownloadsOrigin) }
                            .padding(
                                horizontal = 12.dp,
                                vertical = if (compactMode) 4.dp else 8.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Artwork(
                            url = entry.displayArtworkUrl,
                            contentDescription = null,
                            modifier = Modifier.size(if (compactMode) 38.dp else 56.dp),
                            sizePx = if (compactMode) 128 else 200,
                            shape = RoundedCornerShape(if (compactMode) 9.dp else 14.dp),
                            iconSize = if (compactMode) 18.dp else 22.dp,
                        )
                        if (compactMode) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val compactStatus = when {
                                    licenseStep != null -> licenseStep.label(strings)
                                    entry.kind != OfflineKind.FULL -> strings.previewClip
                                    entry.requiresOnlineLicense -> strings.needsOnlineLicense
                                    else -> null
                                }
                                val compactSubtitle = listOfNotNull(
                                    entry.track.artist.takeIf { it.isNotBlank() },
                                    compactStatus,
                                    qualityTag,
                                    formatBytes(entry.bytes),
                                ).joinToString(" · ")
                                Text(
                                    text = compactSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        entry.kind != OfflineKind.FULL -> MaterialTheme.colorScheme.tertiary
                                        entry.requiresOnlineLicense -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.track.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    entry.track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = statusSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.kind == OfflineKind.FULL) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.tertiary
                                    },
                                )
                                if (!entry.note.isNullOrBlank()) {
                                    Text(
                                        entry.note.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (isCurrent) {
                            TrackPlayingIndicator(isPlaying = isTrackPlaying)
                        }
                        if (licenseStep == LicenseStep.CHECKING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(if (compactMode) 16.dp else 20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                        if (entry.kind == OfflineKind.PREVIEW) {
                            IconButton(
                                onClick = { downloads.enqueue(entry.track) },
                                modifier = if (compactMode) Modifier.size(34.dp) else Modifier,
                            ) {
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = strings.download,
                                    modifier = if (compactMode) Modifier.size(18.dp) else Modifier,
                                )
                            }
                        }
                        if (!compactMode) {
                            IconButton(onClick = { playback.playQueue(savedTracks, index, origin = PlaybackOrigin.DownloadsOrigin) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = strings.play)
                            }
                        }
                        Box {
                            IconButton(
                                onClick = {
                                    rowMenuOpen = true
                                    if (signedIn) scope.launch { repo.refreshSongFavorites(listOf(entry.track)) }
                                },
                                modifier = if (compactMode) Modifier.size(34.dp) else Modifier,
                            ) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = strings.moreOptions,
                                    modifier = if (compactMode) Modifier.size(18.dp) else Modifier,
                                )
                            }
                            if (rowMenuOpen) {
                                DropdownMenu(expanded = true, onDismissRequest = { rowMenuOpen = false }) {
                                    FavoriteMenuItem(
                                        isFavorited = entry.track.stableKey in favoriteKeys,
                                        onClick = {
                                            rowMenuOpen = false
                                            toggleFavorite(entry.track)
                                        },
                                    )
                                    if (entry.requiresOnlineLicense) {
                                        FixLicenseMenuItem(
                                            enabled = licenseStep == null,
                                            onClick = {
                                                rowMenuOpen = false
                                                checkLicenses { listOf(entry.track) }
                                            },
                                        )
                                    }
                                    if (session != null && entry.kind == OfflineKind.FULL && !entry.requiresOnlineLicense) {
                                        DropdownMenuItem(
                                            text = { Text(strings.upgradeDownload) },
                                            onClick = {
                                                rowMenuOpen = false
                                                downloads.upgrade(entry)
                                            },
                                        )
                                    }
                                    ArtworkLookupMenuItem(
                                        onClick = {
                                            rowMenuOpen = false
                                            artworkLookupTrack = entry.track
                                        },
                                    )
                                    RemoveDownloadMenuItem(
                                        text = strings.removeDownload,
                                        onClick = {
                                            rowMenuOpen = false
                                            downloads.remove(entry.track)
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

@Composable
private fun DownloadActiveCard(
    item: DownloadProgress,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.status == DownloadStatus.FAILED) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Artwork(
                    url = item.track.artworkUrl,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    sizePx = 200,
                    shape = RoundedCornerShape(12.dp),
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (item.waitingForNetwork) {
                TextButton(onClick = onCancel) { Text(strings.cancel) }
            }
            when (item.status) {
                DownloadStatus.QUEUED -> Text("${strings.queued}…", style = MaterialTheme.typography.labelMedium)
                DownloadStatus.RUNNING -> {
                    val progress = item.progress.coerceIn(0f, 1f)
                    if (item.waitingForNetwork) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = if (item.waitingForNetwork) strings.waitingForInternet
                            else "${(progress * 100).toInt()}%" + if (!item.message.isNullOrBlank()) " · ${item.message}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DownloadStatus.FAILED -> {
                    Text(
                        when {
                            item.connectionFailed -> strings.noInternet
                            item.licenseFailed -> strings.offlineLicenseDownloadFailed
                            else -> item.message ?: strings.downloadFailed
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) { Text(strings.retry) }
                        TextButton(onClick = onDismiss) { Text(strings.dismiss) }
                    }
                }
            }
        }
    }
}
