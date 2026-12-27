package com.sonora.music.fairplay

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.sonora.music.core.AudioQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class NativeFairPlayState(
    val available: Boolean = false,
    val loading: Boolean = false,
    val signedIn: Boolean = false,
    val accountName: String? = null,
    val region: String? = null,
)

data class NativeDownloadResult(
    val file: File,
    val codec: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val isHiRes: Boolean,
    val actualQuality: String,
)

data class NativeStreamMetadata(
    val codec: String,
    val actualQuality: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val isHiRes: Boolean,
)

class NativeFairPlayException(message: String) : IOException(message)

/**
 * Bridge to the bundled pure-Go native Apple Music helper (amcore-hiro-go, AGPL-3.0).
 *
 * The helper performs Apple ID sign-in (including 2FA), native device provisioning and the
 * FairPlay license exchange for ALAC, then writes a decrypted fragmented MP4 that Sonora's
 * existing on-device transcoder converts to FLAC/WAV. It runs as an unprivileged app process
 * extracted from the APK's native library directory; no root, hooks or Apple Music app are needed.
 */
class NativeFairPlay(private val context: Context) {
    private val prefs = AppPrivateFiles(context)
    private val helper: File? = findHelper()
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loginWriteLock = Any()
    @Volatile
    private var activeLoginWriter: BufferedWriter? = null

    private val _state = MutableStateFlow(
        NativeFairPlayState(available = helper != null, loading = helper != null),
    )
    val state: StateFlow<NativeFairPlayState> = _state.asStateFlow()

    val isAvailable: Boolean get() = helper != null
    val isSignedIn: Boolean get() = _state.value.signedIn

