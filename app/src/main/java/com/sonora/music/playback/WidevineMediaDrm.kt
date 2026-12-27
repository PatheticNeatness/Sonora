package com.sonora.music.playback

import android.os.PersistableBundle
import android.util.Log
import androidx.media3.common.DrmInitData
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.CryptoConfig
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import java.util.UUID

/**
 * Widevine CDM wrapper with two pragmatic safeguards for Apple Music playback:
 *
 *  - If a secure decoder exists for the MIME type, ask Media3 for it. L1 CDMs hand decrypted
 *    samples only to secure decoders; using a normal decoder there fails late with error 6006.
 *  - Start in L3 mode. Audio only needs L3, and L1 device provisioning has been failing with
 *    HTTP 400/401 on a growing set of Android devices (Media3 issue #3392, late 2026). If the
 *    CDM does not expose the securityLevel property, keep its default instance and fall back to
 *    L3 later if provisioning fails.
 */
@UnstableApi
class WidevineMediaDrm(private val uuid: UUID) : ExoMediaDrm {
    private var delegate: ExoMediaDrm
    private var forcedL3: Boolean
    private var openSessions = 0
    private var referenceCount = 1

    private var eventListener: ExoMediaDrm.OnEventListener? = null
    private var keyStatusListener: ExoMediaDrm.OnKeyStatusChangeListener? = null
    private var expirationListener: ExoMediaDrm.OnExpirationUpdateListener? = null
    private val stringProperties = mutableMapOf<String, String>()
    private val byteProperties = mutableMapOf<String, ByteArray>()

    init {
        val initial = create(forceL3 = true)
        delegate = initial.drm
        forcedL3 = initial.l3Applied
        Log.i(TAG, "Widevine CDM created (L3=${initial.l3Applied})")
    }

    private data class Created(val drm: ExoMediaDrm, val l3Applied: Boolean)

    @Synchronized
    private fun create(forceL3: Boolean): Created {
        val drm = FrameworkMediaDrm.newInstance(uuid)
        if (!forceL3) return Created(drm, false)
        return try {
            drm.setPropertyString(SECURITY_LEVEL, LEVEL_L3)
            Created(drm, true)
        } catch (error: Exception) {
            // Some CDMs do not offer the L3 switch. Keep the default instance rather than
            // failing playback outright; provisioning may still work on those devices.
            Log.w(TAG, "Widevine securityLevel=L3 is not supported; using the default CDM", error)
            Created(drm, false)
        }
    }

    @Synchronized
    private fun installListeners(drm: ExoMediaDrm) {
        drm.setOnEventListener(
            eventListener?.let { listener ->
                ExoMediaDrm.OnEventListener { _, sessionId, event, extra, data ->
                    listener.onEvent(this, sessionId, event, extra, data)
                }
            },
        )
        drm.setOnKeyStatusChangeListener(
            keyStatusListener?.let { listener ->
                ExoMediaDrm.OnKeyStatusChangeListener { _, sessionId, keys, hasNewUsableKey ->
                    listener.onKeyStatusChange(this, sessionId, keys, hasNewUsableKey)
                }
            },
        )
        drm.setOnExpirationUpdateListener(
            expirationListener?.let { listener ->
                ExoMediaDrm.OnExpirationUpdateListener { _, sessionId, expirationTimeMs ->
                    listener.onExpirationUpdate(this, sessionId, expirationTimeMs)
                }
            },
        )
    }

    @Synchronized
    private fun fallBackToL3(reason: String): Boolean {
        if (forcedL3 || openSessions > 0) return false
        val replacement = runCatching { create(forceL3 = true) }.getOrElse {
            Log.w(TAG, "$reason; forcing L3 also failed", it)
            return false
        }
        if (!replacement.l3Applied) {
            try {
                replacement.drm.release()
            } catch (error: Exception) {
                Log.w(TAG, "Could not release unused L3 attempt", error)
            }
            return false
        }
        val previous = delegate
        delegate = replacement.drm
        forcedL3 = true
        installListeners(replacement.drm)
        stringProperties.forEach { (name, value) ->
            try {
                replacement.drm.setPropertyString(name, value)
            } catch (error: Exception) {
                Log.w(TAG, "Could not forward DRM string property $name", error)
            }
        }
        byteProperties.forEach { (name, value) ->
            try {
                replacement.drm.setPropertyByteArray(name, value)
            } catch (error: Exception) {
                Log.w(TAG, "Could not forward DRM byte property $name", error)
            }
        }
        try {
            previous.release()
        } catch (error: Exception) {
            Log.w(TAG, "Could not release previous DRM instance", error)
        }
        Log.w(TAG, "$reason; switched Widevine to L3")
        return true
    }

    @Synchronized
    override fun setOnEventListener(listener: ExoMediaDrm.OnEventListener?) {
        eventListener = listener
        installListeners(delegate)
    }

    @Synchronized
    override fun setOnKeyStatusChangeListener(listener: ExoMediaDrm.OnKeyStatusChangeListener?) {
        keyStatusListener = listener
        installListeners(delegate)
    }

    @Synchronized
    override fun setOnExpirationUpdateListener(listener: ExoMediaDrm.OnExpirationUpdateListener?) {
        expirationListener = listener
        installListeners(delegate)
    }

    @Synchronized
    override fun openSession(): ByteArray {
        val sessionId = delegate.openSession()
        openSessions++
        return sessionId
    }

    @Synchronized
    override fun closeSession(sessionId: ByteArray) {
        try {
            delegate.closeSession(sessionId)
        } finally {
            if (openSessions > 0) openSessions--
        }
    }

    @Synchronized
    override fun setPlayerIdForSession(sessionId: ByteArray, playerId: PlayerId) =
        delegate.setPlayerIdForSession(sessionId, playerId)

