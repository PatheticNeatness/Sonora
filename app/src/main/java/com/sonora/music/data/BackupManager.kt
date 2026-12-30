package com.sonora.music.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.sonora.music.BuildConfig
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AppPrefsBackup
import com.sonora.music.core.AppleSession
import com.sonora.music.core.OfflineKind
import com.sonora.music.core.OfflineTrack
import com.sonora.music.core.SongCredits
import com.sonora.music.core.Track
import com.sonora.music.download.DownloadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

const val BACKUP_SCHEMA_VERSION = 1

private const val ENTRY_MANIFEST = "manifest.json"
private const val ENTRY_SETTINGS = "settings.json"
private const val ENTRY_SESSION = "session.json"
private const val ENTRY_PLAYLIST_OVERRIDES = "playlist_overrides.json"
private const val ENTRY_LISTENING_HISTORY = "listening_history.json"
private const val ENTRY_OFFLINE_MANIFEST = "offline_manifest.json"
private const val DIR_PLAYLIST_COVERS = "playlist_covers/"
private const val DIR_MUSIC_CACHE = "music_cache/"
private const val DIR_OFFLINE = "offline/"
private const val STREAM_BUFFER_BYTES = 32 * 1024
private const val MAX_JSON_ENTRY_BYTES = 24L * 1024L * 1024L

data class BackupOptions(
    val includeSettings: Boolean = true,
    val includePlaylists: Boolean = true,
    val includeSession: Boolean = false,
    val includeOfflineTracks: Boolean = true,
    val includeOfflineAudio: Boolean = true,
) {
    val hasAnySelection: Boolean
        get() = includeSettings || includePlaylists || includeSession || includeOfflineTracks
}

@Serializable
data class BackupManifest(
    val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
    val appVersionName: String = "",
    val appVersionCode: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val includesSettings: Boolean = false,
    val includesSession: Boolean = false,
    val sessionStorefront: String? = null,
    val includesPlaylists: Boolean = false,
    val playlistOverrideCount: Int = 0,
    val playlistCoverCount: Int = 0,
    val cacheSnapshotCount: Int = 0,
    val includesOfflineTracks: Boolean = false,
    val offlineTrackCount: Int = 0,
    val portableAudioCount: Int = 0,
    val portableAudioBytes: Long = 0L,
)

@Serializable
data class OfflineBackupEntry(
    val offlineTrack: OfflineTrack,
    val archiveDirName: String,
    val audioIncluded: Boolean,
    val artworkFileName: String? = null,
)

data class PortableAudioSummary(
    val totalOfflineCount: Int,
    val portableCount: Int,
    val portableBytes: Long,
    val deviceBoundCount: Int,
)

data class ExportResult(
    val manifest: BackupManifest,
    val archiveBytes: Long,
)

data class ImportResult(
    val manifest: BackupManifest,
    val restoredSettings: Boolean,
    val restoredSession: Boolean,
    val restoredPlaylistOverrides: Int,
    val restoredPlaylistCovers: Int,
    val restoredCacheSnapshots: Int,
    val restoredOfflineAudio: Int,
    val tracksNeedingDownload: List<Track>,
)

enum class BackupPhase { IDLE, EXPORTING, INSPECTING, IMPORTING }

data class BackupJobState(
    val phase: BackupPhase = BackupPhase.IDLE,
    val progress: Float = -1f,
    val lastExportResult: ExportResult? = null,
    val exportError: String? = null,
    val pendingImportUri: Uri? = null,
    val pendingImportManifest: BackupManifest? = null,
    val lastImportResult: ImportResult? = null,
    val importError: String? = null,
) {
    val isBusy: Boolean get() = phase != BackupPhase.IDLE
}

