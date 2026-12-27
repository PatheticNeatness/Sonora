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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.core.AudioQualityInfo
import com.sonora.music.core.formatDuration
import com.sonora.music.playback.PlaybackCoordinator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    playback: PlaybackCoordinator,
    artworkBackground: Boolean = true,
    animateBackground: Boolean = true,
    onBack: () -> Unit,
) {
    val state by playback.state.collectAsStateWithLifecycle()
    val now = state.nowPlaying
    var showQualityDialog by remember { mutableStateOf(false) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val useArtworkBg = artworkBackground && now != null
    val palette = if (useArtworkBg) rememberArtworkPalette(now?.track?.artworkUrl) else ArtworkColorPalette.Default

    // Keep system bar icons light while the rich dark artwork backdrop is displayed.
    val view = LocalView.current
    DisposableEffect(useArtworkBg, view) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        if (useArtworkBg && controller != null) {
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (useArtworkBg && controller != null) {
                prevLightStatus?.let { controller.isAppearanceLightStatusBars = it }
                prevLightNav?.let { controller.isAppearanceLightNavigationBars = it }
            }
        }
    }

    val fgPrimary = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onSurface
    val fgSecondary = if (useArtworkBg) Color.White.copy(alpha = 0.74f) else MaterialTheme.colorScheme.onSurfaceVariant
    val fgSubtle = if (useArtworkBg) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)

    if (showQualityDialog && now != null) {
        val q = now.quality
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Audio Quality") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    QualityDetailRow("Source", now.sourceLabel)
                    if (q != null && q.hasAnyInfo) {
                        if (q.codec.isNotBlank()) {
                            val tier = when {
                                q.isHiRes -> "${q.codec} (Hi-Res Lossless)"
                                q.isLossless -> "${q.codec} (Lossless)"
                                else -> q.codec
                            }
                            QualityDetailRow("Codec", tier)
                        }
                        if (q.bitrateKbps > 0) QualityDetailRow("Bitrate", "${q.bitrateKbps} kbps")
                        if (q.sampleRateHz > 0) QualityDetailRow("Sample rate", AudioQualityInfo.formatSampleRate(q.sampleRateHz))
                        if (q.bitDepth > 0) QualityDetailRow("Bit depth", "${q.bitDepth}-bit")
                        if (q.channels > 0) {
                            QualityDetailRow(
                                "Channels",
                                when (q.channels) {
                                    1 -> "Mono"
                                    2 -> "Stereo"
                                    else -> "${q.channels} channels"
                                },
                            )
                        }
                    } else {
                        Text(
                            "Stream details will appear once audio starts decoding.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) { Text("Close") }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (useArtworkBg) {
            ArtworkMeshBackground(
                palette = palette,
                animate = animateBackground,
                modifier = Modifier.matchParentSize(),
            )
        }
        CompositionLocalProvider(LocalContentColor provides fgPrimary) {
            Scaffold(
                containerColor = if (useArtworkBg) Color.Transparent else MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopAppBar(
                        colors = if (useArtworkBg) {
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                scrolledContainerColor = Color.Black.copy(alpha = 0.25f),
                                titleContentColor = fgPrimary,
                                navigationIconContentColor = fgPrimary,
                            )
                        } else {
                            TopAppBarDefaults.topAppBarColors()
                        },
                        title = {
                            Column {
                                Text("Now Playing", fontWeight = FontWeight.SemiBold, color = fgPrimary)
                                if (now != null) {
                                    Text(
                                        now.sourceLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fgSecondary,
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = fgPrimary)
                            }
                        },
                    )
                },
            ) { padding ->
                if (now == null) {
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        EmptyState(
                            icon = Icons.Rounded.PlayArrow,
                            title = "Nothing playing",
                            message = "Pick a song from Home, Search or your Library to start listening.",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    return@Scaffold
                }

                val duration = state.durationMs.coerceAtLeast(0L)
                var dragging by remember(now.track.stableKey) { mutableStateOf(false) }
                var dragValue by remember(now.track.stableKey) { mutableFloatStateOf(0f) }
                val sliderValue = if (dragging) dragValue else state.positionMs.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f))

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = navBottom + 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(36.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (useArtworkBg) 14.dp else 2.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (useArtworkBg) Color.Black.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Artwork(
                                url = now.track.artworkUrl,
                                contentDescription = now.track.title,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                shape = RoundedCornerShape(36.dp),
                                sizePx = 1000,
                                iconSize = 80.dp,
                            )
                        }
                    }

                    if (!state.notice.isNullOrBlank()) {
                        item {
                            Surface(
                                color = if (useArtworkBg) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.tertiaryContainer,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        state.notice.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { playback.dismissNotice() }) {
                                        Text("Dismiss", color = if (useArtworkBg) Color.White else MaterialTheme.colorScheme.onTertiaryContainer)
                                    }
                                }
                            }
                        }
                    }
                    if (!state.error.isNullOrBlank()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Error,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        state.error.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { playback.clearError() }) { Text("Dismiss") }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = now.track.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = fgPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (now.track.isExplicit) {
                                Icon(
                                    Icons.Rounded.Explicit,
                                    contentDescription = "Explicit",
                                    tint = fgSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            text = now.track.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = fgSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    item {
                        Slider(
                            value = sliderValue,
                            onValueChange = {
                                dragging = true
                                dragValue = it
                            },
                            onValueChangeFinished = {
                                playback.seekTo(dragValue.toLong())
                                dragging = false
                            },
                            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                            enabled = duration > 0L,
                            colors = if (useArtworkBg) {
                                SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                                )
                            } else {
                                SliderDefaults.colors()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                formatDuration((if (dragging) dragValue.toLong() else state.positionMs).coerceAtLeast(0L)),
                                style = MaterialTheme.typography.labelMedium,
                                color = fgSecondary,
                            )
                            Text(
                                formatDuration(duration),
                                style = MaterialTheme.typography.labelMedium,
                                color = fgSecondary,
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            IconButton(onClick = { playback.toggleShuffle() }) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    contentDescription = if (state.shuffle) "Shuffle on" else "Shuffle off",
                                    tint = when {
                                        state.shuffle && useArtworkBg -> Color.White
                                        state.shuffle -> MaterialTheme.colorScheme.primary
                                        else -> fgSubtle
                                    },
                                )
                            }
                            FilledTonalIconButton(
                                onClick = { playback.previous() },
                                enabled = state.hasPrevious,
                                colors = if (useArtworkBg) {
                                    IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.16f),
                                        contentColor = Color.White,
                                        disabledContainerColor = Color.White.copy(alpha = 0.08f),
                                        disabledContentColor = Color.White.copy(alpha = 0.35f),
                                    )
                                } else {
                                    IconButtonDefaults.filledTonalIconButtonColors()
                                },
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(30.dp))
                            }
                            FilledIconButton(
                                onClick = { playback.togglePlayPause() },
                                colors = if (useArtworkBg) {
                                    IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF141218),
                                    )
                                } else {
                                    IconButtonDefaults.filledIconButtonColors()
                                },
                                modifier = Modifier.size(76.dp),
                                shape = CircleShape,
                            ) {
                                if (state.isLoading || state.isBuffering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(30.dp),
                                        strokeWidth = 3.dp,
                                        color = if (useArtworkBg) Color(0xFF141218) else MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            FilledTonalIconButton(
                                onClick = { playback.next() },
                                enabled = state.hasNext,
                                colors = if (useArtworkBg) {
                                    IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = Color.White.copy(alpha = 0.16f),
                                        contentColor = Color.White,
                                        disabledContainerColor = Color.White.copy(alpha = 0.08f),
                                        disabledContentColor = Color.White.copy(alpha = 0.35f),
                                    )
                                } else {
                                    IconButtonDefaults.filledTonalIconButtonColors()
                                },
                                modifier = Modifier.size(56.dp),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(30.dp))
                            }
                            IconButton(onClick = { playback.cycleRepeat() }) {
                                val repeatOn = state.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF
                                Icon(
                                    imageVector = if (state.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = when (state.repeatMode) {
                                        androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat one"
                                        androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat all"
                                        else -> "Repeat off"
                                    },
                                    tint = when {
                                        repeatOn && useArtworkBg -> Color.White
                                        repeatOn -> MaterialTheme.colorScheme.primary
                                        else -> fgSubtle
                                    },
                                )
                            }
                        }
                    }

                    // Subtle audio quality pill placed below the playback controls.
                    val quality = now.quality
                    if (quality != null && quality.hasAnyInfo) {
                        item {
                            Surface(
                                color = if (useArtworkBg) {
                                    Color.White.copy(alpha = 0.10f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                },
                                contentColor = fgSubtle,
                                shape = CircleShape,
                                modifier = Modifier
                                    .padding(top = 2.dp, bottom = 4.dp)
                                    .clickable { showQualityDialog = true },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (quality.isLossless) Icons.Rounded.GraphicEq else Icons.Rounded.HighQuality,
                                        contentDescription = "Audio quality",
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = quality.badgeLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Up next",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgPrimary,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }

                    val upcomingStart = state.index + 1
                    if (upcomingStart in state.queue.indices) {
                        itemsIndexed(
                            items = state.queue.subList(upcomingStart, state.queue.size).take(20),
                            key = { index, track -> "up-${track.stableKey}-$index" },
                        ) { index, track ->
                            Surface(
                                color = if (useArtworkBg) Color.White.copy(alpha = 0.07f) else Color.Transparent,
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                TrackRow(
                                    track = track,
                                    showArtwork = true,
                                    onClick = { playback.playFromQueue(upcomingStart + index) },
                                    downloadState = TrackDownloadState.NONE,
                                    onDownload = {},
                                    showDownload = false,
                                    titleColor = fgPrimary,
                                    subtitleColor = fgSecondary,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    } else {
                        item {
                            Text(
                                text = "End of queue",
                                style = MaterialTheme.typography.bodyMedium,
                                color = fgSecondary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            )
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun QualityDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
