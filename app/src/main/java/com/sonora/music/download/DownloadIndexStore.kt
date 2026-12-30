package com.sonora.music.download

import com.sonora.music.core.OfflineTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** The worker must load a valid snapshot before the first write, even after a failed restart. */
internal class DownloadIndexStore(private val file: File) {
    private val backup = File(file.parentFile, "${file.name}.bak")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var writable = false

    @Synchronized
    fun load(): List<OfflineTrack> {
        writable = false
        if (Files.notExists(file.toPath()) && Files.notExists(backup.toPath())) {
            writable = true
            return emptyList()
        }
        val entries = try {
            json.decodeFromString<List<OfflineTrack>>(file.readText())
        } catch (failure: Exception) {
            val recovered = try {
                json.decodeFromString<List<OfflineTrack>>(backup.readText())
            } catch (missing: Exception) {
                throw IOException("Cannot read downloads or backup", failure)
            }
            if (file.exists()) file.copyTo(File(file.parentFile, "${file.name}.damaged-${System.nanoTime()}"))
            replace(file, json.encodeToString(recovered))
            recovered
        }
        // Seed the mirror for installations upgrading from a single-file index.
        runCatching { replace(backup, json.encodeToString(entries)) }
        writable = true
        return entries
    }

    @Synchronized
    fun save(entries: List<OfflineTrack>) {
        if (!writable) throw IOException("Downloads need recovery")
        val payload = json.encodeToString(entries)
        replace(file, payload)
        // The commit is durable. A mirror failure must never roll back the new audio directory.
        runCatching { replace(backup, payload) }
    }

    private fun replace(target: File, payload: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        try {
            temp.outputStream().use {
                it.write(payload.toByteArray())
                it.fd.sync()
            }
            Files.move(temp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}

/** Called under the repository lock. Only return obsolete directories after a durable save. */
internal fun DownloadIndexStore.commitRestore(
    updated: List<OfflineTrack>,
    visible: MutableStateFlow<List<OfflineTrack>>,
): Set<String> {
    val retired = visible.value.mapTo(mutableSetOf()) { it.dirName }
    retired.removeAll(updated.map { it.dirName }.toSet())
    save(updated)
    visible.value = updated
    return retired
}
