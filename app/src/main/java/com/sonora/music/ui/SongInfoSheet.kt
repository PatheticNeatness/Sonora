package com.sonora.music.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.SongCredits
import com.sonora.music.core.Track
import com.sonora.music.core.formatBytes
import com.sonora.music.core.formatDuration
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.download.LocalTrackFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutSongSheet(
    track: Track,
    repo: MusicRepository,
    downloads: DownloadRepository,
    activePlaybackQuality: AudioQualityInfo? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val offlineList by downloads.downloads.collectAsStateWithLifecycle()
    val offlineEntry = remember(track.stableKey, offlineList) {
        offlineList.firstOrNull { it.track.stableKey == track.stableKey }
    }
    val offlineDir = remember(track.stableKey, offlineEntry) {
        if (offlineEntry != null) downloads.offlineDirFor(track.stableKey) else null
    }

    var localInfo by remember(track.stableKey, offlineEntry) { mutableStateOf<LocalTrackFileInfo?>(null) }
    var credits by remember(track.stableKey) { mutableStateOf(repo.peekSongCredits(track, offlineDir)) }
    var loadingCredits by remember(track.stableKey) { mutableStateOf(credits == null && track.playableCatalogId != null) }
    var offlineCreditsNotice by remember(track.stableKey) { mutableStateOf(false) }
    var copiedPath by remember(track.stableKey) { mutableStateOf(false) }

    LaunchedEffect(copiedPath) {
        if (copiedPath) {
            delay(2000)
            copiedPath = false
        }
    }

    // Inspect downloaded files & container audio metadata locally on IO (100% offline).
    LaunchedEffect(track.stableKey, offlineEntry) {
        localInfo = if (offlineEntry != null) {
            withContext(Dispatchers.IO) { downloads.inspectLocalFile(offlineEntry) }
        } else {
            null
        }
    }

    // Fetch song credits asynchronously in the background; immediately displays cached/offline data first.
    LaunchedEffect(track.stableKey, offlineDir) {
        val cached = repo.peekSongCredits(track, offlineDir)
        if (cached != null) {
            credits = cached
            loadingCredits = false
            return@LaunchedEffect
        }
        if (track.playableCatalogId == null) {
            loadingCredits = false
            return@LaunchedEffect
        }
        loadingCredits = true
        val fetched = runCatching { repo.fetchSongCredits(track, offlineDir = offlineDir) }.getOrNull()
        if (fetched != null) {
            credits = fetched
            offlineCreditsNotice = false
            // Refresh localInfo so "Credits cached" updates if the song is downloaded.
            if (offlineEntry != null) {
                localInfo = withContext(Dispatchers.IO) { downloads.inspectLocalFile(offlineEntry) }
            }
        } else {
            offlineCreditsNotice = true
        }
        loadingCredits = false
    }

    val effectiveQuality = localInfo?.inspectedQuality ?: offlineEntry?.quality ?: activePlaybackQuality

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Artwork(
                    url = offlineEntry?.displayArtworkUrl ?: track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(64.dp),
                    shape = RoundedCornerShape(14.dp),
                    sizePx = 400,
                    iconSize = 26.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (track.isExplicit) {
                            Icon(
                                Icons.Rounded.Explicit,
                                contentDescription = "Explicit",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        track.album.takeIf { it.isNotBlank() },
                        track.durationMs.takeIf { it > 0L }?.let { formatDuration(it) },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Section 1: File & Storage on Device
            AboutSectionCard(
                icon = Icons.Rounded.Folder,
                title = strings.fileAndStorage,
            ) {
                if (offlineEntry != null) {
                    val isLocalTranscoded = offlineEntry.mainPssh == null &&
                        (offlineEntry.quality?.transcoded == true ||
                            offlineEntry.mainFile?.endsWith(".flac", ignoreCase = true) == true ||
                            offlineEntry.mainFile?.endsWith(".wav", ignoreCase = true) == true)
                    val statusLabel = when {
                        offlineEntry.kind == OfflineKind.PREVIEW -> "Preview clip (offline)"
                        isLocalTranscoded -> "Full track (offline, transcoded)"
                        offlineEntry.requiresOnlineLicense -> strings.downloadedAudio
                        else -> strings.offlineAudio
                    }
                    AboutInfoRow(strings.statusLabel, statusLabel)

                    val sizeBytes = localInfo?.totalBytes ?: offlineEntry.bytes
                    val formattedBytes = formatBytes(sizeBytes)
                    val exactBytes = NumberFormat.getIntegerInstance().format(sizeBytes)
                    val breakdown = buildList {
                        add("$exactBytes bytes")
                        localInfo?.segmentCount?.takeIf { it > 0 }?.let { add("$it segments") }
                        localInfo?.fileCount?.takeIf { it > 0 }?.let { add("$it files") }
                    }.joinToString(" · ")
                    AboutInfoRow(strings.sizeLabel, "$formattedBytes ($breakdown)")

                    val downloadedDate = remember(offlineEntry.downloadedAt) {
                        SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
                            .format(Date(offlineEntry.downloadedAt))
                    }
                    AboutInfoRow(strings.downloadedLabel, downloadedDate)

                    val licenseText = when {
                        offlineEntry.kind == OfflineKind.PREVIEW -> "Unencrypted preview (.m4a)"
                        isLocalTranscoded -> {
                            val ext = offlineEntry.mainFile?.substringAfterLast('.', "")?.uppercase().orEmpty()
                            if (ext.isNotBlank()) "Unencrypted local $ext (100% offline)" else "Unencrypted local audio (100% offline)"
                        }
                        offlineEntry.mainPssh.isNullOrBlank() -> strings.offlineAudio
                        offlineEntry.requiresOnlineLicense -> strings.needsOnlineLicense
                        else -> "Widevine offline license saved"
                    }
                    AboutInfoRow(strings.protectionLabel, licenseText)

                    val savedExtras = buildList {
                        if (localInfo?.hasLyricsFile == true || offlineEntry.hasLyrics) add(strings.lyricsLabel)
                        if (localInfo?.hasCreditsFile == true) add(strings.trackCredits)
                    }.joinToString(", ").ifBlank { "Audio only" }
                    AboutInfoRow(strings.savedOfflineLabel, savedExtras)

                    if (!offlineEntry.note.isNullOrBlank()) {
                        AboutInfoRow(strings.noteLabel, offlineEntry.note)
                    }

                    val pathToShow = localInfo?.directoryPath ?: offlineEntry.dirName
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.locationOnDevice,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = pathToShow,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val mainFileName = offlineEntry.mainFile
                            if (!mainFileName.isNullOrBlank()) {
                                Text(
                                    text = "${strings.mainFileLabel}: $mainFileName",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Song path", localInfo?.mainFilePath ?: pathToShow))
                                        copiedPath = true
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (copiedPath) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (copiedPath) strings.copied else strings.copyPath)
                                }
                            }
                        }
                    }
                } else {
                    AboutInfoRow(strings.statusLabel, strings.notDownloadedStreamingOnly)
                    Text(
                        text = "Download this song to store the audio, lyrics, and credits locally on your smartphone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Section 2: Audio Quality Characteristics
            AboutSectionCard(
                icon = if (effectiveQuality?.isLossless == true) Icons.Rounded.GraphicEq else Icons.Rounded.HighQuality,
                title = "Audio Quality",
            ) {
                if (effectiveQuality != null && effectiveQuality.hasAnyInfo) {
                    if (effectiveQuality.transcoded) {
                        AboutInfoRow("Processing", "Transcoded on device")
                        if (effectiveQuality.sourceSummary.isNotBlank()) {
                            AboutInfoRow("Original stream", effectiveQuality.sourceSummary)
                        }
                    }
                    if (effectiveQuality.codec.isNotBlank()) {
                        val codecText = when {
                            effectiveQuality.isHiRes -> "${effectiveQuality.codec} (Hi-Res Lossless)"
                            effectiveQuality.isLossless -> "${effectiveQuality.codec} (Lossless)"
                            else -> effectiveQuality.codec
                        }
                        AboutInfoRow("Codec", codecText)
                    }
                    if (effectiveQuality.effectiveBitrateKbps > 0) {
                        AboutInfoRow("Bitrate", "${effectiveQuality.effectiveBitrateKbps} kbps")
                    }
                    if (effectiveQuality.sampleRateHz > 0) {
                        AboutInfoRow("Sample rate", AudioQualityInfo.formatSampleRate(effectiveQuality.sampleRateHz))
                    }
                    if (effectiveQuality.bitDepth > 0) {
                        AboutInfoRow("Bit depth", "${effectiveQuality.bitDepth}-bit")
                    }
                    if (effectiveQuality.channels > 0) {
                        val chText = when (effectiveQuality.channels) {
                            1 -> "Mono (1 ch)"
                            2 -> "Stereo (2 ch)"
                            else -> "${effectiveQuality.channels} channels"
                        }
                        AboutInfoRow("Channels", chText)
                    }
                    if (effectiveQuality.group.isNotBlank()) {
                        AboutInfoRow("Stream profile", effectiveQuality.group)
                    }
                } else {
                    Text(
                        text = if (offlineEntry != null) {
                            "Exact audio characteristics were not recorded for this download."
                        } else {
                            "Download or play this song to inspect its active codec, bitrate, and sample rate."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val traits = credits?.audioTraits.orEmpty()
                if (traits.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Available on Apple Music",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        traits.map { formatAudioTrait(it) }.distinct().forEach { label ->
                            AssistChip(onClick = {}, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
            }

            // Section 3: Song Credits & Release Info
            AboutSectionCard(
                icon = Icons.Rounded.Info,
                title = "Credits & Release Info",
                trailing = {
                    if (loadingCredits) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(
                                "Loading…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            ) {
                AboutInfoRow("Artist", credits?.artist?.ifBlank { track.artist } ?: track.artist)
                val albumText = credits?.album?.ifBlank { track.album } ?: track.album
                if (albumText.isNotBlank()) AboutInfoRow("Album", albumText)
                credits?.composer?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("Composer", it) }
                credits?.releaseDate?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("Release date", it) }
                credits?.genres?.takeIf { it.isNotEmpty() }?.let { AboutInfoRow("Genre", it.joinToString(", ")) }
                credits?.recordLabel?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("Record label", it) }
                val trackNum = credits?.trackNumber?.takeIf { it > 0 } ?: track.trackNumber
                val trackTotal = credits?.trackCount ?: 0
                if (trackNum > 0) {
                    val disc = credits?.discNumber?.takeIf { it > 0 } ?: track.discNumber
                    val pos = buildString {
                        append(if (trackTotal > 0) "$trackNum of $trackTotal" else "$trackNum")
                        if (disc > 0) append(" (Disc $disc)")
                    }
                    AboutInfoRow("Track", pos)
                }
                credits?.isrc?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("ISRC", it) }
                credits?.attribution?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("Attribution", it) }
                credits?.copyright?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("Copyright", it) }

                val groups = credits?.creditGroups.orEmpty()
                if (groups.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    groups.forEachIndexed { idx, group ->
                        if (idx > 0) Spacer(Modifier.height(6.dp))
                        Text(
                            text = group.category,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        group.contributors.forEach { person ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = person.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                if (person.roles.isNotEmpty()) {
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = person.roles.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                } else if (offlineCreditsNotice) {
                    Text(
                        text = "Offline — full Apple Music credits will load automatically when online and be cached for offline viewing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(110.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatAudioTrait(raw: String): String = when (raw.lowercase()) {
    "hi-res-lossless" -> "Hi-Res Lossless"
    "lossless" -> "Lossless"
    "dolby-atmos", "atmos" -> "Dolby Atmos"
    "dolby-audio" -> "Dolby Audio"
    "spatial" -> "Spatial Audio"
    "lossy-stereo" -> "AAC Stereo"
    else -> raw.replace('-', ' ').replaceFirstChar { it.uppercase() }
}
