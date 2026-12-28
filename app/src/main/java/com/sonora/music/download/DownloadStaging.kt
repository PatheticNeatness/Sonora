package com.sonora.music.download

import com.sonora.music.core.OfflineTrack
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** The index points to the old directory until commit succeeds. Never overwrite it in place. */
internal suspend fun stageDownload(
    root: File,
    download: suspend (File) -> OfflineTrack,
    commit: (OfflineTrack) -> Unit,
) {
    root.mkdirs()
    val dir = Files.createTempDirectory(root.toPath(), "audio_").toFile()
    try {
        val entry = download(dir)
        currentCoroutineContext().ensureActive()
        val main = entry.mainFile?.let { File(dir, it) }
        if (entry.dirName != dir.name || main == null || !main.isFile || main.length() == 0L) {
            throw IOException("The downloaded audio is missing or empty.")
        }
        commit(entry)
    } catch (failure: Throwable) {
        dir.deleteRecursively()
        throw failure
    }
}

internal fun preserveExtras(oldDir: File, newDir: File, cover: File?): File? {
    for (name in listOf("lyrics.json", "credits.json")) {
        val old = File(oldDir, name)
        val target = File(newDir, name)
        if (old.isFile && !target.exists()) old.copyTo(target)
    }
    return cover?.takeIf { it.isFile && it.parentFile == oldDir }
        ?.let { it.copyTo(File(newDir, it.name), overwrite = true) }
}