internal data class BackupExportSource(
    val appVersionName: String,
    val appVersionCode: Int,
    val settings: AppPrefsBackup?,
    val session: AppleSession?,
    val playlistOverrides: PlaylistOverridesData?,
    val playlistCoversDir: File?,
    val musicCacheDir: File?,
    val offlineTracks: List<OfflineTrack>,
    val offlineRootDir: File?,
    val listeningHistory: ListeningHistoryData? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

internal data class StagedBackup(
    val manifest: BackupManifest,
    val settings: AppPrefsBackup?,
    val session: AppleSession?,
    val playlistOverrides: PlaylistOverridesData?,
    val listeningHistory: ListeningHistoryData? = null,
    val offlineEntries: List<OfflineBackupEntry>,
    val stagedCoversDir: File,
    val stagedCacheDir: File,
    val stagedOfflineDir: File,
)

internal val backupJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

/**
 * Resolves a ZIP entry name safely beneath [baseDir], rejecting Zip-Slip traversals,
 * absolute paths, Windows drive letters, backslashes, and control characters.
 */
internal fun safeZipChild(baseDir: File, entryName: String): File? {
    if (entryName.isBlank()) return null
    if ('\\' in entryName || ':' in entryName || '\u0000' in entryName) return null
    if (entryName.startsWith('/')) return null
    val trimmed = entryName.trimEnd('/')
    if (trimmed.isEmpty()) return null
    val segments = trimmed.split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
    val baseCanonical = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
    val candidate = runCatching { File(baseCanonical, trimmed).canonicalFile }.getOrNull() ?: return null
    val basePrefix = baseCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
    if (!candidate.path.startsWith(basePrefix)) return null
    return candidate
}

/** Builds a portable RFC-3986 `file:///...` URI string that works on both Android and JVM tests. */
internal fun localFileUri(file: File, version: Long): String {
    val ascii = file.toURI().toASCIIString().replaceFirst(Regex("^file:/(?!/)"), "file:///")
    return "$ascii?v=$version"
}

/**
 * Only offline downloads without a device-bound Widevine PSSH (`mainPssh.isNullOrBlank()`) have
 * portable local audio files that remain playable after reinstalling or switching devices.
 */
internal fun isPortableOfflineTrack(entry: OfflineTrack): Boolean =
    entry.mainPssh.isNullOrBlank() && !entry.mainFile.isNullOrBlank()

private fun safeDirSegment(raw: String, fallback: String): String {
    val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').take(80)
    return cleaned.ifBlank { fallback }
}

private fun isPrecompressedMedia(fileName: String): Boolean {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext in setOf("m4a", "mp4", "m4s", "mp3", "aac", "flac", "opus", "ogg", "jpg", "jpeg", "png", "webp")
}

private fun isExportableCoverFile(file: File): Boolean {
    if (!file.isFile || file.length() <= 0L) return false
    val name = file.name.lowercase()
    if (name.endsWith(".tmp") || name.endsWith(".part")) return false
    return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")
}

private fun isExportableCacheFile(file: File): Boolean {
    if (!file.isFile || file.length() <= 0L || file.length() > MAX_JSON_ENTRY_BYTES) return false
    val name = file.name
    if (name.endsWith(".tmp") || !name.endsWith(".json")) return false
    return true
}

private fun resolveOfflineCoverFile(trackDir: File, entry: OfflineTrack): File? {
    val uriStr = entry.artworkUri?.takeIf { it.isNotBlank() }
    if (uriStr != null && uriStr.startsWith("file:", ignoreCase = true)) {
        val rawPath = uriStr.substringBefore('?').substringBefore('#')
        val name = rawPath.substringAfterLast('/')
        if (name.isNotBlank() && '/' !in name && '\\' !in name) {
            val exact = File(trackDir, name)
            if (exact.isFile && exact.length() > 0L) return exact
        }
    }
    return trackDir.listFiles()
        ?.filter { it.isFile && it.name.startsWith("cover", ignoreCase = true) && isExportableCoverFile(it) }
        ?.maxByOrNull { it.lastModified() }
}

private fun collectOfflineFilesToExport(
    trackDir: File,
    entry: OfflineTrack,
    includeAudio: Boolean,
): Pair<List<File>, File?> {
    if (!trackDir.isDirectory) return emptyList<File>() to null
    val files = linkedSetOf<File>()
    val cover = resolveOfflineCoverFile(trackDir, entry)
    if (cover != null) files += cover
    File(trackDir, "lyrics.json").takeIf { it.isFile && it.length() > 0L }?.let { files += it }
    File(trackDir, MusicRepository.CREDITS_FILE_NAME).takeIf { it.isFile && it.length() > 0L }?.let { files += it }

    if (includeAudio && isPortableOfflineTrack(entry)) {
        val mainName = entry.mainFile
        val mainFile = mainName?.let { File(trackDir, it) }?.takeIf { it.isFile && it.length() > 0L }
        if (mainFile != null) {
            files += mainFile
            entry.introFile?.takeIf { it.isNotBlank() }?.let { introName ->
                File(trackDir, introName).takeIf { it.isFile && it.length() > 0L }?.let { files += it }
            }
            if (mainFile.name.endsWith(".m3u8", ignoreCase = true)) {
                trackDir.listFiles()?.forEach { child ->
                    if (child.isFile && child.length() > 0L &&
                        !child.name.endsWith(".tmp") && !child.name.endsWith(".part") &&
                        (child.name.endsWith(".m4s") || child.name.endsWith(".mp4") || child.name.endsWith(".m3u8"))
                    ) {
                        files += child
                    }
                }
            }
        }
    }
    return files.toList() to cover
}

private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
    var bytesWritten: Long = 0L
        private set

    override fun write(b: Int) {
        out.write(b)
        bytesWritten++
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        out.write(b, off, len)
        bytesWritten += len
    }
}

