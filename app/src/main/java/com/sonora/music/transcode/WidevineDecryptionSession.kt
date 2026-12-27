package com.sonora.music.transcode

import android.media.MediaCrypto
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DrmInitData
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.ExoMediaDrm
import com.sonora.music.auth.AppleAuthManager
import com.sonora.music.auth.SessionStore
import com.sonora.music.playback.AppleHlsResolver
import com.sonora.music.playback.AppleWidevineDrmCallback
import com.sonora.music.playback.WidevineMediaDrm
import okhttp3.OkHttpClient
import java.io.Closeable
import java.io.IOException

/**
 * One Widevine session used to decrypt Apple's HLS samples outside ExoPlayer.
 *
 * The streaming license is requested through the same `acquireWebPlaybackLicense` envelope
 * ExoPlayer uses ([AppleWidevineDrmCallback]), the CDM is forced to L3 on the Java side
 * ([WidevineMediaDrm]), and the session drives [MediaCrypto] attached to the framework
 * passthrough codec (`audio/raw`), which decrypts CENC/cbcs samples without decoding them.
 */
@OptIn(UnstableApi::class)
class WidevineDecryptionSession private constructor(
    private val drm: WidevineMediaDrm,
    private val sessionId: ByteArray,
    val mediaCrypto: MediaCrypto,
) : Closeable {

    override fun close() {
        runCatching { mediaCrypto.release() }
        runCatching { drm.closeSession(sessionId) }
        runCatching { drm.release() }
    }

    companion object {
        private const val TAG = "SonoraTranscode"

        fun open(
            adamId: String,
            pssh: String,
            isLibrary: Boolean,
            sessionStore: SessionStore,
            authManager: AppleAuthManager,
            http: OkHttpClient,
        ): WidevineDecryptionSession {
            val psshBytes = AppleHlsResolver.widevineInitData(pssh)
                ?: throw IOException("Invalid Widevine PSSH in playlist")
            val drm = WidevineMediaDrm(C.WIDEVINE_UUID)
            val callback = AppleWidevineDrmCallback(sessionStore, authManager, adamId, pssh, isLibrary, http)
            try {
                val sessionId = withProvisioning(drm, callback) { drm.openSession() }
                try {
                    val schemeData = DrmInitData.SchemeData(C.WIDEVINE_UUID, MimeTypes.VIDEO_MP4, psshBytes)
                    val keyRequest = withProvisioning(drm, callback) {
                        drm.getKeyRequest(
                            sessionId,
                            listOf(schemeData),
                            ExoMediaDrm.KEY_TYPE_STREAMING,
                            null,
                        )
                    }
                    val license = try {
                        callback.executeKeyRequest(C.WIDEVINE_UUID, keyRequest)
                    } catch (error: Throwable) {
                        throw IOException("Widevine license request failed: ${error.message ?: error.javaClass.simpleName}", error)
                    }
                    withProvisioning(drm, callback) {
                        drm.provideKeyResponse(sessionId, license.data)
                    }
                    val crypto = try {
                        MediaCrypto(C.WIDEVINE_UUID, sessionId)
                    } catch (error: Throwable) {
                        throw IOException("Could not create MediaCrypto session: ${error.message}", error)
                    }
                    val secureRequired = runCatching {
                        crypto.requiresSecureDecoderComponent(MimeTypes.AUDIO_RAW)
                    }.getOrDefault(false)
                    if (secureRequired) {
                        Log.w(TAG, "Widevine session reports that audio/raw needs a secure decoder; trying the non-secure passthrough codec anyway")
                    }
                    return WidevineDecryptionSession(drm, sessionId, crypto)
                } catch (error: Throwable) {
                    runCatching { drm.closeSession(sessionId) }
                    throw error
                }
            } catch (error: Throwable) {
                runCatching { drm.release() }
                throw if (error is IOException) error else IOException(error.message ?: "Widevine session failed", error)
            }
        }

        private fun isNotProvisioned(error: Throwable): Boolean =
            generateSequence(error) { it.cause }.any { cause ->
                val name = cause.javaClass.simpleName
                val message = cause.message.orEmpty()
                name.contains("NotProvisioned", ignoreCase = true) ||
                    message.contains("not provisioned", ignoreCase = true) ||
                    message.contains("NotProvisioned", ignoreCase = true)
            }

        private fun <T> withProvisioning(
            drm: WidevineMediaDrm,
            callback: AppleWidevineDrmCallback,
            action: () -> T,
        ): T {
            var provisioned = false
            while (true) {
                try {
                    return action()
                } catch (error: Throwable) {
                    if (provisioned || !isNotProvisioned(error)) throw error
                    provisioned = true
                    Log.i(TAG, "Widevine CDM is not provisioned; provisioning now")
                    val request = drm.getProvisionRequest()
                    val response = try {
                        callback.executeProvisionRequest(C.WIDEVINE_UUID, request)
                    } catch (provError: Throwable) {
                        throw IOException("Widevine provisioning failed: ${provError.message ?: provError.javaClass.simpleName}", provError)
                    }
                    drm.provideProvisionResponse(response.data)
                }
            }
        }
    }
}
