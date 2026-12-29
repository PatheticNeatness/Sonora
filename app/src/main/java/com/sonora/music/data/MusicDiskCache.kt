package com.sonora.music.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DiskCacheEntry<T>(
    val savedAt: Long,
    val value: T,
)

/**
 * Lightweight atomic JSON disk cache stored under app-private storage so playlists, song lists,
 * library tabs, and charts paint instantaneously across app restarts and offline launches.
 */
class MusicDiskCache(
    private val rootDir: File,
    private val maxFiles: Int = 60,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }
    private val ioLock = Any()

    fun <T> read(key: String, serializer: KSerializer<T>): DiskCacheEntry<T>? = synchronized(ioLock) {
        val file = fileFor(key)
        if (!file.exists()) return null
        runCatching {
            val raw = file.readText()
            val entry = json.decodeFromString(DiskCacheEntry.serializer(serializer), raw)
            file.setLastModified(System.currentTimeMillis())
            entry
        }.onFailure {
            file.delete()
        }.getOrNull()
    }

    fun <T> write(key: String, value: T, serializer: KSerializer<T>, savedAt: Long = System.currentTimeMillis()) {
        synchronized(ioLock) {
            runCatching {
                rootDir.mkdirs()
                val target = fileFor(key)
                val tmp = File(rootDir, "${target.name}.tmp")
                val payload = json.encodeToString(
                    DiskCacheEntry.serializer(serializer),
                    DiskCacheEntry(savedAt = savedAt, value = value),
                )
                tmp.writeText(payload)
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                pruneLocked()
            }
        }
    }

    fun deleteByPrefix(prefix: String) = synchronized(ioLock) {
        val safePrefix = safeFileKey(prefix)
        rootDir.listFiles()?.forEach { file ->
            if (file.name.startsWith(safePrefix)) file.delete()
        }
    }

    fun deleteContaining(token: String) = synchronized(ioLock) {
        val safeToken = safeFileKey(token)
        rootDir.listFiles()?.forEach { file ->
            if (file.name.contains(safeToken)) file.delete()
        }
    }

    fun subCache(subdir: String, maxFiles: Int = 200): MusicDiskCache =
        MusicDiskCache(File(rootDir, safeFileKey(subdir)), maxFiles = maxFiles)

    fun rootDirectory(): File = rootDir

    fun clearAll() = synchronized(ioLock) {
        rootDir.listFiles()?.forEach { file ->
            if (file.isDirectory) file.deleteRecursively() else file.delete()
        }
    }

    private fun pruneLocked() {
        val files = rootDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") } ?: return
        if (files.size <= maxFiles) return
        files.sortedBy { it.lastModified() }
            .take(files.size - maxFiles)
            .forEach { it.delete() }
    }

    private fun fileFor(key: String): File = File(rootDir, "${safeFileKey(key)}.json")

    private fun safeFileKey(key: String): String =
        key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)
}
