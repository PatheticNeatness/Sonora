package com.sonora.music.data

import android.content.Context
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.ReleaseDetail
import com.sonora.music.ui.stringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SyncTaskState(
    val key: String,
    val label: String,
    val progress: Float? = null,
    val startedAt: Long = System.currentTimeMillis(),
)

sealed interface SyncCompletion {
    val key: String

    data class LibrarySuccess(val data: LibraryData, val syncedAt: Long) : SyncCompletion {
        override val key: String = SyncCoordinator.KEY_LIBRARY
    }

    data class ReleaseSuccess(override val key: String, val detail: ReleaseDetail, val syncedAt: Long) : SyncCompletion

    data class Failure(override val key: String, val error: Throwable) : SyncCompletion
}

/**
 * Runs manual library, playlist, and album synchronizations in an application-scoped coroutine
 * backed by [SyncForegroundService] so syncing keeps making progress even when Sonora is minimized
 * or the screen is locked.
 */
class SyncCoordinator(
    context: Context,
    private val repo: MusicRepository,
    private val prefs: AppPrefs,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _activeTasks = MutableStateFlow<Map<String, SyncTaskState>>(emptyMap())
    val activeTasks: StateFlow<Map<String, SyncTaskState>> = _activeTasks.asStateFlow()

    private val _completions = MutableSharedFlow<SyncCompletion>(extraBufferCapacity = 16)
    val completions: SharedFlow<SyncCompletion> = _completions.asSharedFlow()

    private val _lastSyncTimestamps = MutableStateFlow<Map<String, Long>>(emptyMap())
    val lastSyncTimestamps: StateFlow<Map<String, Long>> = _lastSyncTimestamps.asStateFlow()

    fun syncLibrary() {
        val label = stringsFor(prefs.settings.value.language).syncingLibraryLabel
        startTask(KEY_LIBRARY, label) { updateProgress ->
            val data = repo.loadLibrary(force = true, onProgress = updateProgress)
            val syncedAt = repo.lastLibrarySyncedAt() ?: System.currentTimeMillis()
            _lastSyncTimestamps.update { it + (KEY_LIBRARY to syncedAt) }
            _completions.tryEmit(SyncCompletion.LibrarySuccess(data, syncedAt))
        }
    }

    fun syncPlaylist(loadKey: String, id: String, library: Boolean, title: String) {
        val label = stringsFor(prefs.settings.value.language).syncingPlaylistLabel(title)
        startTask(loadKey, label) { updateProgress ->
            val detail = repo.loadPlaylist(id, library = library, force = true, onProgress = updateProgress)
            val syncedAt = repo.lastPlaylistSyncedAt(id, library) ?: System.currentTimeMillis()
            _lastSyncTimestamps.update { it + (loadKey to syncedAt) }
            _completions.tryEmit(SyncCompletion.ReleaseSuccess(loadKey, detail, syncedAt))
        }
    }

    fun syncAlbum(loadKey: String, id: String, library: Boolean, title: String) {
        val label = stringsFor(prefs.settings.value.language).syncingPlaylistLabel(title)
        startTask(loadKey, label) { updateProgress ->
            val detail = repo.loadAlbum(id, library = library, force = true, onProgress = updateProgress)
            val syncedAt = repo.lastAlbumSyncedAt(id, library) ?: System.currentTimeMillis()
            _lastSyncTimestamps.update { it + (loadKey to syncedAt) }
            _completions.tryEmit(SyncCompletion.ReleaseSuccess(loadKey, detail, syncedAt))
        }
    }

    private fun startTask(
        key: String,
        label: String,
        block: suspend (updateProgress: (Float) -> Unit) -> Unit,
    ) {
        val accepted = synchronized(lock) {
            if (key in _activeTasks.value) {
                false
            } else {
                _activeTasks.value = _activeTasks.value + (key to SyncTaskState(key = key, label = label, progress = 0.04f))
                true
            }
        }
        if (!accepted) return
        SyncForegroundService.start(appContext)
        scope.launch {
            try {
                block { rawProgress ->
                    val clamped = rawProgress.coerceIn(0f, 1f)
                    synchronized(lock) {
                        val existing = _activeTasks.value[key] ?: return@synchronized
                        val next = maxOf(existing.progress ?: 0f, clamped)
                        if (next != existing.progress) {
                            _activeTasks.value = _activeTasks.value + (key to existing.copy(progress = next))
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                _completions.tryEmit(SyncCompletion.Failure(key, error))
            } finally {
                synchronized(lock) {
                    _activeTasks.value = _activeTasks.value - key
                }
            }
        }
    }

    companion object {
        const val KEY_LIBRARY = "library"
    }
}
