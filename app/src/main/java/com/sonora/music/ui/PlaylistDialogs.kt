package com.sonora.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.sonora.music.core.Playlist
import com.sonora.music.core.Track
import com.sonora.music.data.MusicRepository
import kotlinx.coroutines.launch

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
    var loading by remember { mutableStateOf(playlists.isEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        playlists = repo.peekLibrary()?.playlists.orEmpty()
        loading = playlists.isEmpty()
        runUiCatching { repo.loadLibrary(force = false) }
            .onSuccess { playlists = it.playlists }
            .onFailure { if (playlists.isEmpty()) error = friendlyLoadMessage(it, "Could not load your playlists.", strings) }
        loading = false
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
                    else -> LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        itemsIndexed(playlists, key = { index, pl -> "${pl.id}-$index" }) { _, playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !busy) {
                                        busy = true
                                        error = null
                                        scope.launch {
                                            runUiCatching { repo.addTrackToLibraryPlaylist(playlist.id, track) }
                                                .onSuccess {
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
                                    .padding(vertical = 8.dp),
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
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (playlist.trackCount >= 0) {
                                        Text(
                                            text = strings.trackCountText(playlist.trackCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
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