private class ProgressInputStream(
    input: InputStream,
    private val totalBytes: Long,
    private val onProgress: (Float) -> Unit,
) : FilterInputStream(input) {
    private var bytesRead = 0L
    private var lastReportedBytes = 0L

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) record(1)
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val count = super.read(b, off, len)
        if (count > 0) record(count)
        return count
    }

    private fun record(delta: Int) {
        bytesRead += delta
        if (totalBytes > 0L && bytesRead - lastReportedBytes >= 128 * 1024L) {
            lastReportedBytes = bytesRead
            onProgress((bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.95f))
        }
    }
}

internal fun writeBackupArchive(
    output: OutputStream,
    source: BackupExportSource,
    options: BackupOptions,
    checkCancelled: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
): ExportResult {
    require(options.hasAnySelection) { "Select at least one category to export." }

    val settingsData = if (options.includeSettings) source.settings else null
    val sessionData = if (options.includeSession) source.session else null
    val playlistOverridesData = if (options.includePlaylists) source.playlistOverrides else null
    val listeningHistoryData = if (options.includeSettings || options.includePlaylists) {
        source.listeningHistory?.takeIf { it.events.isNotEmpty() || it.stats.isNotEmpty() }
    } else null

    val coverFiles = if (options.includePlaylists) {
        source.playlistCoversDir?.listFiles()?.filter(::isExportableCoverFile)?.sortedBy { it.name }.orEmpty()
    } else emptyList()

    val topCacheFiles = if (options.includePlaylists) {
        source.musicCacheDir?.listFiles()?.filter(::isExportableCacheFile)?.sortedBy { it.name }.orEmpty()
    } else emptyList()

    val creditsCacheFiles = if (options.includePlaylists) {
        source.musicCacheDir?.let { File(it, "credits") }
            ?.listFiles()?.filter(::isExportableCacheFile)?.sortedBy { it.name }.orEmpty()
    } else emptyList()

    data class PlannedOfflineExport(
        val backupEntry: OfflineBackupEntry,
        val files: List<File>,
    )

    val usedDirNames = mutableSetOf<String>()
    val plannedOffline = if (options.includeOfflineTracks) {
        source.offlineTracks.mapIndexed { idx, entry ->
            var dirName = safeDirSegment(entry.dirName, "track_$idx")
            if (!usedDirNames.add(dirName)) {
                var suffix = 2
                while (!usedDirNames.add("${dirName}_$suffix")) suffix++
                dirName = "${dirName}_$suffix"
            }
            val trackDir = source.offlineRootDir?.let { File(it, entry.dirName) }
            val portableAudioWanted = options.includeOfflineAudio && isPortableOfflineTrack(entry)
            val (files, coverFile) = if (trackDir != null) {
                collectOfflineFilesToExport(trackDir, entry, includeAudio = portableAudioWanted)
            } else {
                emptyList<File>() to null
            }
            val mainIncluded = portableAudioWanted && entry.mainFile != null &&
                files.any { it.name == entry.mainFile }
            PlannedOfflineExport(
                backupEntry = OfflineBackupEntry(
                    offlineTrack = entry.copy(
                        // Never export device-bound Widevine keySetIds.
                        mainKeySetId = null,
                        introKeySetId = null,
                    ),
                    archiveDirName = dirName,
                    audioIncluded = mainIncluded,
                    artworkFileName = coverFile?.name,
                ),
                files = files,
            )
        }
    } else emptyList()

    val portableCount = plannedOffline.count { it.backupEntry.audioIncluded }
    val portableBytes = plannedOffline
        .filter { it.backupEntry.audioIncluded }
        .sumOf { plan -> plan.files.sumOf { it.length() } }

    val manifest = BackupManifest(
        schemaVersion = BACKUP_SCHEMA_VERSION,
        appVersionName = source.appVersionName,
        appVersionCode = source.appVersionCode,
        createdAt = source.createdAt,
        includesSettings = settingsData != null,
        includesSession = sessionData != null,
        sessionStorefront = sessionData?.storefront,
        includesPlaylists = playlistOverridesData != null || coverFiles.isNotEmpty() || topCacheFiles.isNotEmpty(),
        playlistOverrideCount = playlistOverridesData?.overrides?.size ?: 0,
        playlistCoverCount = coverFiles.size,
        cacheSnapshotCount = topCacheFiles.size + creditsCacheFiles.size,
        includesOfflineTracks = options.includeOfflineTracks && plannedOffline.isNotEmpty(),
        offlineTrackCount = plannedOffline.size,
        portableAudioCount = portableCount,
        portableAudioBytes = portableBytes,
    )

    val totalWorkBytes = (
        coverFiles.sumOf { it.length() } +
            topCacheFiles.sumOf { it.length() } +
            creditsCacheFiles.sumOf { it.length() } +
            plannedOffline.sumOf { p -> p.files.sumOf { it.length() } } +
            64L * 1024L
        ).coerceAtLeast(1L)
    var processedBytes = 0L
    var lastProgressUpdate = 0L

    fun bumpProgress(delta: Long, force: Boolean = false) {
        processedBytes += delta
        if (force || processedBytes - lastProgressUpdate >= 128 * 1024L) {
            lastProgressUpdate = processedBytes
            onProgress((processedBytes.toFloat() / totalWorkBytes.toFloat()).coerceIn(0f, 0.99f))
        }
    }

    val counting = CountingOutputStream(BufferedOutputStream(output, STREAM_BUFFER_BYTES))
    val buffer = ByteArray(STREAM_BUFFER_BYTES)

    ZipOutputStream(counting).use { zos ->
        fun writeJsonEntry(name: String, payload: String) {
            checkCancelled()
            val bytes = payload.encodeToByteArray()
            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            zos.putNextEntry(ZipEntry(name))
            zos.write(bytes)
            zos.closeEntry()
            bumpProgress(bytes.size.toLong())
        }

        fun writeFileEntry(name: String, file: File) {
            checkCancelled()
            if (!file.isFile) return
            zos.setLevel(if (isPrecompressedMedia(file.name)) Deflater.NO_COMPRESSION else Deflater.DEFAULT_COMPRESSION)
            zos.putNextEntry(ZipEntry(name))
            FileInputStream(file).use { input ->
                while (true) {
                    checkCancelled()
                    val read = input.read(buffer)
                    if (read < 0) break
                    zos.write(buffer, 0, read)
                    bumpProgress(read.toLong())
                }
            }
            zos.closeEntry()
        }

        // Write manifest.json FIRST so inspecting large archives completes instantaneously.
        writeJsonEntry(ENTRY_MANIFEST, backupJson.encodeToString(manifest))

        if (settingsData != null) {
            writeJsonEntry(ENTRY_SETTINGS, backupJson.encodeToString(settingsData))
        }
        if (sessionData != null) {
            writeJsonEntry(ENTRY_SESSION, backupJson.encodeToString(sessionData))
        }
        if (playlistOverridesData != null) {
            writeJsonEntry(ENTRY_PLAYLIST_OVERRIDES, backupJson.encodeToString(playlistOverridesData))
        }
        if (listeningHistoryData != null) {
            writeJsonEntry(ENTRY_LISTENING_HISTORY, backupJson.encodeToString(listeningHistoryData))
        }
        for (cover in coverFiles) {
            writeFileEntry("$DIR_PLAYLIST_COVERS${cover.name}", cover)
        }
        for (cacheFile in topCacheFiles) {
            writeFileEntry("$DIR_MUSIC_CACHE${cacheFile.name}", cacheFile)
        }
        for (creditFile in creditsCacheFiles) {
            writeFileEntry("${DIR_MUSIC_CACHE}credits/${creditFile.name}", creditFile)
        }
        if (options.includeOfflineTracks && plannedOffline.isNotEmpty()) {
            writeJsonEntry(
                ENTRY_OFFLINE_MANIFEST,
                backupJson.encodeToString(plannedOffline.map { it.backupEntry }),
            )
            for (plan in plannedOffline) {
                for (file in plan.files) {
                    writeFileEntry("$DIR_OFFLINE${plan.backupEntry.archiveDirName}/${file.name}", file)
                }
            }
        }
        zos.finish()
    }
    counting.flush()
    onProgress(1f)
    return ExportResult(manifest = manifest, archiveBytes = counting.bytesWritten)
}

