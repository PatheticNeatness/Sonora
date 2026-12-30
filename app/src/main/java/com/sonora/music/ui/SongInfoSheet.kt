package com.sonora.music.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.Album
import com.sonora.music.core.Artist
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.core.SongCredits
import com.sonora.music.core.Track
import com.sonora.music.core.downloadFor
import com.sonora.music.core.downloadIndex
import com.sonora.music.core.formatAudioQualityTrait
import com.sonora.music.core.formatBytes
import com.sonora.music.core.formatDuration
import com.sonora.music.data.MusicRepository
import com.sonora.music.download.DownloadRepository
import com.sonora.music.download.LocalTrackFileInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    onOpenArtist: ((Artist) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val offlineList by downloads.downloads.collectAsStateWithLifecycle()
    val offlineEntry = remember(track, offlineList) {
        offlineList.firstOrNull { it.track.matches(track) }
    }
    val offlineDir = remember(track.stableKey, offlineEntry) {
        if (offlineEntry != null) downloads.offlineDirFor(track) else null
    }

    var localInfo by remember(track.stableKey, offlineEntry) { mutableStateOf<LocalTrackFileInfo?>(null) }
    var credits by remember(track.stableKey) { mutableStateOf<SongCredits?>(null) }
    var loadingCredits by remember(track.stableKey) { mutableStateOf(credits == null && track.playableCatalogId != null) }
    var offlineCreditsNotice by remember(track.stableKey) { mutableStateOf(false) }
    var copiedPath by remember(track.stableKey) { mutableStateOf(false) }
    var resolvingArtist by remember(track.stableKey) { mutableStateOf(false) }
    var artistChoices by remember(track.stableKey) { mutableStateOf<List<Artist>>(emptyList()) }

    val triggerOpenArtist: () -> Unit = {
        val openCallback = onOpenArtist
        if (openCallback != null && !resolvingArtist && track.artist.isNotBlank()) {
            resolvingArtist = true
            scope.launch {
                val artists = runUiCatching { repo.resolveArtistsForTrack(track) }.getOrNull().orEmpty()
                resolvingArtist = false
                when (artists.size) {
                    0 -> AppNoticeBus.show(strings.artistNotFoundNotice)
                    1 -> {
                        onDismiss()
                        openCallback(artists.first())
                    }
                    else -> artistChoices = artists
                }
            }
        }
    }

    if (artistChoices.isNotEmpty() && onOpenArtist != null) {
        AlertDialog(
            onDismissRequest = { artistChoices = emptyList() },
            title = { Text(strings.chooseArtistTitle, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    artistChoices.forEach { artist ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    artistChoices = emptyList()
                                    onDismiss()
                                    onOpenArtist(artist)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Artwork(
                                    url = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(40.dp),
                                    shape = CircleShape,
                                    sizePx = 200,
                                    icon = Icons.Rounded.Person,
                                    iconSize = 20.dp,
                                )
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { artistChoices = emptyList() }) { Text(strings.close) }
            },
        )
    }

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
                    if (onOpenArtist != null && track.artist.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(enabled = !resolvingArtist, onClick = triggerOpenArtist)
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (resolvingArtist) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = strings.goToArtist,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                    }.joinToString(", ").ifBlank { strings.audioOnlyLabel }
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
                        text = strings.downloadToStoreLocallyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Section 2: Audio Quality Characteristics
            AboutSectionCard(
                icon = if (effectiveQuality?.isLossless == true) Icons.Rounded.GraphicEq else Icons.Rounded.HighQuality,
                title = strings.audioQualityTitle,
            ) {
                if (effectiveQuality != null && effectiveQuality.hasAnyInfo) {
                    if (effectiveQuality.transcoded) {
                        AboutInfoRow(strings.qualityProcessing, strings.qualityTranscodedOnDevice)
                        if (effectiveQuality.sourceSummary.isNotBlank()) {
                            AboutInfoRow(strings.qualityOriginalStream, effectiveQuality.sourceSummary)
                        }
                    }
                    if (effectiveQuality.codec.isNotBlank()) {
                        val codecText = when {
                            effectiveQuality.isHiRes -> "${effectiveQuality.codec} (Hi-Res Lossless)"
                            effectiveQuality.isLossless -> "${effectiveQuality.codec} (Lossless)"
                            else -> effectiveQuality.codec
                        }
                        AboutInfoRow(strings.qualityCodec, codecText)
                    }
                    if (effectiveQuality.effectiveBitrateKbps > 0) {
                        AboutInfoRow(strings.qualityBitrate, "${effectiveQuality.effectiveBitrateKbps} kbps")
                    }
                    if (effectiveQuality.sampleRateHz > 0) {
                        AboutInfoRow(strings.qualitySampleRate, AudioQualityInfo.formatSampleRate(effectiveQuality.sampleRateHz))
                    }
                    if (effectiveQuality.bitDepth > 0) {
                        AboutInfoRow(strings.qualityBitDepth, "${effectiveQuality.bitDepth}-bit")
                    }
                    if (effectiveQuality.channels > 0) {
                        AboutInfoRow(strings.qualityChannels, strings.channelsText(effectiveQuality.channels))
                    }
                    if (effectiveQuality.group.isNotBlank()) {
                        AboutInfoRow(strings.streamProfileLabel, effectiveQuality.group)
                    }
                } else {
                    Text(
                        text = if (offlineEntry != null) {
                            strings.audioCharacteristicsUnavailableOffline
                        } else {
                            strings.audioCharacteristicsPlayOrDownloadHint
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val traits = credits?.audioTraits.orEmpty()
                if (traits.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.availableOnAppleMusic,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        traits.map { formatAudioQualityTrait(it) }.distinct().forEach { label ->
                            AssistChip(onClick = {}, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
            }

            // Section 3: Song Credits & Release Info
            AboutSectionCard(
                icon = Icons.Rounded.Info,
                title = strings.creditsAndReleaseInfo,
                trailing = {
                    if (loadingCredits) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(
                                strings.loadingCredits,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            ) {
                val artistText = credits?.artist?.ifBlank { track.artist } ?: track.artist
                if (onOpenArtist != null && artistText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !resolvingArtist, onClick = triggerOpenArtist)
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(110.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = artistText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = strings.goToArtist,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                } else {
                    AboutInfoRow(strings.artist, artistText)
                }
                val albumText = credits?.album?.ifBlank { track.album } ?: track.album
                if (albumText.isNotBlank()) AboutInfoRow(strings.albumLabel, albumText)
                credits?.composer?.takeIf { it.isNotBlank() }?.let { AboutInfoRow(strings.composerLabel, it) }
                credits?.releaseDate?.takeIf { it.isNotBlank() }?.let { AboutInfoRow(strings.releaseDateLabel, it) }
                credits?.genres?.takeIf { it.isNotEmpty() }?.let { AboutInfoRow(strings.genreLabel, it.joinToString(", ")) }
                credits?.recordLabel?.takeIf { it.isNotBlank() }?.let { AboutInfoRow(strings.recordLabelTitle, it) }
                val trackNum = credits?.trackNumber?.takeIf { it > 0 } ?: track.trackNumber
                val trackTotal = credits?.trackCount ?: 0
                if (trackNum > 0) {
                    val disc = credits?.discNumber?.takeIf { it > 0 } ?: track.discNumber
                    val pos = buildString {
                        append(if (trackTotal > 0) "$trackNum / $trackTotal" else "$trackNum")
                        if (disc > 0) append(" · #$disc")
                    }
                    AboutInfoRow(strings.trackNumberLabel, pos)
                }
                credits?.isrc?.takeIf { it.isNotBlank() }?.let { AboutInfoRow("ISRC", it) }
                credits?.attribution?.takeIf { it.isNotBlank() }?.let { AboutInfoRow(strings.attributionLabel, it) }
                credits?.copyright?.takeIf { it.isNotBlank() }?.let { AboutInfoRow(strings.copyrightLabel, it) }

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
                        text = strings.creditsOfflineAutoHint,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AboutAlbumSheet(
    detail: ReleaseDetail,
    repo: MusicRepository,
    downloads: DownloadRepository,
    onOpenArtist: (() -> Unit)? = null,
    onLoadFullTracklist: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val offlineList by downloads.downloads.collectAsStateWithLifecycle()
    val offlineByKey = remember(offlineList) { offlineList.downloadIndex() }

    val uniqueTracks = remember(detail.tracks) { detail.tracks.distinctBy { it.stableKey } }
    val offlineEntries = remember(uniqueTracks, offlineByKey) {
        uniqueTracks.mapNotNull { offlineByKey.downloadFor(it) }
    }
    val totalOfflineBytes = remember(offlineEntries) { offlineEntries.sumOf { it.bytes } }
    val totalDurationMs = remember(detail.tracks) {
        detail.tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
    }

    var catalogAlbum by remember(detail.id, detail.isLibrary) { mutableStateOf<Album?>(null) }
    var loadingCatalog by remember(detail.id, detail.isLibrary) { mutableStateOf(false) }

    val needsEnrichment = detail.recordLabel.isBlank() ||
        detail.copyright.isBlank() ||
        detail.audioTraits.isEmpty() ||
        detail.appleMusicUrl.isNullOrBlank() ||
        detail.description.isBlank()

    LaunchedEffect(detail.id, detail.isLibrary) {
        if (!needsEnrichment) return@LaunchedEffect
        loadingCatalog = true
        catalogAlbum = runUiCatching { repo.resolveCatalogAlbum(detail) }.getOrNull()
        loadingCatalog = false
    }

    val effectiveReleaseDate = detail.releaseDate.ifBlank { catalogAlbum?.releaseDate.orEmpty() }
    val effectiveGenre = detail.genre.ifBlank { catalogAlbum?.genre.orEmpty() }
    val effectiveRecordLabel = detail.recordLabel.ifBlank { catalogAlbum?.recordLabel.orEmpty() }
    val effectiveCopyright = detail.copyright.ifBlank { catalogAlbum?.copyright.orEmpty() }
    val effectiveNotes = detail.description.ifBlank { catalogAlbum?.editorialNotes.orEmpty() }
    val effectiveTraits = remember(detail.audioTraits, catalogAlbum?.audioTraits) {
        (detail.audioTraits + catalogAlbum?.audioTraits.orEmpty())
            .map { formatAudioQualityTrait(it) }
            .distinct()
    }
    val effectiveIsExplicit = detail.isExplicit || (catalogAlbum?.isExplicit == true)
    val effectiveIsSingle = detail.isSingle || (catalogAlbum?.isSingle == true)
    val effectiveTrackCount = maxOf(detail.trackCount, catalogAlbum?.trackCount ?: 0, detail.tracks.size)
    val appleMusicWebUrl = remember(detail, catalogAlbum) {
        repo.albumAppleMusicUrl(detail, catalogAlbum)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Artwork(
                    url = detail.artworkUrl ?: detail.tracks.firstNotNullOfOrNull { it.artworkUrl },
                    contentDescription = detail.title,
                    modifier = Modifier.size(72.dp),
                    shape = RoundedCornerShape(16.dp),
                    sizePx = 400,
                    icon = Icons.Rounded.Album,
                    iconSize = 28.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (effectiveIsExplicit) {
                            Icon(
                                Icons.Rounded.Explicit,
                                contentDescription = "Explicit",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (detail.artist.isNotBlank()) {
                        if (onOpenArtist != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        onDismiss()
                                        onOpenArtist()
                                    }
                                    .padding(vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = detail.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = strings.goToArtist,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            Text(
                                text = detail.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val meta = buildList {
                        if (effectiveTrackCount > 0) add(strings.trackCountText(effectiveTrackCount))
                        if (totalDurationMs > 0L) add(formatDuration(totalDurationMs))
                        if (effectiveReleaseDate.length >= 4) add(effectiveReleaseDate.take(4))
                    }.joinToString(" · ")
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

            // Section 1: Album Details & Release Info
            AboutSectionCard(
                icon = Icons.Rounded.Album,
                title = strings.albumDetailsTitle,
                trailing = if (loadingCatalog) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(
                                strings.loadingAlbumInfo,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else null,
            ) {
                if (detail.artist.isNotBlank()) {
                    AboutInfoRow(strings.artist, detail.artist)
                }
                if (effectiveReleaseDate.isNotBlank()) {
                    AboutInfoRow(strings.releaseDateLabel, effectiveReleaseDate)
                }
                if (effectiveGenre.isNotBlank()) {
                    AboutInfoRow(strings.genreLabel, effectiveGenre)
                }
                if (effectiveTrackCount > 0) {
                    val tracksText = buildString {
                        append(strings.trackCountText(effectiveTrackCount))
                        if (effectiveIsSingle) append(" · ${strings.releaseTypeSingle}")
                    }
                    AboutInfoRow(strings.tracksLabel, tracksText)
                }
                if (totalDurationMs > 0L) {
                    AboutInfoRow(strings.totalDurationLabel, formatDuration(totalDurationMs))
                }
                if (effectiveRecordLabel.isNotBlank()) {
                    AboutInfoRow(strings.recordLabelTitle, effectiveRecordLabel)
                }
                if (effectiveCopyright.isNotBlank()) {
                    AboutInfoRow(strings.copyrightLabel, effectiveCopyright)
                }
                if (effectiveNotes.isNotBlank()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = strings.editorialNotesLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = effectiveNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Section 2: Audio Quality & Offline Downloads
            AboutSectionCard(
                icon = Icons.Rounded.HighQuality,
                title = strings.audioQualityTitle,
            ) {
                if (effectiveTraits.isNotEmpty()) {
                    Text(
                        text = strings.availableOnAppleMusic,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        effectiveTraits.forEach { label ->
                            AssistChip(onClick = {}, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
                val offlineSummary = if (offlineEntries.isNotEmpty()) {
                    strings.albumOfflineSummary(offlineEntries.size, uniqueTracks.size.coerceAtLeast(offlineEntries.size), formatBytes(totalOfflineBytes))
                } else {
                    strings.albumNotDownloaded
                }
                AboutInfoRow(strings.statusLabel, offlineSummary)
                val downloadedTags = remember(offlineEntries) {
                    offlineEntries.mapNotNull { it.quality?.shortTag()?.takeIf { tag -> tag.isNotBlank() } }.distinct()
                }
                if (downloadedTags.isNotEmpty()) {
                    AboutInfoRow(strings.qualityCodec, downloadedTags.joinToString(" · "))
                }
            }

            // Quick Actions: Load full Apple Music tracklist / Open on Apple Music web
            if (detail.isLibrary && onLoadFullTracklist != null) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onLoadFullTracklist()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.loadAlbumFromAppleMusic)
                }
            }
            if (!appleMusicWebUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(appleMusicWebUrl)))
                        } catch (_: Throwable) {
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.openOnAppleMusicWeb)
                }
            }
        }
    }
}
