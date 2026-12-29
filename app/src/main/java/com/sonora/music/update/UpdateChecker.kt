package com.sonora.music.update

import android.content.Context
import android.content.Intent
import com.sonora.music.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L,
    val digest: String? = null,
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

data class AppReleaseInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val publishedAt: String,
    val digest: String? = null,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: AppReleaseInfo) : UpdateState
    data class Downloading(val release: AppReleaseInfo, val progress: Float) : UpdateState
    data class Installing(val release: AppReleaseInfo, val sessionId: Int, val confirmation: Intent? = null) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Checking never starts installation. Only an explicit Update action can submit a session.
 */
class UpdateChecker(
    context: Context,
    private val http: OkHttpClient,
    val githubRepo: String = BuildConfig.GITHUB_REPO,
    val currentVersion: String = BuildConfig.VERSION_NAME,
) {
    private val appContext = context.applicationContext
    private val downloadHttp: OkHttpClient = http.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var installWatchJob: Job? = null
    @Volatile
    private var lastCheckedAtMs: Long = 0L

    val isConfigured: Boolean
        get() = githubRepo.isNotBlank() && githubRepo.contains("/")

    val releasesPageUrl: String?
        get() = if (isConfigured) "https://github.com/$githubRepo/releases" else null

    fun checkForUpdates(
        manual: Boolean = false,
        minIntervalMs: Long = AUTO_CHECK_MIN_INTERVAL_MS,
    ) {
        val previous = _state.value
        val now = System.currentTimeMillis()
        if (previous is UpdateState.Checking || previous is UpdateState.Downloading ||
            previous is UpdateState.Installing
        ) return
        if (!manual && !shouldRunAutoUpdateCheck(previous, lastCheckedAtMs, now, minIntervalMs)) return
        if (!isConfigured) {
            if (manual) {
                _state.value = UpdateState.Error("GitHub repository is not configured for this build.")
            }
            return
        }
        if (!_state.compareAndSet(previous, UpdateState.Checking)) return
        scope.launch {
            runCatching { fetchLatestRelease() }
                .onSuccess { release ->
                    lastCheckedAtMs = System.currentTimeMillis()
                    if (release == null) {
                        _state.value = UpdateState.UpToDate(currentVersion)
                    } else if (isNewerVersion(release.version, currentVersion)) {
                        _state.value = UpdateState.Available(release)
                    } else {
                        _state.value = UpdateState.UpToDate(currentVersion)
                    }
                }
                .onFailure { error ->
                    if (manual) {
                        _state.value = UpdateState.Error(
                            error.message?.takeIf { it.isNotBlank() } ?: "Could not check GitHub for updates.",
                        )
                    } else {
                        _state.value = if (previous is UpdateState.UpToDate) previous else UpdateState.Idle
                    }
                }
        }
    }

    fun installUpdate(release: AppReleaseInfo) {
        val url = release.apkUrl ?: return
        if (!_state.compareAndSet(UpdateState.Available(release), UpdateState.Downloading(release, 0f))) return
        scope.launch {
            runCatching {
                val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val temp = File(dir, "sonora-update.apk")
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Sonora/$currentVersion")
                    .build()
                downloadHttp.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Download failed (HTTP ${response.code})")
                    }
                    val body = response.body
                    val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    var downloaded = 0L
                    var lastEmitAt = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(temp).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val fraction = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0.5f
                                val now = System.currentTimeMillis()
                                if (lastEmitAt == 0L || now - lastEmitAt >= 120L || fraction >= 1f) {
                                    lastEmitAt = now
                                    _state.value = UpdateState.Downloading(release, fraction)
                                }
                            }
                        }
                    }
                }
                try {
                    verifyUpdateFile(temp, release)
                    submitUpdate(appContext, temp, release.version, release.htmlUrl) { id ->
                        _state.value = UpdateState.Installing(release, id)
                        watchInstallSession(release, id)
                    }
                } finally {
                    temp.delete()
                }
            }.onFailure { error ->
                installWatchJob?.cancel()
                _state.value = UpdateState.Error(
                    error.message?.takeIf { it.isNotBlank() } ?: "Could not download update APK.",
                )
            }
        }
    }

    internal fun installStatus(
        id: Int,
        status: Int,
        confirmation: Intent?,
        statusMessage: String? = null,
    ) {
        val current = _state.value as? UpdateState.Installing ?: return
        if (id != current.sessionId) return
        val next = current.afterStatus(status, confirmation, statusMessage)
        if (_state.compareAndSet(current, next) && next !is UpdateState.Installing) {
            installWatchJob?.cancel()
        }
    }

    fun takeConfirmation(state: UpdateState.Installing): Intent? {
        val intent = state.confirmation ?: return null
        return if (_state.compareAndSet(state, state.copy(confirmation = null))) intent else null
    }

    fun cancelInstall() {
        val current = _state.value as? UpdateState.Installing ?: return
        installWatchJob?.cancel()
        if (_state.compareAndSet(current, UpdateState.Available(current.release))) {
            abandonUpdateSession(appContext, current.sessionId)
        }
    }

    fun installLaunchFailed() {
        installWatchJob?.cancel()
        val current = _state.value as? UpdateState.Installing
        if (current != null) abandonUpdateSession(appContext, current.sessionId)
        _state.value = UpdateState.Error("Could not open Android’s installer. Try again in Settings.")
    }

    /**
     * Recovers from OEM installers that dismiss confirmation sheets without broadcasting
     * STATUS_FAILURE_ABORTED so the updater never stays stuck in Installing indefinitely.
     */
    private fun watchInstallSession(release: AppReleaseInfo, sessionId: Int) {
        installWatchJob?.cancel()
        installWatchJob = scope.launch {
            delay(15_000L)
            var checks = 0
            while (checks < 24) {
                val current = _state.value as? UpdateState.Installing ?: return@launch
                if (current.sessionId != sessionId) return@launch
                if (current.confirmation == null && !hasActiveUpdateSession(appContext, sessionId)) {
                    _state.compareAndSet(current, UpdateState.Available(release))
                    return@launch
                }
                delay(5_000L)
                checks++
            }
        }
    }

    private suspend fun fetchLatestRelease(): AppReleaseInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$githubRepo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Sonora/$currentVersion")
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 404) return@withContext null
            if (!response.isSuccessful) {
                throw IOException("GitHub API returned HTTP ${response.code}")
            }
            val body = response.body.string()
            val dto = json.decodeFromString<GitHubReleaseDto>(body)
            if (dto.draft || dto.prerelease) return@withContext null
            toReleaseInfo(dto)
        }
    }

    companion object {
        const val AUTO_CHECK_MIN_INTERVAL_MS = 5 * 60 * 1000L

        internal fun shouldRunAutoUpdateCheck(
            state: UpdateState,
            lastCheckedAtMs: Long,
            nowMs: Long,
            minIntervalMs: Long = AUTO_CHECK_MIN_INTERVAL_MS,
        ): Boolean {
            val eligibleState = state is UpdateState.Idle ||
                state is UpdateState.UpToDate ||
                state is UpdateState.Error
            if (!eligibleState) return false
            return lastCheckedAtMs <= 0L || (nowMs - lastCheckedAtMs) >= minIntervalMs
        }

        fun toReleaseInfo(dto: GitHubReleaseDto): AppReleaseInfo {
            val version = normalizeVersion(dto.tagName.ifBlank { dto.name })
            val apkAsset = selectApkAsset(dto.assets)
            return AppReleaseInfo(
                version = version,
                tagName = dto.tagName.ifBlank { "v$version" },
                title = dto.name.ifBlank { dto.tagName.ifBlank { "v$version" } },
                notes = dto.body.trim(),
                htmlUrl = dto.htmlUrl,
                apkUrl = apkAsset?.browserDownloadUrl?.takeIf { it.isNotBlank() },
                apkName = apkAsset?.name?.takeIf { it.isNotBlank() },
                apkSizeBytes = apkAsset?.size ?: 0L,
                publishedAt = dto.publishedAt,
                digest = apkAsset?.digest,
            )
        }

        fun selectApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
            val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank() }
            if (apks.isEmpty()) return null
            return apks.firstOrNull { it.name.endsWith("-release.apk", ignoreCase = true) }
                ?: apks.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
        }

        fun normalizeVersion(raw: String): String =
            raw.trim().removePrefix("v").removePrefix("V")

        /**
         * Semantic version comparison: returns true if [candidate] is strictly newer than [current].
         * Handles optional leading 'v', varying segment counts (e.g. 1.2 vs 1.2.0), and pre-release suffixes.
         */
        fun isNewerVersion(candidate: String, current: String): Boolean {
            val a = parseVersion(candidate) ?: return false
            val b = parseVersion(current) ?: return false
            val maxLen = maxOf(a.numbers.size, b.numbers.size)
            for (i in 0 until maxLen) {
                val av = a.numbers.getOrElse(i) { 0 }
                val bv = b.numbers.getOrElse(i) { 0 }
                if (av != bv) return av > bv
            }
            // Same numeric version: stable release > pre-release (e.g. 1.2.0 > 1.2.0-rc1).
            if (a.preRelease == null && b.preRelease != null) return true
            if (a.preRelease != null && b.preRelease == null) return false
            if (a.preRelease != null && b.preRelease != null) {
                val left = a.preRelease.split('.')
                val right = b.preRelease.split('.')
                for (i in 0 until minOf(left.size, right.size)) {
                    val x = left[i]
                    val y = right[i]
                    if (x == y) continue
                    val xn = x.toBigIntegerOrNull()
                    val yn = y.toBigIntegerOrNull()
                    when {
                        xn == null && yn == null -> return x > y
                        xn == null -> return true
                        yn == null -> return false
                        xn != yn -> return xn > yn
                    }
                }
                return left.size > right.size
            }
            return false
        }

        private data class ParsedVersion(val numbers: List<Int>, val preRelease: String?)

        private fun parseVersion(raw: String): ParsedVersion? {
            val clean = normalizeVersion(raw).substringBefore('+')
            if (clean.isBlank()) return null
            val preRelease = clean.substringAfter('-', "").takeIf { it.isNotBlank() }
            val numericPart = clean.substringBefore('-')
            val parts = numericPart.split('.').map { it.toIntOrNull() ?: return null }
            if (parts.isEmpty()) return null
            return ParsedVersion(parts, preRelease)
        }
    }
}