internal fun inspectBackupStream(input: InputStream): BackupManifest {
    ZipInputStream(BufferedInputStream(input, STREAM_BUFFER_BYTES)).use { zis ->
        while (true) {
            val entry = zis.nextEntry ?: break
            if (entry.isDirectory) continue
            if (entry.name == ENTRY_MANIFEST) {
                val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                val manifest = runCatching { backupJson.decodeFromString<BackupManifest>(raw) }
                    .getOrElse { throw IOException("Invalid backup manifest", it) }
                if (manifest.schemaVersion <= 0 || manifest.schemaVersion > BACKUP_SCHEMA_VERSION) {
                    throw IOException("Unsupported backup version (${manifest.schemaVersion})")
                }
                return manifest
            }
        }
    }
    throw IOException("Not a valid Sonora backup archive (missing manifest.json)")
}

internal fun readAndStageBackupArchive(
    input: InputStream,
    stagingDir: File,
    totalArchiveBytes: Long = -1L,
    checkCancelled: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
): StagedBackup {
    stagingDir.mkdirs()
    val stagedCoversDir = File(stagingDir, "playlist_covers").apply { mkdirs() }
    val stagedCacheDir = File(stagingDir, "music_cache").apply { mkdirs() }
    val stagedOfflineDir = File(stagingDir, "offline").apply { mkdirs() }

    var manifest: BackupManifest? = null
    var settings: AppPrefsBackup? = null
    var session: AppleSession? = null
    var playlistOverrides: PlaylistOverridesData? = null
    var listeningHistory: ListeningHistoryData? = null
    var offlineEntries: List<OfflineBackupEntry> = emptyList()

    val progressStream = if (totalArchiveBytes > 0L) {
        ProgressInputStream(input, totalArchiveBytes, onProgress)
    } else {
        input
    }
    val buffer = ByteArray(STREAM_BUFFER_BYTES)

    ZipInputStream(BufferedInputStream(progressStream, STREAM_BUFFER_BYTES)).use { zis ->
        while (true) {
            checkCancelled()
            val entry = zis.nextEntry ?: break
            if (entry.isDirectory) continue
            val name = entry.name
            when {
                name == ENTRY_MANIFEST -> {
                    val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                    val parsed = runCatching { backupJson.decodeFromString<BackupManifest>(raw) }
                        .getOrElse { throw IOException("Invalid backup manifest", it) }
                    if (parsed.schemaVersion <= 0 || parsed.schemaVersion > BACKUP_SCHEMA_VERSION) {
                        throw IOException("Unsupported backup version (${parsed.schemaVersion})")
                    }
                    manifest = parsed
                }
                name == ENTRY_SETTINGS -> {
                    val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                    settings = runCatching { backupJson.decodeFromString<AppPrefsBackup>(raw) }.getOrNull()
                }
                name == ENTRY_SESSION -> {
                    val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                    session = runCatching { backupJson.decodeFromString<AppleSession>(raw) }.getOrNull()
                }
                name == ENTRY_PLAYLIST_OVERRIDES -> {
                    val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                    playlistOverrides = runCatching { backupJson.decodeFromString<PlaylistOverridesData>(raw) }.getOrNull()
                }
                name == ENTRY_LISTENING_HISTORY -> {
                    val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                    listeningHistory = runCatching { backupJson.decodeFromString<ListeningHistoryData>(raw) }.getOrNull()
                }
                name == ENTRY_OFFLINE_MANIFEST -> {
                    val raw = readCappedText(zis, MAX_JSON_ENTRY_BYTES)
                    offlineEntries = runCatching { backupJson.decodeFromString<List<OfflineBackupEntry>>(raw) }
                        .getOrDefault(emptyList())
                }
                name.startsWith(DIR_PLAYLIST_COVERS) || name.startsWith(DIR_MUSIC_CACHE) || name.startsWith(DIR_OFFLINE) -> {
                    val target = safeZipChild(stagingDir, name)
                        ?: throw IOException("Unsafe path in backup archive: $name")
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { out ->
                        while (true) {
                            checkCancelled()
                            val read = zis.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
            }
            zis.closeEntry()
        }
    }

    val resolvedManifest = manifest
        ?: throw IOException("Not a valid Sonora backup archive (missing manifest.json)")
    return StagedBackup(
        manifest = resolvedManifest,
        settings = settings,
        session = session,
        playlistOverrides = playlistOverrides,
        listeningHistory = listeningHistory,
        offlineEntries = offlineEntries,
        stagedCoversDir = stagedCoversDir,
        stagedCacheDir = stagedCacheDir,
        stagedOfflineDir = stagedOfflineDir,
    )
}

private fun readCappedText(input: InputStream, maxBytes: Long): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buf)
        if (read < 0) break
        total += read
        if (total > maxBytes) throw IOException("Backup metadata entry exceeds safety limit")
        out.write(buf, 0, read)
    }
    return out.toString(Charsets.UTF_8.name())
}