    @Synchronized
    override fun getKeyRequest(
        scope: ByteArray,
        schemeDatas: List<DrmInitData.SchemeData>?,
        keyType: Int,
        optionalParameters: HashMap<String, String>?,
    ): ExoMediaDrm.KeyRequest = delegate.getKeyRequest(scope, schemeDatas, keyType, optionalParameters)

    @Synchronized
    override fun provideKeyResponse(scope: ByteArray, response: ByteArray): ByteArray? =
        delegate.provideKeyResponse(scope, response)

    @Synchronized
    override fun getProvisionRequest(): ExoMediaDrm.ProvisionRequest {
        val failure = try {
            return delegate.getProvisionRequest()
        } catch (error: Exception) {
            error
        }
        Log.w(TAG, "Widevine provisioning request failed", failure)
        if (fallBackToL3("provisioning request failed")) {
            try {
                return delegate.getProvisionRequest()
            } catch (second: Exception) {
                Log.w(TAG, "Provisioning request still failed on L3", second)
                return failedRequest(second)
            }
        }
        return failedRequest(failure)
    }

    /**
     * Runs on Media3's DRM handler thread, where throwing from [getProvisionRequest] directly
     * would escape uncaught. Instead we hand back a marked request and fail it here, so the
     * player reports a normal DRM provisioning error and falls back cleanly.
     */
    private fun failedRequest(error: Exception): ExoMediaDrm.ProvisionRequest {
        val reason = (error.message ?: error.javaClass.simpleName)
            .lineSequence().firstOrNull().orEmpty().take(180)
        val encoded = try {
            java.net.URLEncoder.encode(reason, "UTF-8")
        } catch (_: Exception) {
            ""
        }
        return ExoMediaDrm.ProvisionRequest(ByteArray(0), FAILED_PROVISION_PREFIX + encoded)
    }

    @Synchronized
    override fun provideProvisionResponse(response: ByteArray) {
        try {
            delegate.provideProvisionResponse(response)
        } catch (error: Exception) {
            if (!fallBackToL3("provisioning response rejected")) throw error
            try {
                delegate.provideProvisionResponse(response)
            } catch (second: Exception) {
                second.addSuppressed(error)
                throw second
            }
        }
    }

    @Synchronized
    override fun queryKeyStatus(sessionId: ByteArray): Map<String, String> = delegate.queryKeyStatus(sessionId)

    @Synchronized
    override fun requiresSecureDecoder(sessionId: ByteArray, mimeType: String): Boolean {
        val cdmWants = runCatching { delegate.requiresSecureDecoder(sessionId, mimeType) }.getOrDefault(false)
        if (forcedL3) return cdmWants
        return cdmWants || hasSecureDecoder(mimeType)
    }

    @Synchronized
    override fun acquire() {
        check(referenceCount > 0)
        referenceCount++
    }

    @Synchronized
    override fun release() {
        if (--referenceCount == 0) delegate.release()
    }

    @Synchronized
    override fun restoreKeys(sessionId: ByteArray, keySetId: ByteArray) = delegate.restoreKeys(sessionId, keySetId)

    @Synchronized
    override fun removeOfflineLicense(keySetId: ByteArray) = delegate.removeOfflineLicense(keySetId)

    @Synchronized
    override fun getOfflineLicenseKeySetIds(): List<ByteArray> = delegate.offlineLicenseKeySetIds

    @Synchronized
    override fun getMetrics(): PersistableBundle? = delegate.metrics

    @Synchronized
    override fun getPropertyString(propertyName: String): String = delegate.getPropertyString(propertyName)

    @Synchronized
    override fun getPropertyByteArray(propertyName: String): ByteArray = delegate.getPropertyByteArray(propertyName)

    @Synchronized
    override fun setPropertyString(propertyName: String, value: String) {
        delegate.setPropertyString(propertyName, value)
        if (propertyName != SECURITY_LEVEL) stringProperties[propertyName] = value
    }

    @Synchronized
    override fun setPropertyByteArray(propertyName: String, value: ByteArray) {
        delegate.setPropertyByteArray(propertyName, value)
        byteProperties[propertyName] = value
    }

    @Synchronized
    override fun createCryptoConfig(sessionId: ByteArray): CryptoConfig = delegate.createCryptoConfig(sessionId)

    @Synchronized
    override fun getCryptoType(): Int = delegate.cryptoType

    companion object {
        private const val TAG = "SonoraDrm"
        private const val SECURITY_LEVEL = "securityLevel"
        private const val LEVEL_L3 = "L3"
        private const val FAILED_PROVISION_PREFIX = "sonora-widevine://provision-failed?reason="

        /**
         * Throws a plain [IllegalStateException] (not a MediaDrmCallbackException) for a marked
         * failed request so Media3's DefaultDrmSession does not retry provisioning four times.
         */
        fun checkProvisionRequest(request: ExoMediaDrm.ProvisionRequest) {
            val url = request.defaultUrl.orEmpty()
            if (url.startsWith(FAILED_PROVISION_PREFIX)) {
                val reason = try {
                    java.net.URLDecoder.decode(url.removePrefix(FAILED_PROVISION_PREFIX), "UTF-8")
                } catch (_: Exception) {
                    ""
                }
                throw IllegalStateException("Widevine provisioning request failed: $reason")
            }
        }

        val PROVIDER: ExoMediaDrm.Provider = ExoMediaDrm.Provider { uuid -> WidevineMediaDrm(uuid) }

        private fun hasSecureDecoder(mimeType: String): Boolean = runCatching {
            androidx.media3.exoplayer.mediacodec.MediaCodecUtil
                .getDecoderInfos(mimeType, /* secure = */ true, /* tunneling = */ false)
                .isNotEmpty()
        }.getOrDefault(false)
    }
}
