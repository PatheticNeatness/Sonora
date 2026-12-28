package com.sonora.music.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.sonora.music.core.AppleSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists the Apple Music web session (media-user-token, scraped developer token, cookie jar)
 * in an AES-GCM encrypted blob backed by the Android Keystore.
 */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _session = MutableStateFlow<AppleSession?>(null)
    val session: StateFlow<AppleSession?> = _session.asStateFlow()

    init {
        _session.value = load()
    }

    val current: AppleSession?
        get() = _session.value

    @Synchronized
    fun save(session: AppleSession) {
        _session.value = session
        write(session)
    }

    @Synchronized
    fun updateDeveloperToken(token: String) {
        val current = _session.value ?: return
        save(current.copy(developerToken = token))
    }

    @Synchronized
    fun updateStorefront(storefront: String) {
        val current = _session.value ?: return
        val normalized = storefront.lowercase().takeIf { it.matches(Regex("^[a-z]{2}$")) } ?: return
        if (normalized != current.storefront) save(current.copy(storefront = normalized))
    }

    /** Updates cached Apple Music subscription state without rewriting unchanged sessions. */
    @Synchronized
    fun updateSubscription(active: Boolean, storefront: String? = null) {
        val current = _session.value ?: return
        val normalizedStorefront = storefront?.lowercase()?.takeIf { it.matches(Regex("^[a-z]{2}$")) }
        val type = if (active) "active" else "inactive"
        val next = current.copy(
            subscriptionType = type,
            canPlayCatalog = active,
            storefront = normalizedStorefront ?: current.storefront,
        )
        if (next != current) save(next)
    }

    @Synchronized
    fun clear() {
        _session.value = null
        prefs.edit().remove(KEY_BLOB).apply()
    }

    private fun load(): AppleSession? {
        val blob = prefs.getString(KEY_BLOB, null) ?: return null
        return runCatching {
            val raw = Base64.decode(blob, Base64.NO_WRAP)
            if (raw.size < 13) return null
            val iv = raw.copyOfRange(0, IV_SIZE)
            val ciphertext = raw.copyOfRange(IV_SIZE, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            json.decodeFromString<AppleSession>(plain.decodeToString())
        }.getOrElse {
            prefs.edit().remove(KEY_BLOB).apply()
            null
        }
    }

    private fun write(session: AppleSession) {
        val plain = json.encodeToString(session).encodeToByteArray()
        if (encryptAndStore(plain)) return
        // Android Keystore entries can become permanently invalidated after lockscreen or
        // credential resets; regenerate the alias once and retry before giving up.
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        }
        if (!encryptAndStore(plain)) {
            Log.e(TAG, "Failed to persist encrypted Apple session to Android Keystore")
        }
    }

    private fun encryptAndStore(plain: ByteArray): Boolean = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain)
        val blob = Base64.encodeToString(iv + ciphertext, Base64.NO_WRAP)
        prefs.edit().putString(KEY_BLOB, blob).apply()
        true
    } catch (error: Exception) {
        Log.w(TAG, "Session encryption attempt failed: ${error.message}")
        false
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val TAG = "SonoraSession"
        const val PREFS_NAME = "sonora_secure_session"
        const val KEY_BLOB = "apple_session_v1"
        const val KEY_ALIAS = "sonora_session_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}