private fun atomicCopyFile(src: File, dest: File) {
    dest.parentFile?.mkdirs()
    val tmp = File(dest.parentFile, "${dest.name}.tmp")
    try {
        src.copyTo(tmp, overwrite = true)
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    } finally {
        if (tmp.exists()) tmp.delete()
    }
}

private fun moveDirectoryOrCopy(srcDir: File, destDir: File): Boolean {
    destDir.parentFile?.mkdirs()
    // The caller reserved a fresh empty directory for this restore.
    if (srcDir.renameTo(destDir)) return true
    return runCatching {
        check(srcDir.copyRecursively(destDir))
        srcDir.deleteRecursively()
        true
    }.getOrDefault(false)
}

internal suspend fun requireBackupIndex(
    needed: Boolean,
    scanComplete: StateFlow<Boolean>,
    ready: StateFlow<Boolean>,
    timeoutMs: Long = 30_000L,
) {
    if (!needed) return
    if (withTimeoutOrNull(timeoutMs) { scanComplete.first { it } } == null) {
        throw IOException("Downloads are still loading. Retry later or export without offline tracks.")
    }
    if (!ready.value) throw IOException("Open Downloads and retry index recovery before transferring offline tracks.")
}

/**
 * Exports and restores portable Sonora backup archives (.zip) via Android Storage Access Framework.
 *
 * Covers settings, playlist overrides & covers, cached library/playlist snapshots, optional
 * Apple Music web session, and offline track manifests + portable audio/lyrics/credits/covers.
 * Device-bound Native FairPlay credentials and Widevine keysets are intentionally excluded.
 */
