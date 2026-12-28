package com.sonora.music.download

import com.sonora.music.core.OfflineTrack
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.file.Files

private val generatedDirectory = Regex("audio_[0-9]+")
private fun pendingMarker(dir: File) = File(dir.parentFile, ".pending_${dir.name}")

/** Runs before the worker takes its first job. An unreadable index must never imply an empty one. */
internal fun recoverDownloads(root: File, indexedDirs: Set<String>?) {
    if (indexedDirs == null) return
    for (file in root.listFiles().orEmpty()) {
        if (Files.isSymbolicLink(file.toPath())) continue
        if (file.name.startsWith(".trash_") && file.name !in indexedDirs) {
            file.deleteRecursively()
            continue
        }
        if (!generatedDirectory.matches(file.name) || !file.isDirectory) continue
        val marker = pendingMarker(file)
        if (file.name in indexedDirs) {
            // The process may have stopped just after committing the index.
            marker.delete()
        } else if (marker.isFile || file.listFiles()?.any { it.name.endsWith(".part") } == true) {
            // Older versions only left a .part file as evidence of an interrupted transfer.
            if (file.deleteRecursively()) marker.delete()
        }
    }
}

/** The index points to the old directory until commit succeeds. Never overwrite it in place. */
internal suspend fun stageDownload(
    root: File,
    download: suspend (File) -> OfflineTrack,
    commit: (OfflineTrack) -> Unit,
) {
    root.mkdirs()
    val dir = Files.createTempDirectory(root.toPath(), "audio_").toFile()
    // Keep this outside the directory because a format retry can recreate the directory.
    val marker = pendingMarker(dir)
    try {
        if (!marker.createNewFile()) throw IOException("Could not mark the pending download.")
        val entry = download(dir)
        currentCoroutineContext().ensureActive()
        if (entry.requiresOnlineLicense) throw OfflineLicenseFailure()
        val main = entry.mainFile?.let { File(dir, it) }
        if (entry.dirName != dir.name || main == null || !main.isFile || main.length() == 0L) {
            throw IOException("The downloaded audio is missing or empty.")
        }
        commit(entry)
    } catch (failure: Throwable) {
        if (dir.deleteRecursively()) marker.delete()
        throw failure
    }
    marker.delete()
}

internal fun preserveExtras(oldDir: File, newDir: File, cover: File?): File? {
    for (name in listOf("lyrics.json", "credits.json")) {
        val old = File(oldDir, name)
        val target = File(newDir, name)
        if (old.isFile && !target.exists()) old.copyTo(target)
    }
    val copied = cover?.takeIf { it.isFile && it.parentFile == oldDir }
        ?.let { it.copyTo(File(newDir, it.name), overwrite = true) }
    if (copied != null) {
        newDir.listFiles()?.forEach { file ->
            val isCover = file.name.startsWith("cover.") || file.name.startsWith("cover_")
            if (file.isFile && isCover && file != copied) {
                file.delete()
            }
        }
    }
    return copied
}

internal fun shouldPreserveOldCover(
    old: OfflineTrack,
    replacement: OfflineTrack,
    oldCover: File?,
): Boolean {
    if (oldCover == null || !oldCover.isFile) return false
    if (replacement.artworkUri.isNullOrBlank()) return true
    // Custom covers applied via OfflineArtworkLookupDialog use a timestamped stem (`cover_1200_<ts>`).
    if (CUSTOM_COVER_NAME.matches(oldCover.name)) return true
    val oldQuality = old.artworkQuality ?: 0
    val newQuality = replacement.artworkQuality ?: 0
    return oldQuality >= newQuality
}

private val CUSTOM_COVER_NAME = Regex("""^cover_\d+_\d+\.[^.]+$""")
