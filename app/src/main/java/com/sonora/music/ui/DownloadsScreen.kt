package com.sonora.music.ui

import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.AppleSession
import com.sonora.music.core.NetworkState
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.Track
import com.sonora.music.core.formatBytes
import com.sonora.music.download.DownloadProgress
import com.sonora.music.download.DownloadRepository
import com.sonora.music.download.DownloadStatus
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin
import kotlinx.coroutines.launch

/** Both playlist menus use the complete playlist, independent of the visible search results. */
@Composable
internal fun rememberPlaylistLicenseCheck(
    downloads: DownloadRepository,
    signedIn: Boolean,
    onSignIn: () -> Unit,
): (suspend () -> List<Track>) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val strings = LocalStrings.current
    var checking by remember { mutableStateOf(false) }
    fun notify(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    return { loadTracks ->
        when {
            !signedIn -> onSignIn()
            checking -> notify(strings.checkingOfflineLicenses)
            !NetworkState.isOnline(context) -> notify(strings.noInternet)
            else -> {
                checking = true
                notify(strings.checkingOfflineLicenses)
                scope.launch {
                    try {
                        runUiCatching { downloads.checkPlaylistLicenses(loadTracks()) }
                            .onSuccess { notify(strings.licenseCheckResult(it.requested, it.failed)) }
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
    downloads: DownloadRepository,
    playback: PlaybackCoordinator,
    session: AppleSession?,
    focusTrackKey: String? = null,
    onFocusHandled: () -> Unit = {},
    onSignIn: () -> Unit,
) {
    val saved by downloads.downloads.collectAsStateWithLifecycle()
    val activeMap by downloads.active.collectAsStateWithLifecycle()
    val activeTrackState by playback.activeTrack.collectAsStateWithLifecycle()
    val activeTrackKey = activeTrackState.first
    val isTrackPlaying = activeTrackState.second
    val listState = rememberLazyListState()
    val active = remember(activeMap) { activeMap.values.toList() }
    val savedTracks = remember(saved) { saved.map { it.track } }
    val totalBytes = remember(saved) { saved.sumOf { it.bytes } }
    var showMenu by remember { mutableStateOf(false) }
    var showRemoveAllConfirm by remember { mutableStateOf(false) }
    var artworkLookupTrack by remember { mutableStateOf<com.sonora.music.core.Track?>(null) }

    val bottomOverlayPadding = LocalBottomOverlayPadding.current
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var licensingDir by remember { mutableStateOf<String?>(null) }

    fun requestOfflineLicense(entry: OfflineTrack) {
        if (licensingDir != null) return
        if (session == null) return onSignIn()
        if (!NetworkState.isOnline(context)) {
            Toast.makeText(context, strings.noInternet, Toast.LENGTH_SHORT).show()
            return
        }
        licensingDir = entry.dirName
        scope.launch {
            try {
                val error = runUiCatching { downloads.retryOfflineLicense(entry) }.exceptionOrNull()
                val message = when {
                    error == null -> strings.offlineAudio
                    NetworkState.isNetworkFailure(error) -> strings.noInternet
                    else -> strings.offlineLicenseUnavailable
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            } finally {
                licensingDir = null
            }
        }
    }

    artworkLookupTrack?.let { lookupTrack ->
        OfflineArtworkLookupDialog(
            track = lookupTrack,
            downloads = downloads,
            playback = playback,
            onDismiss = { artworkLookupTrack = null },
            onApplied = { Toast.makeText(context, strings.artworkUpdated, Toast.LENGTH_SHORT).show() },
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
            listState.animateScrollToItem((offset + idx).coerceAtLeast(0))
            onFocusHandled()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.tabDownloads, fontWeight = FontWeight.SemiBold)
                        if (saved.isNotEmpty()) {
                            Text(
                                strings.savedCountSummary(saved.size, formatBytes(totalBytes)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (saved.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                RemoveDownloadMenuItem(
                                    text = strings.removeAllDownloads,
                                    showDividerAbove = false,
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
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
                items(active, key = { "active-${it.trackKey}" }) { item ->
                    DownloadActiveCard(
                        item = item,
                        onRetry = { downloads.retry(item.track) },
                        onDismiss = { downloads.dismissError(item.trackKey) },
                    )
                }
            }
            if (saved.isEmpty() && active.isEmpty()) {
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
                    var rowMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { playback.playQueue(savedTracks, index, origin = PlaybackOrigin.DownloadsOrigin) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Artwork(
                            url = entry.displayArtworkUrl,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            sizePx = 200,
                            shape = RoundedCornerShape(14.dp),
                            iconSize = 22.dp,
                        )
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
                            val qualityTag = entry.quality?.shortTag()?.takeIf { it.isNotBlank() }
                            val lyricsTag = if (entry.hasLyrics) strings.lyricsLabel else null
                            val fullLabel = if (entry.requiresOnlineLicense) strings.needsOnlineLicense else strings.offlineAudio
                            Text(
                                text = if (entry.kind == OfflineKind.FULL) {
                                    listOfNotNull(fullLabel, qualityTag, lyricsTag, formatBytes(entry.bytes)).joinToString(" · ")
                                } else {
                                    listOfNotNull(strings.previewClip, qualityTag, lyricsTag, formatBytes(entry.bytes)).joinToString(" · ")
                                },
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
                        if (isCurrent) {
                            TrackPlayingIndicator(isPlaying = isTrackPlaying)
                        }
                        if (licensingDir == entry.dirName) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                        if (entry.kind == OfflineKind.PREVIEW) {
                            IconButton(onClick = { downloads.enqueue(entry.track) }) {
                                Icon(Icons.Rounded.Download, contentDescription = strings.download)
                            }
                        }
                        IconButton(onClick = { playback.playQueue(savedTracks, index, origin = PlaybackOrigin.DownloadsOrigin) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = strings.play)
                        }
                        Box {
                            IconButton(onClick = { rowMenuOpen = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = strings.moreOptions)
                            }
                            if (rowMenuOpen) {
                                DropdownMenu(expanded = true, onDismissRequest = { rowMenuOpen = false }) {
                                    if (entry.requiresOnlineLicense) {
                                        DropdownMenuItem(
                                            text = { Text(strings.retryOfflineLicense) },
                                            enabled = licensingDir == null,
                                            onClick = {
                                                rowMenuOpen = false
                                                requestOfflineLicense(entry)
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
            when (item.status) {
                DownloadStatus.QUEUED -> Text("${strings.queued}…", style = MaterialTheme.typography.labelMedium)
                DownloadStatus.RUNNING -> {
                    val progress = item.progress.coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "${(progress * 100).toInt()}%" + if (!item.message.isNullOrBlank()) " · ${item.message}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DownloadStatus.FAILED -> {
                    Text(
                        if (item.licenseFailed) strings.offlineLicenseDownloadFailed else item.message ?: strings.downloadFailed,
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