    init {
        if (helper != null) {
            scope.launch {
                runCatching { refresh() }
                    .onFailure { Log.w(TAG, "Initial native FairPlay status check failed: ${it.javaClass.simpleName}") }
            }
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (helper == null) {
            _state.value = NativeFairPlayState(available = false, loading = false)
            return@withContext
        }
        mutex.withLock {
            _state.update { it.copy(loading = true) }
            try {
                refreshLocked()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                Log.w(TAG, "Native FairPlay account refresh failed: ${error.javaClass.simpleName}")
                _state.update { it.copy(loading = false) }
            }
        }
    }

    /**
     * Signs in to Apple's native endpoints. [onCodeNeeded] is invoked when Apple requires a
     * six-digit two-factor code; returning null cancels the sign-in.
     */
    suspend fun login(
        username: String,
        password: String,
        onCodeNeeded: suspend () -> String?,
        onCodeResent: suspend () -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        if (helper == null) throw NativeFairPlayException("Native FairPlay helper is unavailable on this device")
        mutex.withLock {
            _state.update { it.copy(loading = true) }
            try {
                val env = mapOf(
                    "SONORA_APPLE_USERNAME" to username.trim(),
                    "SONORA_APPLE_PASSWORD" to password,
                )
                val result = withTimeoutOrNull(LOGIN_TIMEOUT_MS) {
                    runInteractiveLogin(
                        args = listOf("login", "--state", prefs.stateDir.absolutePath),
                        envExtra = env,
                        onCodeNeeded = onCodeNeeded,
                        onCodeResent = onCodeResent,
                    )
                } ?: throw NativeFairPlayException("Native sign-in timed out")
                if (result.cancelled) throw NativeFairPlayException("Two-factor authentication was cancelled")
                if (result.exitCode != 0) {
                    throw NativeFairPlayException(describeHelperError(result.stderr, result.exitCode))
                }
                refreshLocked()
                if (!_state.value.signedIn) {
                    throw NativeFairPlayException("Sign-in did not complete — check your Apple ID and two-factor code")
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } finally {
                if (_state.value.loading) _state.update { it.copy(loading = false) }
            }
        }
    }

    /** Asks the running sign-in helper to request a fresh Apple two-factor verification code. */
    suspend fun resendTwoFactorCode(): Boolean = withContext(Dispatchers.IO) {
        val writer = activeLoginWriter ?: return@withContext false
        synchronized(loginWriteLock) {
            runCatching {
                writer.write("resend")
                writer.newLine()
                writer.flush()
            }.isSuccess
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { prefs.stateDir.deleteRecursively() }
            _state.value = NativeFairPlayState(available = helper != null, loading = false)
        }
    }

    /**
     * Downloads and decrypts the native FairPlay ALAC stream for [adamId] into [dest].
     * The returned file is a clear fragmented MP4 ready for [com.sonora.music.transcode.LosslessTranscoder].
     */
    suspend fun downloadAlac(
        adamId: String,
        quality: AudioQuality,
        dest: File,
        onProgress: (Float) -> Unit = {},
    ): NativeDownloadResult = withContext(Dispatchers.IO) {
        if (helper == null) throw NativeFairPlayException("Native FairPlay helper is unavailable on this device")
        mutex.withLock {
            prefs.ensureStateDir()
            dest.parentFile?.mkdirs()
            val helperQuality = when (quality) {
                AudioQuality.HI_RES_LOSSLESS -> "hires"
                else -> "lossless"
            }
            val result = runHelper(
                args = listOf(
                    "download",
                    "--state", prefs.stateDir.absolutePath,
                    "--quality", helperQuality,
                    "--out", dest.absolutePath,
                    "--overwrite",
                    adamId,
                ),
                onStderrLine = { line ->
                    if (line.startsWith(PROGRESS_PREFIX)) {
                        val pct = line.removePrefix(PROGRESS_PREFIX).trim().toIntOrNull()
                        if (pct != null) onProgress((pct / 100f).coerceIn(0f, 1f))
                    }
                },
            )
            if (result.exitCode != 0) {
                runCatching { dest.delete() }
                throw NativeFairPlayException(describeHelperError(result.stderr, result.exitCode))
            }
            if (!dest.exists() || dest.length() <= 0L) {
                throw NativeFairPlayException("Native FairPlay returned no audio file")
            }
            val selection = parseSelection(result.stdout)
            val codec = selection.codec
            val losslessCodec = codec.contains("alac", ignoreCase = true) ||
                selection.actualQuality.equals("lossless", ignoreCase = true) ||
                selection.actualQuality.equals("hires", ignoreCase = true)
            if (!losslessCodec) {
                runCatching { dest.delete() }
                throw NativeFairPlayException(
                    "Apple did not deliver ALAC for this track (${codec.ifBlank { selection.actualQuality.ifBlank { "unknown" } }})",
                )
            }
            NativeDownloadResult(
                file = dest,
                codec = if (codec.isBlank()) "ALAC" else codec.uppercase(),
                sampleRateHz = selection.sampleRate,
                bitDepth = selection.bitDepth,
                bitrateKbps = if (selection.bitRate > 10_000) selection.bitRate / 1000 else selection.bitRate,
                isHiRes = selection.actualQuality.equals("hires", ignoreCase = true) ||
                    selection.sampleRate > 48_000,
                actualQuality = selection.actualQuality,
            )
        }
    }

    /**
     * Opens the native FairPlay ALAC response for [adamId] as a stream on stdout. [onProgress]
     * reports download progress, [onMetadata] validates the stream before any bytes are consumed,
     * and [consume] reads the decrypted fragmented MP4 incrementally until EOF.
     */
    suspend fun streamAlac(
        adamId: String,
        quality: AudioQuality,
        onMetadata: suspend (NativeStreamMetadata) -> Unit = {},
        onProgress: (Float) -> Unit = {},
        consume: suspend (InputStream) -> Unit,
    ): NativeStreamMetadata = withContext(Dispatchers.IO) {
        if (helper == null) throw NativeFairPlayException("Native FairPlay helper is unavailable on this device")
        run {
            prefs.ensureStateDir()
            val helperQuality = when (quality) {
                AudioQuality.HI_RES_LOSSLESS -> "hires"
                else -> "lossless"
            }
            val process = startHelper(
                args = listOf(
                    "stream",
                    "--state", prefs.stateDir.absolutePath,
                    "--quality", helperQuality,
                    adamId,
                ),
                envExtra = emptyMap(),
            )
            val stderr = StringBuilder()
            val metadata = CompletableDeferred<NativeStreamMetadata>()
            val exitDeferred = CompletableDeferred<Int>()
            val job = currentCoroutineContext()[Job]
            val watcher = scope.launch {
                while (job?.isActive == true) delay(50)
                if (job?.isCancelled == true) destroyProcess(process)
            }
            try {
                coroutineScope {
                    val stderrReader = launch(Dispatchers.IO) {
                        process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                            while (true) {
                                val line = reader.readLine() ?: break
                                stderr.appendLine(line)
                                when {
                                    line.startsWith(META_PREFIX) -> {
                                        val parsed = runCatching {
                                            parseStreamMetadata(line.removePrefix(META_PREFIX).trim())
                                        }.getOrNull()
                                        if (!metadata.isCompleted) {
                                            if (parsed != null) {
                                                metadata.complete(parsed)
                                            } else {
                                                metadata.completeExceptionally(
                                                    NativeFairPlayException("Native FairPlay returned invalid stream metadata"),
                                                )
                                            }
                                        }
                                    }
                                    line.startsWith(PROGRESS_PREFIX) -> {
                                        val pct = line.removePrefix(PROGRESS_PREFIX).trim().toIntOrNull()
                                        if (pct != null) onProgress((pct / 100f).coerceIn(0f, 1f))
                                    }
                                }
                            }
                        }
                    }
                    val exitMonitor = launch(Dispatchers.IO) {
                        val exit = awaitExit(process)
                        exitDeferred.complete(exit)
                        if (!metadata.isCompleted) {
                            metadata.completeExceptionally(
                                NativeFairPlayException(describeHelperError(stderr.toString(), exit)),
                            )
                        }
                    }
                    val info = try {
                        metadata.await()
                    } catch (error: Throwable) {
                        destroyProcess(process)
                        runCatching { stderrReader.join() }
                        throw error
                    }
                    currentCoroutineContext().ensureActive()
                    try {
                        onMetadata(info)
                    } catch (error: Throwable) {
                        destroyProcess(process)
                        throw error
                    }
                    try {
                        consume(process.inputStream)
                    } catch (abort: Throwable) {
                        val helperExit = if (currentCoroutineContext()[Job]?.isActive == true) {
                            withTimeoutOrNull(300L) { exitDeferred.await() }
                        } else {
                            null
                        }
                        if (helperExit != null && helperExit != 0) {
                            runCatching { stderrReader.join() }
                            currentCoroutineContext().ensureActive()
                            throw NativeFairPlayException(describeHelperError(stderr.toString(), helperExit))
                        }
                        destroyProcess(process)
                        currentCoroutineContext().ensureActive()
                        throw abort
                    }
                    val exit = withTimeoutOrNull(5_000L) { exitDeferred.await() } ?: run {
                        destroyProcess(process)
                        runCatching { process.exitValue() }.getOrDefault(-1)
                    }
                    stderrReader.join()
                    exitMonitor.join()
                    currentCoroutineContext().ensureActive()
                    if (exit != 0) {
                        throw NativeFairPlayException(describeHelperError(stderr.toString(), exit))
                    }
                    info
                }
            } finally {
                watcher.cancel()
                destroyProcess(process)
            }
        }
    }

    private suspend fun refreshLocked() {
        val result = runHelper(args = listOf("accounts", "--state", prefs.stateDir.absolutePath))
        if (result.exitCode != 0) {
            _state.update { it.copy(loading = false, signedIn = false) }
            return
        }
        val account = parseAccounts(result.stdout)
        _state.update {
            it.copy(
                available = true,
                loading = false,
                signedIn = account != null,
                accountName = account?.name,
                region = account?.region,
            )
        }
    }

    private fun parseStreamMetadata(json: String): NativeStreamMetadata {
        val obj = JSONObject(json)
        val bitRate = obj.optInt("bitRate")
        val sampleRate = obj.optInt("sampleRate")
        val actualQuality = obj.optString("actualQuality")
        return NativeStreamMetadata(
            codec = obj.optString("codec"),
            actualQuality = actualQuality,
            sampleRateHz = sampleRate,
            bitDepth = obj.optInt("bitDepth"),
            bitrateKbps = if (bitRate > 10_000) bitRate / 1000 else bitRate,
            isHiRes = actualQuality.equals("hires", ignoreCase = true) || sampleRate > 48_000,
        )
    }

    private fun parseAccounts(stdout: String): ParsedAccount? {
        val array = runCatching { JSONArray(stdout.trim()) }.getOrNull() ?: return null
        var fallback: ParsedAccount? = null
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            if (!obj.optBoolean("ready", false) || obj.optBoolean("locked", false)) continue
            val parsed = ParsedAccount(
                name = obj.optString("name").takeIf { it.isNotBlank() },
                region = obj.optString("region").takeIf { it.isNotBlank() },
            )
            if (obj.optBoolean("default", false)) return parsed
            if (fallback == null) fallback = parsed
        }
        return fallback
    }

