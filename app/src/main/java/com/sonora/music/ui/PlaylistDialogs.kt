package com.sonora.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.data.MusicRepository
import com.sonora.music.data.PlaylistMembership
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Dialog to pick an existing Apple Music library playlist for [track] or create a new one.
 */
@Composable
fun AddToPlaylistDialog(
    track: Track,
    repo: MusicRepository,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalStrings.current
    var playlists by remember { mutableStateOf(emptyList<Playlist>()) }
    var membershipById by remember(track.stableKey) { mutableStateOf<Map<String, PlaylistMembership>>(emptyMap()) }
    var loading by remember { mutableStateOf(playlists.isEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var duplicateConfirmPlaylist by remember { mutableStateOf<Playlist?>(null) }

    fun performAddToPlaylist(playlist: Playlist) {
        busy = true
        error = null
        scope.launch {
            runUiCatching { repo.addTrackToLibraryPlaylist(playlist.id, track) }
                .onSuccess {
                    membershipById = membershipById + (playlist.id to PlaylistMembership.IN_PLAYLIST)
                    busy = false
                    onDismiss()
                    onFeedback(strings.addedToPlaylistNotice(playlist.title))
                }
                .onFailure { err ->
                    busy = false
                    error = err.message ?: strings.somethingWentWrong
                }
        }
    }

    LaunchedEffect(Unit) {
        playlists = repo.sortPlaylistsForUser(repo.peekLibrary()?.playlists.orEmpty())
        loading = playlists.isEmpty()
        runUiCatching { repo.loadLibraryPlaylists() }
            .onSuccess { playlists = repo.sortPlaylistsForUser(it) }
            .onFailure { if (playlists.isEmpty()) error = friendlyLoadMessage(it, "Could not load your playlists.", strings) }
        loading = false
    }

    LaunchedEffect(track.stableKey, playlists) {
        if (playlists.isEmpty()) return@LaunchedEffect
        val initial = repo.cachedPlaylistMembership(track, playlists)
        val merged = initial.mapValues { (id, status) ->
            val prev = membershipById[id]
            if (status == PlaylistMembership.CHECKING && prev != null && prev != PlaylistMembership.CHECKING) {
                prev
            } else {
                status
            }
        }
        membershipById = merged
        val toFetch = playlists.filter { merged[it.id] == PlaylistMembership.CHECKING }
        if (toFetch.isEmpty()) return@LaunchedEffect
        val limiter = Semaphore(4)
        coroutineScope {
            for (playlist in toFetch) {
                launch {
                    val status = limiter.withPermit {
                        repo.checkPlaylistContainsTrack(playlist.id, track)
                    }
                    membershipById = membershipById + (playlist.id to status)
                }
            }
        }
    }

    duplicateConfirmPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) duplicateConfirmPlaylist = null },
            title = { Text(strings.alreadyInPlaylistTitle) },
            text = { Text(strings.alreadyInPlaylistMessage(track.title, target.title)) },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        duplicateConfirmPlaylist = null
                        performAddToPlaylist(target)
                    },
                ) { Text(strings.addAnyway) }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { duplicateConfirmPlaylist = null },
                ) { Text(strings.cancel) }
            },
        )
    }

    if (showCreate) {
        PlaylistEditorDialog(
            title = strings.newPlaylist,
            initialName = "",
            initialDescription = "",
            initialCoverUrl = track.artworkUrl,
            hasCustomCover = false,
            confirmLabel = strings.createAndAdd,
            onDismiss = { showCreate = false },
            onSubmit = { name, desc, pickedCover, _, _ ->
                busy = true
                scope.launch {
                    runUiCatching {
                        repo.createLibraryPlaylist(
                            name = name,
                            description = desc,
                            initialTrack = track,
                            coverUri = pickedCover,
                        )
                    }.onSuccess { created ->
                        busy = false
                        showCreate = false
                        onDismiss()
                        onFeedback(strings.createdPlaylistWithTrackNotice(created.title, track.title))
                    }.onFailure { err ->
                        busy = false
                        error = err.message ?: strings.somethingWentWrong
                    }
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(strings.addToPlaylist) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${track.title} · ${track.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FilledTonalButton(
                    onClick = { showCreate = true },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.createNewPlaylist)
                }
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                    playlists.isEmpty() -> Text(
                        text = strings.noLibraryPlaylistsHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    else -> {
                        val listState = rememberLazyListState()
                        val isScrollable = listState.canScrollForward || listState.canScrollBackward
                        val inPlaylistCount = playlists.count { membershipById[it.id] == PlaylistMembership.IN_PLAYLIST }
                        val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
                        val dialogBg = AlertDialogDefaults.containerColor
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${strings.playlists} · ${playlists.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (inPlaylistCount > 0) {
                                Text(
                                    text = "${strings.inPlaylistStatus}: $inPlaylistCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawWithContent {
                                        drawContent()
                                        val info = listState.layoutInfo
                                        val total = info.totalItemsCount
                                        val visible = info.visibleItemsInfo.size
                                        if (total > visible && visible > 0 && (listState.canScrollForward || listState.canScrollBackward)) {
                                            val thumbWidth = 3.dp.toPx()
                                            val minThumbHeight = 28.dp.toPx()
                                            val trackHeight = size.height
                                            val thumbHeight = ((visible.toFloat() / total.toFloat()) * trackHeight)
                                                .coerceIn(minThumbHeight, trackHeight * 0.85f)
                                            val maxFirst = (total - visible).coerceAtLeast(1)
                                            val fraction = (listState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat())
                                                .coerceIn(0f, 1f)
                                            val topY = fraction * (trackHeight - thumbHeight)
                                            drawRoundRect(
                                                color = thumbColor,
                                                topLeft = Offset(size.width - thumbWidth, topY),
                                                size = Size(thumbWidth, thumbHeight),
                                                cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f),
                                            )
                                        }
                                    },
                            ) {
                                itemsIndexed(playlists, key = { index, pl -> "${pl.id}-$index" }) { _, playlist ->
                                    val membership = membershipById[playlist.id] ?: PlaylistMembership.CHECKING
                                    val isInPlaylist = membership == PlaylistMembership.IN_PLAYLIST
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !busy) {
                                                if (isInPlaylist) {
                                                    duplicateConfirmPlaylist = playlist
                                                } else {
                                                    performAddToPlaylist(playlist)
                                                }
                                            }
                                            .padding(vertical = 8.dp)
                                            .padding(end = if (isScrollable) 10.dp else 0.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Artwork(
                                            url = playlist.artworkUrl,
                                            contentDescription = null,
                                            modifier = Modifier.size(44.dp),
                                            sizePx = 200,
                                            shape = RoundedCornerShape(10.dp),
                                            icon = Icons.Rounded.Album,
                                            iconSize = 20.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isInPlaylist) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isInPlaylist) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val statusText = when (membership) {
                                                PlaylistMembership.IN_PLAYLIST -> strings.inPlaylistStatus
                                                PlaylistMembership.NOT_IN_PLAYLIST -> strings.notInPlaylistStatus
                                                PlaylistMembership.CHECKING -> strings.checkingPlaylistMembership
                                                PlaylistMembership.UNKNOWN -> null
                                            }
                                            val countText = if (playlist.trackCount >= 0) strings.trackCountText(playlist.trackCount) else null
                                            val subLine = listOfNotNull(countText, statusText).joinToString(" · ")
                                            if (subLine.isNotEmpty()) {
                                                Text(
                                                    text = subLine,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isInPlaylist) {
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        when (membership) {
                                            PlaylistMembership.IN_PLAYLIST -> Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                modifier = Modifier.size(26.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = strings.inPlaylistStatus,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                            PlaylistMembership.CHECKING -> Box(
                                                modifier = Modifier.size(26.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(15.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                )
                                            }
                                            PlaylistMembership.NOT_IN_PLAYLIST,
                                            PlaylistMembership.UNKNOWN -> Box(
                                                modifier = Modifier.size(26.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = strings.addToPlaylist,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                }
                            }
                            if (listState.canScrollForward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, dialogBg),
                                            ),
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(strings.close) }
        },
    )
}

/**
 * Dialog for creating or editing a library playlist's name, description, and cover image.
 */
@Composable
fun PlaylistEditorDialog(
    title: String,
    initialName: String,
    initialDescription: String,
    initialCoverUrl: String?,
    hasCustomCover: Boolean,
    confirmLabel: String,
    onDismiss: () -> Unit,
    allowLocalEdit: Boolean = false,
    onSubmit: (name: String, description: String, pickedCover: Uri?, clearCover: Boolean, localOnly: Boolean) -> Unit,
) {
    val strings = LocalStrings.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var pickedCover by remember { mutableStateOf<Uri?>(null) }
    var clearCover by remember { mutableStateOf(false) }
    var localOnly by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedCover = uri
            clearCover = false
        }
    }

    val previewUrl = when {
        pickedCover != null -> pickedCover.toString()
        clearCover -> null
        else -> initialCoverUrl
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Artwork(
                        url = previewUrl,
                        contentDescription = "Playlist cover",
                        modifier = Modifier
                            .size(72.dp)
                            .clickable {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        shape = RoundedCornerShape(16.dp),
                        icon = Icons.Rounded.Image,
                        iconSize = 28.dp,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        ) {
                            Text(if (previewUrl != null) strings.changeCover else strings.pickCover)
                        }
                        if (pickedCover != null || (hasCustomCover && !clearCover)) {
                            TextButton(
                                onClick = {
                                    pickedCover = null
                                    clearCover = true
                                },
                            ) {
                                Text(strings.resetCover)
                            }
                        }
                    }
                }
                Text(
                    text = strings.customCoversStoredLocallyHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.playlistNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.playlistDescriptionLabel) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (allowLocalEdit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = localOnly, onCheckedChange = { localOnly = it })
                        Text(strings.saveLocally)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(name.trim(), description.trim(), pickedCover, clearCover, localOnly) },
                enabled = name.trim().isNotEmpty(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

@Composable
internal fun DeletePlaylistDialog(title: String, onDismiss: () -> Unit, onConfirm: (Boolean) -> Unit) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.removePlaylistConfirmTitle(title)) },
        text = { Text(strings.removePlaylistConfirmMessage) },
        confirmButton = { Button(onClick = { onConfirm(false) }) { Text(strings.delete) } },
        dismissButton = {
            Column {
                TextButton(onClick = { onConfirm(true) }) { Text(strings.hideLocally) }
                TextButton(onClick = onDismiss) { Text(strings.cancel) }
            }
        },
    )
}