class BackupManager(
    context: Context,
    private val prefs: AppPrefs,
    private val sessionStore: SessionStore,
    private val playlistOverrides: PlaylistOverridesStore,
    private val musicDiskCache: MusicDiskCache,
    private val repo: MusicRepository,
    private val downloads: DownloadRepository,
    private val listeningHistory: ListeningHistoryStore? = null,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobLock = Any()
    private val _jobState = MutableStateFlow(BackupJobState())
    val jobState: StateFlow<BackupJobState> = _jobState.asStateFlow()
    private val _restoreVersion = MutableStateFlow(0)
    val restoreVersion: StateFlow<Int> = _restoreVersion.asStateFlow()

    fun startExport(destUri: Uri, options: BackupOptions, approvedSession: AppleSession?) {
        synchronized(jobLock) {
            if (_jobState.value.isBusy) return
            _jobState.update {
                it.copy(
                    phase = BackupPhase.EXPORTING,
                    progress = 0f,
                    lastExportResult = null,
                    exportError = null,
                )
            }
        }
        scope.launch {
            try {
                val result = exportBackup(destUri, options, approvedSession) { fraction ->
                    _jobState.update { it.copy(progress = fraction) }
                }
                _jobState.update {
                    it.copy(
                        phase = BackupPhase.IDLE,
                        progress = -1f,
                        lastExportResult = result,
                        exportError = null,
                    )
                }
            } catch (cancel: CancellationException) {
                _jobState.update { it.copy(phase = BackupPhase.IDLE, progress = -1f) }
                throw cancel
            } catch (error: Throwable) {
                _jobState.update {
                    it.copy(
                        phase = BackupPhase.IDLE,
                        progress = -1f,
                        exportError = error.message.orEmpty(),
                    )
                }
            }
        }
    }

    fun startInspect(sourceUri: Uri) {
        synchronized(jobLock) {
            if (_jobState.value.isBusy) return
            _jobState.update {
                it.copy(
                    phase = BackupPhase.INSPECTING,
                    progress = -1f,
                    importError = null,
                )
            }
        }
        scope.launch {
            try {
                val manifest = inspectBackup(sourceUri)
                _jobState.update {
                    it.copy(
                        phase = BackupPhase.IDLE,
                        progress = -1f,
                        pendingImportUri = sourceUri,
                        pendingImportManifest = manifest,
                        importError = null,
                    )
                }
            } catch (cancel: CancellationException) {
                _jobState.update { it.copy(phase = BackupPhase.IDLE, progress = -1f) }
                throw cancel
            } catch (error: Throwable) {
                _jobState.update {
                    it.copy(
                        phase = BackupPhase.IDLE,
                        progress = -1f,
                        importError = error.message.orEmpty(),
                    )
                }
            }
        }
    }

    fun dismissPendingImport() {
        _jobState.update { it.copy(pendingImportUri = null, pendingImportManifest = null) }
    }

    fun startImport(sourceUri: Uri) {
        synchronized(jobLock) {
            if (_jobState.value.isBusy) return
            _jobState.update {
                it.copy(
                    phase = BackupPhase.IMPORTING,
                    progress = -1f,
                    pendingImportUri = null,
                    pendingImportManifest = null,
                    lastImportResult = null,
                    importError = null,
                )
            }
        }
        scope.launch {
            try {
                val result = importBackup(sourceUri) { fraction ->
                    _jobState.update { it.copy(progress = fraction) }
                }
                _restoreVersion.update { it + 1 }
                _jobState.update {
                    it.copy(
                        phase = BackupPhase.IDLE,
                        progress = -1f,
                        lastImportResult = result,
                        importError = null,
                    )
                }
            } catch (cancel: CancellationException) {
                _jobState.update { it.copy(phase = BackupPhase.IDLE, progress = -1f) }
                throw cancel
            } catch (error: Throwable) {
                _jobState.update {
                    it.copy(
                        phase = BackupPhase.IDLE,
                        progress = -1f,
                        importError = error.message.orEmpty(),
                    )
                }
            }
        }
    }

    fun summarizePortableOfflineAudio(): PortableAudioSummary {
        val entries = downloads.downloads.value
        val offlineRoot = downloads.offlineRootDir()
        var portableCount = 0
        var portableBytes = 0L
        var deviceBoundCount = 0
        for (entry in entries) {
            if (isPortableOfflineTrack(entry)) {
                val trackDir = File(offlineRoot, entry.dirName)
                val mainFile = entry.mainFile?.let { File(trackDir, it) }
                if (mainFile != null && mainFile.isFile) {
                    portableCount++
                    portableBytes += if (entry.bytes > 0L) entry.bytes else mainFile.length()
                }
            } else {
                deviceBoundCount++
            }
        }
        return PortableAudioSummary(
            totalOfflineCount = entries.size,
            portableCount = portableCount,
            portableBytes = portableBytes,
            deviceBoundCount = deviceBoundCount,
        )
    }

    private suspend fun exportBackup(
        destUri: Uri,
        options: BackupOptions,
        approvedSession: AppleSession?,
        onProgress: (Float) -> Unit = {},
    ): ExportResult = withContext(Dispatchers.IO) {
        requireBackupIndex(options.includeOfflineTracks, downloads.initialScanComplete, downloads.indexReady)
        val coroutineCtx = currentCoroutineContext()
        val source = BackupExportSource(
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            settings = prefs.exportBackup(),
            session = approvedSession,
            playlistOverrides = playlistOverrides.current,
            playlistCoversDir = playlistOverrides.coversDirectory(),
            musicCacheDir = musicDiskCache.rootDirectory(),
            offlineTracks = downloads.downloads.value,
            offlineRootDir = downloads.offlineRootDir(),
            listeningHistory = listeningHistory?.current,
        )
        val outStream = appContext.contentResolver.openOutputStream(destUri, "wt")
            ?: appContext.contentResolver.openOutputStream(destUri)
            ?: throw IOException("Could not open backup destination for writing")
        outStream.use { output ->
            writeBackupArchive(
                output = output,
                source = source,
                options = options,
                checkCancelled = { coroutineCtx.ensureActive() },
                onProgress = onProgress,
            )
        }
    }

    suspend fun inspectBackup(sourceUri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val input = appContext.contentResolver.openInputStream(sourceUri)
            ?: throw IOException("Could not open selected backup file")
        input.use { inspectBackupStream(it) }
    }

    suspend fun importBackup(
        sourceUri: Uri,
        onProgress: (Float) -> Unit = {},
    ): ImportResult = withContext(Dispatchers.IO) {
        val coroutineCtx = currentCoroutineContext()
        val totalBytes = queryUriSize(sourceUri)
        val stagingDir = File(appContext.cacheDir, "backup_import_${System.currentTimeMillis()}")
        try {
            val staged = (appContext.contentResolver.openInputStream(sourceUri)
                ?: throw IOException("Could not open selected backup file")).use { input ->
                readAndStageBackupArchive(
                    input = input,
                    stagingDir = stagingDir,
                    totalArchiveBytes = totalBytes,
                    checkCancelled = { coroutineCtx.ensureActive() },
                    onProgress = onProgress,
                )
            }

            requireBackupIndex(staged.offlineEntries.isNotEmpty(), downloads.initialScanComplete, downloads.indexReady)

            // Commit staged data non-cancellably so navigating away never leaves half-restored state
            // or orphaned audio directories in offline/.
            withContext(NonCancellable) {
                // 1) App settings & preferences
                var restoredSettings = false
                staged.settings?.let { backup ->
                    prefs.importBackup(backup)
                    restoredSettings = true
                }

                // 2) Web Apple Music session (optional)
                var restoredSession = false
                staged.session?.takeIf { it.mediaUserToken.isNotBlank() && it.developerToken.isNotBlank() }?.let { session ->
                    sessionStore.save(session)
                    restoredSession = true
                }

                // 3) Playlist custom covers & metadata overrides
                var restoredCovers = 0
                val coversDestDir = playlistOverrides.coversDirectory().apply { mkdirs() }
                val restoredCoverFiles = mutableMapOf<String, File>()
                staged.stagedCoversDir.listFiles()?.filter(::isExportableCoverFile)?.forEach { stagedCover ->
                    val destCover = File(coversDestDir, stagedCover.name)
                    atomicCopyFile(stagedCover, destCover)
                    restoredCoverFiles[destCover.nameWithoutExtension] = destCover
                    restoredCovers++
                }
                val restoredOverrides = staged.playlistOverrides?.let { incoming ->
                    playlistOverrides.importBackup(incoming, restoredCoverFiles)
                } ?: 0
                staged.listeningHistory?.let { incoming ->
                    listeningHistory?.importBackup(incoming)
                }

                // 4) Cached library, playlists & song credits JSON snapshots
                var restoredCaches = 0
                val cacheDestDir = musicDiskCache.rootDirectory().apply { mkdirs() }
                staged.stagedCacheDir.listFiles()?.filter(::isExportableCacheFile)?.forEach { stagedCache ->
                    atomicCopyFile(stagedCache, File(cacheDestDir, stagedCache.name))
                    restoredCaches++
                }
                val stagedCreditsDir = File(staged.stagedCacheDir, "credits")
                if (stagedCreditsDir.isDirectory) {
                    val creditsDest = File(cacheDestDir, "credits").apply { mkdirs() }
                    stagedCreditsDir.listFiles()?.filter(::isExportableCacheFile)?.forEach { stagedCredit ->
                        atomicCopyFile(stagedCredit, File(creditsDest, stagedCredit.name))
                        restoredCaches++
                    }
                }
                if (restoredCaches > 0 || restoredOverrides > 0 || restoredSession) {
                    repo.reloadMemoryCachesFromDisk()
                }

                // 5) Offline downloads & links
                val offlineRoot = downloads.offlineRootDir().apply { mkdirs() }
                val activeSessionScope = sessionStore.current?.mediaUserToken?.hashCode()
                val portableToImport = mutableListOf<OfflineTrack>()
                val needsRedownload = mutableListOf<Track>()
                val now = System.currentTimeMillis()
                val restoredAudioCount: Int
                val newDirectories = mutableListOf<File>()

                try {
                    for ((idx, backupEntry) in staged.offlineEntries.withIndex()) {
                        val rawTrack = backupEntry.offlineTrack.track
                        val normalizedTrack = rawTrack.copy(
                            libraryScope = if (rawTrack.isLibrary) activeSessionScope else null,
                        )
                        val existingFull = downloads.readyFor(normalizedTrack)
                            ?.let { it.kind == OfflineKind.FULL && !it.requiresOnlineLicense } == true

                        val stagedTrackDir = safeZipChild(staged.stagedOfflineDir, backupEntry.archiveDirName)
                        val mainName = backupEntry.offlineTrack.mainFile
                        val hasStagedAudio = backupEntry.audioIncluded &&
                            isPortableOfflineTrack(backupEntry.offlineTrack) &&
                            stagedTrackDir != null &&
                            stagedTrackDir.isDirectory &&
                            mainName != null &&
                            File(stagedTrackDir, mainName).let { it.isFile && it.length() > 0L }

                        if (existingFull) {
                            // Target device already has a full usable offline copy for this track.
                            continue
                        }

                        if (hasStagedAudio) {
                            val targetDir = java.nio.file.Files.createTempDirectory(offlineRoot.toPath(), "restored_").toFile()
                            newDirectories += targetDir
                            val targetDirName = targetDir.name
                            if (moveDirectoryOrCopy(stagedTrackDir, targetDir)) {
                                val restoredCover = backupEntry.artworkFileName
                                    ?.takeIf { '/' !in it && '\\' !in it }
                                    ?.let { File(targetDir, it) }
                                    ?.takeIf { it.isFile && it.length() > 0L }
                                    ?: resolveOfflineCoverFile(targetDir, backupEntry.offlineTrack)
                                val rewrittenArtworkUri = restoredCover?.let { localFileUri(it, now) }
                                val restoredBytes = targetDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                                val restoredHasLyrics = File(targetDir, "lyrics.json").let { it.isFile && it.length() > 0L }
                                portableToImport += backupEntry.offlineTrack.copy(
                                    track = normalizedTrack,
                                    dirName = targetDirName,
                                    mainKeySetId = null,
                                    introKeySetId = null,
                                    bytes = restoredBytes,
                                    hasLyrics = restoredHasLyrics,
                                    artworkUri = rewrittenArtworkUri,
                                )
                            } else {
                                needsRedownload += normalizedTrack
                            }
                        } else {
                            // Cache any bundled credits into MusicDiskCache even when audio needs re-downloading.
                            if (stagedTrackDir != null && stagedTrackDir.isDirectory) {
                                val creditsFile = File(stagedTrackDir, MusicRepository.CREDITS_FILE_NAME)
                                if (creditsFile.isFile && creditsFile.length() > 0L && normalizedTrack.stableKey.isNotBlank()) {
                                    try {
                                        val parsed = backupJson.decodeFromString<SongCredits>(creditsFile.readText())
                                        musicDiskCache.subCache("credits", maxFiles = 200)
                                            .write("credits_${normalizedTrack.stableKey}", parsed, SongCredits.serializer())
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                            needsRedownload += normalizedTrack
                        }
                    }
                    restoredAudioCount = downloads.importOfflineEntries(portableToImport)
                } finally {
                    // Only remove this operation's uncommitted copies, including skipped duplicates.
                    val retained = downloads.downloads.value.mapTo(hashSetOf()) { it.dirName }
                    for (dir in newDirectories) {
                        if (dir.name !in retained) runCatching { dir.deleteRecursively() }
                    }
                }

                onProgress(1f)

                ImportResult(
                    manifest = staged.manifest,
                    restoredSettings = restoredSettings,
                    restoredSession = restoredSession,
                    restoredPlaylistOverrides = restoredOverrides,
                    restoredPlaylistCovers = restoredCovers,
                    restoredCacheSnapshots = restoredCaches,
                    restoredOfflineAudio = restoredAudioCount,
                    tracksNeedingDownload = needsRedownload.distinctBy { it.stableKey },
                )
            }
        } finally {
            try {
                stagingDir.deleteRecursively()
            } catch (_: Exception) {
            }
        }
    }

    private fun queryUriSize(uri: Uri): Long {
        val fromColumns = runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (fromColumns > 0L) return fromColumns
        return runCatching {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }
}
