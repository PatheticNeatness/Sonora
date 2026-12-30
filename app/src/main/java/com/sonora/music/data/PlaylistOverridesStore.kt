package com.sonora.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

@Serializable
data class PlaylistOverride(
    val coverUri: String? = null,
    val title: String? = null,
    val description: String? = null,
    val customTrackOrder: List<String>? = null,
) {
    val isEmpty: Boolean
        get() = coverUri == null && title == null && description == null && customTrackOrder == null
}

@Serializable
data class PlaylistOverridesData(
    val overrides: Map<String, PlaylistOverride> = emptyMap(),
    val hiddenIds: Set<String> = emptySet(),
)

/**
 * Local persistence for custom playlist cover images (Apple's web REST API does not support
 * uploading custom cover binaries) plus local fallback metadata/hide overrides when Apple's
 * web endpoints restrict library mutations.
 */
class PlaylistOverridesStore(context: Context) {
    private val appContext = context.applicationContext
    private val coversDir = File(appContext.filesDir, "playlist_covers")
    private val storeFile = File(appContext.filesDir, "playlist_overrides.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()

    private val _data = MutableStateFlow(load())
    val data: StateFlow<PlaylistOverridesData> = _data.asStateFlow()

    val current: PlaylistOverridesData
        get() = _data.value

    fun overrideFor(playlistId: String): PlaylistOverride? = _data.value.overrides[playlistId]

    fun isHidden(playlistId: String): Boolean = playlistId in _data.value.hiddenIds

    suspend fun saveCoverFromUri(playlistId: String, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val bitmap = runCatching {
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }
        }.getOrNull() ?: return@withContext null

        val square = centerCropAndScale(bitmap, 600)
        if (square !== bitmap) bitmap.recycle()

        coversDir.mkdirs()
        val file = File(coversDir, "${safeName(playlistId)}.jpg")
        val tmp = File(coversDir, "${safeName(playlistId)}.jpg.tmp")
        val ok = runCatching {
            FileOutputStream(tmp).use { out ->
                if (!square.compress(Bitmap.CompressFormat.JPEG, 88, out)) {
                    throw java.io.IOException("Failed to compress playlist cover")
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrElse {
            tmp.delete()
            false
        }
        square.recycle()
        if (!ok) return@withContext null

        val uriString = "${Uri.fromFile(file)}?v=${System.currentTimeMillis()}"
        updateLocked { state ->
            val prev = state.overrides[playlistId] ?: PlaylistOverride()
            state.copy(overrides = state.overrides + (playlistId to prev.copy(coverUri = uriString)))
        }
        uriString
    }

    fun clearCover(playlistId: String) {
        File(coversDir, "${safeName(playlistId)}.jpg").delete()
        updateLocked { state ->
            val prev = state.overrides[playlistId] ?: return@updateLocked state
            val updated = prev.copy(coverUri = null)
            val nextMap = if (updated.isEmpty) {
                state.overrides - playlistId
            } else {
                state.overrides + (playlistId to updated)
            }
            state.copy(overrides = nextMap)
        }
    }

    fun saveMetadataOverride(playlistId: String, title: String?, description: String?) {
        updateLocked { state ->
            val prev = state.overrides[playlistId] ?: PlaylistOverride()
            state.copy(
                overrides = state.overrides + (
                    playlistId to prev.copy(
                        title = title?.takeIf { it.isNotBlank() },
                        description = description,
                    )
                ),
            )
        }
    }

    fun clearMetadataOverride(playlistId: String) {
        updateLocked { state ->
            val prev = state.overrides[playlistId] ?: return@updateLocked state
            val updated = prev.copy(title = null, description = null)
            val nextMap = if (updated.isEmpty) state.overrides - playlistId else state.overrides + (playlistId to updated)
            state.copy(overrides = nextMap)
        }
    }

    fun saveTrackOrderOverride(playlistId: String, trackOrderKeys: List<String>) {
        if (trackOrderKeys.isEmpty()) {
            clearTrackOrderOverride(playlistId)
            return
        }
        updateLocked { state ->
            val prev = state.overrides[playlistId] ?: PlaylistOverride()
            state.copy(
                overrides = state.overrides + (
                    playlistId to prev.copy(customTrackOrder = trackOrderKeys)
                ),
            )
        }
    }

    fun clearTrackOrderOverride(playlistId: String) {
        updateLocked { state ->
            val prev = state.overrides[playlistId] ?: return@updateLocked state
            val updated = prev.copy(customTrackOrder = null)
            val nextMap = if (updated.isEmpty) state.overrides - playlistId else state.overrides + (playlistId to updated)
            state.copy(overrides = nextMap)
        }
    }

    fun hidePlaylist(playlistId: String) {
        updateLocked { state ->
            state.copy(hiddenIds = state.hiddenIds + playlistId)
        }
    }

    fun removePlaylistData(playlistId: String) {
        File(coversDir, "${safeName(playlistId)}.jpg").delete()
        updateLocked { state ->
            state.copy(
                overrides = state.overrides - playlistId,
                hiddenIds = state.hiddenIds - playlistId,
            )
        }
    }

    fun unhideAll() {
        updateLocked { state -> state.copy(hiddenIds = emptySet()) }
    }

    fun coversDirectory(): File = coversDir

    /**
     * Merges restored playlist metadata, hidden IDs, and local cover files from a backup archive.
     * Local cover URIs are rewritten to point inside this installation's [coversDir].
     */
    fun importBackup(
        incoming: PlaylistOverridesData,
        restoredCoverFiles: Map<String, File>,
    ): Int {
        coversDir.mkdirs()
        val now = System.currentTimeMillis()
        val normalizedOverrides = incoming.overrides.mapValues { (playlistId, ov) ->
            val localFile = restoredCoverFiles[playlistId]?.takeIf { it.isFile }
                ?: restoredCoverFiles[safeName(playlistId)]?.takeIf { it.isFile }
            val resolvedUri = if (localFile != null) {
                "${Uri.fromFile(localFile)}?v=$now"
            } else {
                ov.coverUri?.takeUnless { it.startsWith("file:", ignoreCase = true) }
            }
            ov.copy(coverUri = resolvedUri)
        }.filterValues { !it.isEmpty }

        updateLocked { state ->
            state.copy(
                overrides = state.overrides + normalizedOverrides,
                hiddenIds = state.hiddenIds + incoming.hiddenIds,
            )
        }
        return normalizedOverrides.size
    }

    private fun centerCropAndScale(source: Bitmap, targetSize: Int): Bitmap {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        val cropped = if (source.width == source.height) source else Bitmap.createBitmap(source, x, y, side, side)
        val scaled = if (side > targetSize) {
            Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        } else {
            cropped
        }
        if (cropped !== source && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun updateLocked(transform: (PlaylistOverridesData) -> PlaylistOverridesData) {
        synchronized(lock) {
            val next = transform(_data.value)
            _data.value = next
            runCatching {
                storeFile.parentFile?.mkdirs()
                val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
                tmp.writeText(json.encodeToString(next))
                if (!tmp.renameTo(storeFile)) {
                    tmp.copyTo(storeFile, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private fun load(): PlaylistOverridesData {
        if (!storeFile.exists()) return PlaylistOverridesData()
        return runCatching { json.decodeFromString<PlaylistOverridesData>(storeFile.readText()) }
            .getOrDefault(PlaylistOverridesData())
    }

    private fun safeName(id: String): String = id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
}
