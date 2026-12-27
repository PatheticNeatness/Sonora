package com.sonora.music.playback

import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallbackException
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Exchanges a Widevine challenge for an Apple Music license.
 *
 * Media3's stock HttpMediaDrmCallback posts the raw challenge, but Apple expects a JSON envelope
 * at play.itunes.apple.com/.../acquireWebPlaybackLicense and returns the license base64-encoded
 * inside a JSON object. This callback bridges the two.
 */
@UnstableApi
class AppleWidevineDrmCallback(
    private val sessionStore: SessionStore,
    private val authManager: AppleAuthManager,
    private val adamId: String,
    private val pssh: String,
    private val isLibrary: Boolean = false,
    private val httpClient: OkHttpClient = sharedHttpClient,
) : MediaDrmCallback {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun executeKeyRequest(uuid: UUID, request: ExoMediaDrm.KeyRequest): MediaDrmCallback.Response {
        if (uuid != C.WIDEVINE_UUID) throw failure(IllegalStateException("Unsupported DRM scheme $uuid"))
        if (adamId.isBlank() || pssh.isBlank()) throw failure(IllegalStateException("Missing Apple DRM parameters"))
        val session = sessionStore.current ?: throw failure(IllegalStateException("Sign in with Apple ID to play full tracks"))
        var token = runBlocking {
            runCatching { authManager.scrapeDeveloperToken() }
                .onFailure { Log.w(TAG, "Could not load developer token for license request", it) }
                .getOrNull()
        } ?: session.developerToken

        val challenge = Base64.encodeToString(request.data, Base64.NO_WRAP)
        fun buildPayload(uri: String, libraryFlag: Boolean): String = buildJsonObject {
            put("challenge", challenge)
            put("key-system", "com.widevine.alpha")
            put("uri", uri)
            put("adamId", adamId)
            put("isLibrary", libraryFlag)
            put("user-initiated", true)
        }.toString()

        // Apple reports -1001/-1002/-1003 without saying which field it disliked. Retry the
        // plausible flag/URI combinations (and the web-player's normalized data URI).
        val normalizedUri = runCatching { normalizeUri(pssh) }.getOrNull()
        val attempts = buildList {
            add(pssh to isLibrary)
            add(pssh to !isLibrary)
            if (!normalizedUri.isNullOrBlank() && normalizedUri != pssh) {
                add(normalizedUri to isLibrary)
                add(normalizedUri to !isLibrary)
            }
        }.distinct()

        try {
            var lastBody = ""
            var lastRoot: JsonObject? = null
            var tokenRefreshed = false
            for ((index, attempt) in attempts.withIndex()) {
                val (uri, libraryFlag) = attempt
                val payload = buildPayload(uri, libraryFlag)
                var response = postLicense(token, session.mediaUserToken, payload)
                if (response.code == 401 && !tokenRefreshed) {
                    // The cached web-player JWT can still look fresh while MZPlay rejects it.
                    tokenRefreshed = true
                    Log.w(TAG, "License got HTTP 401 for adamId=$adamId; refreshing developer token and retrying once")
                    val refreshed = runBlocking {
                        runCatching { authManager.scrapeDeveloperToken(forceRefresh = true) }
                            .onFailure { Log.w(TAG, "Developer token refresh failed", it) }
                            .getOrNull()
                    }
                    if (!refreshed.isNullOrBlank()) {
                        token = refreshed
                        response = postLicense(token, session.mediaUserToken, payload)
                    }
                }
                if (response.code !in 200..299) {
                    Log.w(TAG, "License request failed HTTP ${response.code} for adamId=$adamId: ${response.body.take(300)}")
                    throw IllegalStateException("License HTTP ${response.code}: ${response.body.take(200)}")
                }
                val body = response.body
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    ?: throw IllegalStateException("License response was not JSON: ${body.take(160)}")
                lastBody = body
                lastRoot = root
                val license = root.string("license")
                if (license.isNotBlank()) {
                    val bytes = runCatching { Base64.decode(license, Base64.DEFAULT) }
                        .getOrElse { throw IllegalStateException("License base64 decode failed", it) }
                    Log.d(TAG, "Widevine license acquired: ${bytes.size} bytes for adamId=$adamId (isLibrary=$libraryFlag, uri=${if (uri == normalizedUri && uri != pssh) "normalized" else "original"})")
                    return MediaDrmCallback.Response(bytes)
                }
                val status = root.string("status").ifBlank { root.string("errorCode") }
                val retryable = status in RETRYABLE_LICENSE_STATUSES
                if (retryable && index < attempts.lastIndex) {
                    Log.w(TAG, "License attempt adamId=$adamId isLibrary=$libraryFlag was refused ($status); retrying another variant")
                    continue
                }
                break
            }
            val root = lastRoot ?: JsonObject(emptyMap())
            val failureType = root.string("failureType")
            val customerMessage = root.string("customerMessage")
            val status = root.string("status")
            val detail = listOf(status, failureType, customerMessage).filter { it.isNotBlank() && it != "0" }
                .joinToString(" ")
            Log.w(TAG, "License response for adamId=$adamId had no license: ${lastBody.take(300)}")
            if (status == "-1002") {
                throw IllegalStateException("Apple Web API rejected Widevine license (-1002)")
            }
            throw IllegalStateException("Apple did not return a license${if (detail.isBlank()) "" else " ($detail)"}")
        } catch (error: Throwable) {
            Log.w(TAG, "License request failed for adamId=$adamId", error)
            throw failure(error)
        }
    }

    private fun postLicense(token: String, mediaUserToken: String, payload: String): LicenseResponse {
        val httpRequest = Request.Builder()
            .url(LICENSE_ENDPOINT)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "application/json")
            .header("Origin", AppleAuthManager.WEB_ORIGIN)
            .header("Referer", AppleAuthManager.WEB_ORIGIN + "/")
            .header("User-Agent", AppleAuthManager.DESKTOP_UA)
            .header("X-Apple-Renewal", "true")
            .header("Authorization", "Bearer $token")
            // MZPlay reads the Music User Token from this header (MusicKit JS does the same).
            .header("X-Apple-Music-User-Token", mediaUserToken)
            .header("media-user-token", mediaUserToken)
            .header("Cookie", "media-user-token=$mediaUserToken")
            .build()
        return httpClient.newCall(httpRequest).execute().use { response ->
            LicenseResponse(response.code, response.body?.string().orEmpty())
        }
    }

    private data class LicenseResponse(val code: Int, val body: String)

    override fun executeProvisionRequest(uuid: UUID, request: ExoMediaDrm.ProvisionRequest): MediaDrmCallback.Response {
        // A marked request means the CDM could not even build a certificate request (L1/L3 failure).
        // Throwing IllegalStateException here makes Media3 report a provisioning error immediately.
        WidevineMediaDrm.checkProvisionRequest(request)
        // Provisioning is between the device Widevine CDM and Google's certificate service.
        if (request.defaultUrl.isNullOrBlank() || request.data.isEmpty()) {
            throw failure(IllegalStateException("Widevine provisioning request was empty (CDM could not create a certificate request)"))
        }
        return try {
            provisionDelegate.executeProvisionRequest(uuid, request)
        } catch (error: MediaDrmCallbackException) {
            Log.w(TAG, "Widevine provisioning failed (url=${request.defaultUrl.take(120)})", error)
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Widevine provisioning failed before a response", error)
            throw failure(error)
        }
    }

    private val provisionDelegate by lazy {
        HttpMediaDrmCallback(LICENSE_ENDPOINT, DefaultHttpDataSource.Factory())
    }

    private fun failure(cause: Throwable): MediaDrmCallbackException {
        val dataSpec = DataSpec.Builder().setUri(Uri.parse(LICENSE_ENDPOINT)).build()
        return MediaDrmCallbackException(dataSpec, Uri.EMPTY, emptyMap(), 0L, cause)
    }

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    companion object {
        private const val TAG = "SonoraDrm"
        const val EXTRA_INTRO_URI = "com.sonora.music.intro.uri"
        const val EXTRA_INTRO_PSSH = "com.sonora.music.intro.pssh"
        const val EXTRA_INTRO_KEYSET_ID = "com.sonora.music.intro.keyset"
        const val LICENSE_ENDPOINT =
            "https://play.itunes.apple.com/WebObjects/MZPlay.woa/wa/acquireWebPlaybackLicense"

        private val sharedHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()

        fun licenseUri(adamId: String, pssh: String, isLibrary: Boolean = false): String =
            "$LICENSE_ENDPOINT?adamId=${encode(adamId)}&pssh=${encode(pssh)}&library=${if (isLibrary) "1" else "0"}"

        fun parseLicenseUri(uri: String): Triple<String, String, Boolean> {
            val query = uri.substringAfter('?', "")
            val params = query.split('&').mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx < 0) null else decode(part.substring(0, idx)) to decode(part.substring(idx + 1))
            }.toMap()
            return Triple(
                params["adamId"].orEmpty(),
                params["pssh"].orEmpty(),
                params["library"] == "1",
            )
        }

        private val RETRYABLE_LICENSE_STATUSES = setOf("-1001", "-1002", "-1003")

        private fun normalizeUri(uri: String): String {
            val value = uri.trim()
            if (!value.startsWith("data:", ignoreCase = true)) return value
            val payload = value.substringAfter("base64,", "").takeIf { it.isNotBlank() } ?: return value
            return "data:;base64,$payload"
        }

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