    private fun parseSelection(stdout: String): ParsedSelection {
        val root = runCatching { JSONObject(stdout.trim()) }.getOrNull() ?: return ParsedSelection()
        val selection = root.optJSONObject("Selection") ?: return ParsedSelection()
        return ParsedSelection(
            codec = selection.optString("Codec"),
            actualQuality = selection.optString("ActualQuality"),
            sampleRate = selection.optInt("SampleRate"),
            bitDepth = selection.optInt("BitDepth"),
            bitRate = selection.optInt("BitRate"),
        )
    }

    private suspend fun runHelper(
        args: List<String>,
        envExtra: Map<String, String> = emptyMap(),
        onStderrLine: (suspend (String) -> Unit)? = null,
    ): HelperResult = withContext(Dispatchers.IO) {
        val process = startHelper(args, envExtra)
        runCatching { process.outputStream.close() }
        try {
            coroutineScope {
                val stdout = async(Dispatchers.IO) {
                    process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                val stderr = StringBuilder()
                val stderrReader = async(Dispatchers.IO) {
                    process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            stderr.appendLine(line)
                            if (onStderrLine != null) onStderrLine(line)
                        }
                    }
                }
                val exit = awaitExit(process)
                val out = stdout.await()
                stderrReader.await()
                HelperResult(exitCode = exit, stdout = out, stderr = stderr.toString())
            }
        } finally {
            destroyProcess(process)
        }
    }

    private suspend fun runInteractiveLogin(
        args: List<String>,
        envExtra: Map<String, String>,
        onCodeNeeded: suspend () -> String?,
        onCodeResent: suspend () -> Unit,
    ): InteractiveResult = withContext(Dispatchers.IO) {
        val process = startHelper(args, envExtra)
        val writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))
        activeLoginWriter = writer
        val cancelled = AtomicBoolean(false)
        val job = currentCoroutineContext()[Job]
        val watcher = scope.launch {
            while (job?.isActive == true) delay(50)
            if (job?.isCancelled == true) destroyProcess(process)
        }
        var codePromptJob: Job? = null
        try {
            coroutineScope {
                val stdout = async(Dispatchers.IO) {
                    process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                val stderr = StringBuilder()
                val stderrReader = launch(Dispatchers.IO) {
                    process.errorStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            stderr.appendLine(line)
                            when {
                                line.startsWith("2FA_PROMPT") -> {
                                    if (codePromptJob == null) {
                                        codePromptJob = scope.launch {
                                            val code = runCatching { onCodeNeeded() }.getOrNull()
                                            if (code.isNullOrBlank()) {
                                                cancelled.set(true)
                                                synchronized(loginWriteLock) {
                                                    runCatching { writer.close() }
                                                }
                                                runCatching { process.outputStream.close() }
                                            } else {
                                                synchronized(loginWriteLock) {
                                                    runCatching {
                                                        writer.write(code.trim())
                                                        writer.newLine()
                                                        writer.flush()
                                                    }.onFailure {
                                                        cancelled.set(true)
                                                        destroyProcess(process)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                line.startsWith("2FA_RESENT") -> {
                                    scope.launch { runCatching { onCodeResent() } }
                                }
                            }
                        }
                    }
                }
                val exit = awaitExit(process)
                stderrReader.join()
                codePromptJob?.cancel()
                val out = stdout.await()
                InteractiveResult(
                    exitCode = exit,
                    stdout = out,
                    stderr = stderr.toString(),
                    cancelled = cancelled.get(),
                )
            }
        } finally {
            activeLoginWriter = null
            codePromptJob?.cancel()
            watcher.cancel()
            destroyProcess(process)
        }
    }

    private fun startHelper(args: List<String>, envExtra: Map<String, String>): Process {
        val exe = helper ?: throw NativeFairPlayException("Native FairPlay helper is unavailable on this device")
        prefs.ensureStateDir()
        val builder = ProcessBuilder(listOf(exe.absolutePath) + args)
        val env = builder.environment()
        val ca = prefs.ensureCaBundle()
        env["SSL_CERT_FILE"] = ca.absolutePath
        env["HOME"] = context.filesDir.absolutePath
        env["TMPDIR"] = prefs.tempDir.absolutePath
        val dns = activeDnsServers()
        if (dns.isNotEmpty()) env["SONORA_DNS"] = dns.joinToString(",") else env.remove("SONORA_DNS")
        env.putAll(envExtra)
        return builder.start()
    }

    private suspend fun awaitExit(process: Process): Int {
        while (true) {
            try {
                return process.exitValue()
            } catch (_: IllegalThreadStateException) {
                // Still running.
            }
            if (process.waitFor(50, TimeUnit.MILLISECONDS)) return process.exitValue()
            currentCoroutineContext().ensureActive()
        }
    }

    private fun destroyProcess(process: Process) {
        if (!process.isAlive) return
        runCatching { process.destroy() }
        if (!runCatching { process.waitFor(600, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
            runCatching { process.destroyForcibly() }
        }
    }

    private fun activeDnsServers(): List<String> {
        return runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
            val network = cm.activeNetwork ?: return emptyList()
            val props = cm.getLinkProperties(network) ?: return emptyList()
            props.dnsServers.asSequence()
                .mapNotNull { it.hostAddress?.substringBefore('%')?.takeIf(String::isNotBlank) }
                .filter { it != "127.0.0.1" && it != "::1" && it != "0.0.0.0" }
                .sortedBy { if (it.contains(':')) 1 else 0 }
                .distinct()
                .toList()
        }.getOrDefault(emptyList())
    }

    private fun findHelper(): File? {
        return runCatching {
            val dir = context.applicationInfo.nativeLibraryDir ?: return null
            File(dir, HELPER_NAME).takeIf { it.isFile && it.canExecute() }
        }.getOrNull()
    }

    private fun describeHelperError(stderr: String, exitCode: Int): String {
        val text = stderr.lineSequence()
            .map { it.trim() }
            .filter {
                it.isNotBlank() && it != "PROGRESS" &&
                    !it.startsWith(PROGRESS_PREFIX) &&
                    !it.startsWith(META_PREFIX) &&
                    !it.startsWith("2FA_PROMPT") &&
                    !it.startsWith("2FA_RESENT")
            }
            .filterNot { it.startsWith("warning:", ignoreCase = true) }
            .joinToString(" | ")
        val lowered = text.lowercase()
        return when {
            "no matching login" in lowered || "no account" in lowered ->
                "Native Apple session expired — sign in again"
            "two-factor" in lowered || "2fa" in lowered || "two step" in lowered ||
                "invalid two" in lowered || "verification code" in lowered ->
                "Two-factor code was rejected — sign in again"
            "authorized device slot" in lowered || "slot limit" in lowered || "3058" in lowered ->
                "Authorized device slot limit reached"
            "invalid credentials" in lowered || "authentication failed" in lowered ||
                "invalid password" in lowered || "incorrect password" in lowered ||
                "err_invalid_credentials" in lowered ||
                (("apple id" in lowered || "username" in lowered || "password" in lowered) && "invalid" in lowered) ->
                "Apple ID or password was rejected"
            "http 429" in lowered -> "Apple rate-limited the request — try again shortly"
            "http 401" in lowered || "http 403" in lowered -> "Apple rejected the request (${httpLabel(lowered)})"
            "http 5" in lowered -> "Apple server error — try again shortly"
            "timeout" in lowered || "deadline exceeded" in lowered -> "Network timeout while contacting Apple"
            "no such host" in lowered || "connection refused" in lowered ||
                "network is unreachable" in lowered || "tls" in lowered || "certificate" in lowered ||
                "i/o" in lowered -> "Network error while contacting Apple"
            "context canceled" in lowered -> "Request cancelled"
            else -> {
                val line = text.split("|")
                    .map { it.trim() }
                    .firstOrNull { it.startsWith("error:", ignoreCase = true) || it.isNotBlank() }
                    .orEmpty()
                val safe = sanitizeErrorLine(line)
                if (safe.isBlank()) "Native FairPlay request failed (exit $exitCode)" else safe
            }
        }
    }

    private fun httpLabel(lowered: String): String {
        val match = Regex("http (\\d{3})").find(lowered) ?: return "HTTP error"
        return "HTTP ${match.groupValues[1]}"
    }

    private fun sanitizeErrorLine(line: String): String {
        var safe = line.replace(Regex("https?://\\S+"), "<url>")
        safe = safe.replace(Regex("(?i)(bearer|token|password|dsid)=\\S+"), "$1=<redacted>")
        safe = safe.replace(Regex("\\s+"), " ").trim()
        if (safe.length > 160) safe = safe.take(157) + "…"
        return safe
    }

    private data class ParsedAccount(val name: String?, val region: String?)
    private data class ParsedSelection(
        val codec: String = "",
        val actualQuality: String = "",
        val sampleRate: Int = 0,
        val bitDepth: Int = 0,
        val bitRate: Int = 0,
    )
    private data class HelperResult(val exitCode: Int, val stdout: String, val stderr: String)
    private data class InteractiveResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
        val cancelled: Boolean,
    )

    private class AppPrivateFiles(context: Context) {
        private val root = File(context.filesDir, "native_fairplay").apply { mkdirs() }
        val stateDir = File(root, "state")
        val tempDir = File(context.cacheDir, "native_fairplay_tmp").apply { mkdirs() }
        private val caFile = File(root, "cacerts.pem")
        private val assets = context.assets

        fun ensureStateDir() {
            root.mkdirs()
            stateDir.mkdirs()
            tempDir.mkdirs()
        }

        fun ensureCaBundle(): File {
            synchronized(this) {
                if (!caFile.exists() || caFile.length() < 1024L) {
                    root.mkdirs()
                    val temp = File(root, "cacerts.pem.tmp")
                    assets.open("native/cacerts.pem").use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!temp.renameTo(caFile)) {
                        temp.copyTo(caFile, overwrite = true)
                        temp.delete()
                    }
                }
            }
            return caFile
        }
    }

    companion object {
        private const val TAG = "SonoraFairPlay"
        private const val HELPER_NAME = "libsonorahelper.so"
        private const val PROGRESS_PREFIX = "PROGRESS "
        private const val META_PREFIX = "META "
        private const val LOGIN_TIMEOUT_MS = 5 * 60_000L
    }
}
