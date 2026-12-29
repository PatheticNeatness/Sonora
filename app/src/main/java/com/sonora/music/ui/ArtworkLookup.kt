package com.sonora.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sonora.music.core.NetworkState
import com.sonora.music.core.Track
import com.sonora.music.download.ArtworkCandidate
import com.sonora.music.download.DownloadRepository
import com.sonora.music.playback.PlaybackCoordinator
import kotlinx.coroutines.launch

@Composable
fun ArtworkLookupMenuItem(onClick: () -> Unit) {
    val strings = LocalStrings.current
    DropdownMenuItem(
        text = { Text(strings.lookForArtwork) },
        leadingIcon = { Icon(Icons.Rounded.ImageSearch, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
fun FixLicenseMenuItem(
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val strings = LocalStrings.current
    val licenseRunning = LocalLicenseProgress.current != null
    DropdownMenuItem(
        text = { Text(strings.retryOfflineLicense) },
        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
        enabled = enabled && !licenseRunning,
        onClick = onClick,
    )
}

@Composable
fun OfflineArtworkLookupDialog(
    track: Track,
    downloads: DownloadRepository,
    playback: PlaybackCoordinator,
    onDismiss: () -> Unit,
    onApplied: (String) -> Unit = {},
) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var loading by remember(track.stableKey) { mutableStateOf(true) }
    var saving by remember(track.stableKey) { mutableStateOf(false) }
    var candidates by remember(track.stableKey) { mutableStateOf<List<ArtworkCandidate>>(emptyList()) }
    var message by remember(track.stableKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(track.stableKey) {
        loading = true
        message = null
        try {
            val found = downloads.findArtworkCandidates(track)
            candidates = found
            if (found.isEmpty()) message = strings.noArtworkFound
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            message = if (NetworkState.isNetworkFailure(error)) strings.noInternet else strings.artworkSearchFailed
        }
        loading = false
    }

    Dialog(onDismissRequest = { if (!saving) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.lookForArtwork,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    loading -> Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.searchingArtwork, style = MaterialTheme.typography.bodyMedium)
                    }
                    message != null && candidates.isEmpty() -> Text(
                        text = message.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(candidates, key = { index, candidate -> "${candidate.url}-$index" }) { _, candidate ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !saving) {
                                        if (saving) return@clickable
                                        saving = true
                                        message = null
                                        scope.launch {
                                            try {
                                                val localUri = downloads.applyCustomArtwork(track, candidate.url)
                                                playback.updateTrackArtwork(track, localUri)
                                                onApplied(localUri)
                                                onDismiss()
                                            } catch (cancel: kotlinx.coroutines.CancellationException) {
                                                throw cancel
                                            } catch (error: Throwable) {
                                                message = if (NetworkState.isNetworkFailure(error)) {
                                                    strings.noInternet
                                                } else {
                                                    strings.artworkApplyFailed
                                                }
                                            } finally {
                                                saving = false
                                            }
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Artwork(
                                    url = candidate.url,
                                    contentDescription = candidate.title,
                                    modifier = Modifier.size(58.dp),
                                    sizePx = 200,
                                    shape = RoundedCornerShape(12.dp),
                                    iconSize = 22.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.title.ifBlank { track.title },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = candidate.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                if (message != null && candidates.isNotEmpty()) {
                    Text(
                        text = message.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (saving) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = strings.save,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    TextButton(
                        onClick = onDismiss,
                        enabled = !saving,
                    ) {
                        Text(strings.close)
                    }
                }
            }
        }
    }
}
