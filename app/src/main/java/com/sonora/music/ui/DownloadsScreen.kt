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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.AppleSession
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.formatBytes
import com.sonora.music.download.DownloadProgress
import com.sonora.music.download.DownloadRepository
import com.sonora.music.download.DownloadStatus
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.PlaybackOrigin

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
    val playbackState by playback.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val active = activeMap.values.toList()
    val totalBytes = saved.sumOf { it.bytes }
    var showMenu by remember { mutableStateOf(false) }
    var showRemoveAllConfirm by remember { mutableStateOf(false) }

    val bottomOverlayPadding = LocalBottomOverlayPadding.current

    if (showRemoveAllConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveAllConfirm = false },
            title = { Text("Remove all downloads?") },
            text = {
                Text("Delete all ${saved.size} downloaded song${if (saved.size == 1) "" else "s"} (${formatBytes(totalBytes)}) and their offline lyrics from this device?")
            },
            confirmButton = {
                Button(onClick = {
                    showRemoveAllConfirm = false
                    downloads.removeAll(saved.map { it.track })
                }) { Text("Remove all") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveAllConfirm = false }) { Text("Cancel") }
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
                        Text("Downloads", fontWeight = FontWeight.SemiBold)
                        if (saved.isNotEmpty()) {
                            Text(
                                "${saved.size} saved · ${formatBytes(totalBytes)}",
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
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Download options")
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                RemoveDownloadMenuItem(
                                    text = "Remove all downloads",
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
                        title = "Sign in for full offline tracks",
                        message = "Full Widevine offline tracks need an Apple Music web session. Preview clips can already be saved without signing in.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            if (active.isNotEmpty()) {
                item { SectionHeader(title = "In progress") }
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
                        title = "No downloads yet",
                        message = "Tap the download icon on any song. Sonora tries to save the full Widevine-encrypted stream and offline license; if Apple won't issue one, it saves the preview clip and labels it clearly.",
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            if (saved.isNotEmpty()) {
                item { SectionHeader(title = "Saved on this device") }
                itemsIndexed(saved, key = { _, entry -> "saved-${entry.track.stableKey}" }) { index, entry ->
                    val isCurrent = playbackState.nowPlaying?.track?.stableKey == entry.track.stableKey
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { playback.playQueue(saved.map { it.track }, index, origin = PlaybackOrigin.DownloadsOrigin) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Artwork(
                            url = entry.track.artworkUrl,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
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
                            val lyricsTag = if (entry.hasLyrics) "Lyrics" else null
                            val isLocalOffline = entry.mainKeySetId != null ||
                                (entry.mainPssh == null &&
                                    (entry.quality?.transcoded == true ||
                                        entry.mainFile?.endsWith(".flac", ignoreCase = true) == true ||
                                        entry.mainFile?.endsWith(".wav", ignoreCase = true) == true))
                            val fullLabel = if (isLocalOffline) "Offline audio" else "Downloaded audio"
                            Text(
                                text = if (entry.kind == OfflineKind.FULL) {
                                    listOfNotNull(fullLabel, qualityTag, lyricsTag, formatBytes(entry.bytes)).joinToString(" · ")
                                } else {
                                    listOfNotNull("Preview clip", qualityTag, lyricsTag, formatBytes(entry.bytes)).joinToString(" · ")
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
                            TrackPlayingIndicator(isPlaying = playbackState.isPlaying)
                        }
                        if (entry.kind == OfflineKind.PREVIEW) {
                            IconButton(onClick = { downloads.enqueue(entry.track) }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Download full song")
                            }
                        }
                        IconButton(onClick = { playback.playQueue(saved.map { it.track }, index, origin = PlaybackOrigin.DownloadsOrigin) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play offline")
                        }
                        IconButton(onClick = { downloads.remove(entry.track.stableKey) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete download")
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
                    shape = RoundedCornerShape(12.dp),
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            when (item.status) {
                DownloadStatus.QUEUED -> Text("Queued…", style = MaterialTheme.typography.labelMedium)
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
                        item.message ?: "Download failed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) { Text("Retry") }
                        TextButton(onClick = onDismiss) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}
