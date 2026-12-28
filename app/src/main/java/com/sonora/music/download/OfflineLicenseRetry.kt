package com.sonora.music.download

import com.sonora.music.core.OfflineTrack
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

/** Save each issued license immediately so an intro failure doesn't lose the main license. */
internal suspend fun OfflineTrack.requestMissingLicenses(
    acquire: suspend (String) -> String,
    persist: (OfflineTrack) -> Unit,
) {
    if (!requiresOnlineLicense) return
    var saved = this
    if (mainKeySetId.isNullOrBlank()) {
        saved = saved.copy(mainKeySetId = acquire(requireNotNull(mainPssh)))
        persist(saved)
    }
    if (saved.requiresOnlineLicense) {
        currentCoroutineContext().ensureActive()
        persist(saved.copy(introKeySetId = acquire(requireNotNull(introPssh))))
    }
}

private const val LEGACY_NOTICE = "Full audio saved locally · brief license check needed on play"

/** Merge only license fields. The user may have edited the cover or replaced the download. */
internal fun List<OfflineTrack>.mergeLicenseUpdate(licensed: OfflineTrack): List<OfflineTrack> {
    val index = indexOfFirst { it.dirName == licensed.dirName }
    if (index < 0) throw IOException("Download removed")
    val current = this[index]
    val note = if (current.note == LEGACY_NOTICE) null else current.note?.removeSuffix(" · $LEGACY_NOTICE")
    val updated = current.copy(
        mainKeySetId = licensed.mainKeySetId,
        introKeySetId = licensed.introKeySetId,
        note = if (licensed.requiresOnlineLicense) current.note else note,
    )
    return toMutableList().apply { set(index, updated) }
}
