package com.sonora.music.auth

import android.util.Log
import com.sonora.music.core.AppleSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class AppleAuthException(message: String) : Exception(message)

/**
 * Web-only Apple ID authorization.
 *
 * The user signs in on Apple's own web page in a WebView. We never see the password.
 * After Apple sets its HttpOnly session cookies, we keep the cookie jar and use the
 * `media-user-token` cookie as the Music User Token, alongside the public developer
 * JWT that music.apple.com ships to every web player.
 */
class AppleAuthManager(
    private val sessionStore: SessionStore,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val tokenMutex = Mutex()

    @Volatile
    private var memoryToken: String? = sessionStore.current?.developerToken

    fun signOut() {
        sessionStore.clear()
        memoryToken = null
    }

    suspend fun scrapeDeveloperToken(forceRefresh: Boolean = false): String = withContext(Dispatchers.IO) {
        tokenMutex.withLock {
            val sessionToken = sessionStore.current?.developerToken.orEmpty()
            val cached = sessionToken.ifBlank { memoryToken.orEmpty() }
            if (!forceRefresh && isTokenFresh(cached)) return@withLock cached

            var lastError = "Apple developer token not found in web player bundle"
            val home = httpGet(BETA_HOME)
            val bundles = bundlePaths(home)
            if (bundles.isEmpty()) throw AppleAuthException("Could not locate the Apple Music web player bundle")

            for (bundle in bundles) {
                val js = httpGet("$WEB_ORIGIN/$bundle")
                val candidates = jwtCandidates(js)
                for (candidate in candidates) {
                    if (tokenWorks(candidate)) {
                        memoryToken = candidate
                        sessionStore.updateDeveloperToken(candidate)
                        return@withLock candidate
                    }
                }
                if (candidates.isNotEmpty()) {
                    lastError = "Apple web player token was rejected (${candidates.size} candidates in $bundle)"
                }
            }
            throw AppleAuthException(lastError)
        }
    }

    suspend fun buildSession(cookieJar: String): AppleSession = withContext(Dispatchers.IO) {
        val mediaUserToken = mediaUserTokenFromCookie(cookieJar)
            ?: throw AppleAuthException("Sign in did not return a media-user-token cookie. Please try again.")
        val developerToken = scrapeDeveloperToken(forceRefresh = true)
        val authHeaders = mapOf(
            "Authorization" to "Bearer $developerToken",
            "Origin" to WEB_ORIGIN,
            "Referer" to "$WEB_ORIGIN/",
            "User-Agent" to DESKTOP_UA,
            "Accept" to "application/json",
            "media-user-token" to mediaUserToken,
            "Cookie" to "media-user-token=$mediaUserToken",
        )

        // Apple's account endpoint carries the real storefront and subscription state under
        // root meta.subscription (not inside data[]): {meta:{subscription:{active, storefront}}}.
        var accountStorefront: String? = null
        var active: Boolean? = null
        try {
            val accountBody = httpGet("$AMP_API/v1/me/account?meta=subscription", authHeaders)
            val account = json.decodeFromString<com.sonora.music.api.AppleAccountResponse>(accountBody)
            accountStorefront = account.meta.subscription.storefront.lowercase().takeIf { it.matches(Regex("^[a-z]{2}$")) }
            active = account.meta.subscription.active
        } catch (error: Exception) {
            Log.w(TAG, "Account endpoint unavailable; falling back to storefront endpoint", error)
        }

        val endpointStorefront = runCatching {
            val body = httpGet("$AMP_API/v1/me/storefront", authHeaders)
            json.parseToJsonElement(body).let { root ->
                root.objectOrNull()?.get("data")?.let { data ->
                    (data as? kotlinx.serialization.json.JsonArray)?.firstOrNull()
                        ?.objectOrNull()?.get("id")?.primitiveText()
                }
            }
        }.getOrNull()?.lowercase()?.takeIf { it.matches(Regex("^[a-z]{2}$")) }

        val storefront = accountStorefront ?: endpointStorefront
            ?: throw AppleAuthException("Apple did not accept the web session. Please sign in again.")

        var canPlay = active != false
        val subscriptionType = when (active) {
            true -> "active"
            false -> "inactive"
            null -> ""
        }

        AppleSession(
            mediaUserToken = mediaUserToken,
            developerToken = developerToken,
            storefront = storefront,
            cookieJar = cookieJar,
            canPlayCatalog = canPlay,
            subscriptionType = subscriptionType,
            savedAt = System.currentTimeMillis(),
        )
    }

    suspend fun getStorefront(session: AppleSession): String = withContext(Dispatchers.IO) {
        runCatching {
            val body = httpGet(
                "$AMP_API/v1/me/storefront",
                mapOf(
                    "Authorization" to "Bearer ${session.developerToken}",
                    "Origin" to WEB_ORIGIN,
                    "Referer" to "$WEB_ORIGIN/",
                    "User-Agent" to DESKTOP_UA,
                    "Accept" to "application/json",
                    "media-user-token" to session.mediaUserToken,
                    "Cookie" to "media-user-token=${session.mediaUserToken}",
                ),
            )
            val data = json.parseToJsonElement(body).objectOrNull()?.get("data")
                ?.let { it as? kotlinx.serialization.json.JsonArray }?.firstOrNull()?.objectOrNull()
            data?.get("id")?.primitiveText()
        }.getOrNull()?.lowercase()?.takeIf { it.matches(Regex("^[a-z]{2}$")) }
            ?: session.storefront
    }

    private fun tokenWorks(token: String): Boolean = runCatching {
        val request = Request.Builder()
            .url("$AMP_API/v1/catalog/us/search?term=apple&types=songs&limit=1")
            .header("Authorization", "Bearer $token")
            .header("Origin", WEB_ORIGIN)
            .header("Referer", "$WEB_ORIGIN/")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response -> response.isSuccessful }
    }.getOrDefault(false)

    private fun httpGet(url: String, headers: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder().url(url).header("User-Agent", DESKTOP_UA).header("Accept", "*/*")
        headers.forEach { (key, value) -> builder.header(key, value) }
        client.newCall(builder.build()).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) {
                throw AppleAuthException("Apple request failed (${response.code})")
            }
            return body
        }
    }

    private fun isTokenFresh(token: String): Boolean {
        if (token.isBlank()) return false
        return runCatching {
            val payload = token.split('.').getOrNull(1) ?: return false
            val decoded = android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
            val exp = json.parseToJsonElement(decoded.decodeToString()).objectOrNull()
                ?.get("exp")?.primitiveText()?.toLongOrNull() ?: return false
            exp * 1000L - System.currentTimeMillis() > 24 * 60 * 60 * 1000L
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "SonoraAuth"
        const val WEB_ORIGIN = "https://music.apple.com"
        const val LOGIN_URL = "https://music.apple.com/us/login"
        const val AMP_API = "https://amp-api.music.apple.com"
        const val BETA_HOME = "https://beta.music.apple.com/"
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val BUNDLE_REGEXES = listOf(
            Regex("""/(assets/index[^/"]*\.js)"""),
            Regex("""/(assets/[A-Za-z0-9._~-]+\.js)"""),
        )
        private val JWT_REGEX = Regex("""eyJ[A-Za-z0-9_-]{6,}\.[A-Za-z0-9_-]{6,}\.[A-Za-z0-9_-]{6,}""")

        fun bundlePaths(html: String): List<String> =
            BUNDLE_REGEXES.flatMap { regex -> regex.findAll(html).map { it.groupValues[1] } }
                .filter { it.isNotBlank() }
                .distinct()
                .take(2)

        fun jwtCandidates(js: String): List<String> =
            JWT_REGEX.findAll(js).map { it.value }.distinct().toList()

        fun mediaUserTokenFromCookie(cookie: String): String? {
            cookie.split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0 && part.substring(0, idx).trim() == "media-user-token") {
                    val value = part.substring(idx + 1).trim()
                    if (value.isNotBlank()) return value
                }
            }
            val raw = cookie.trim()
            if (raw.isNotBlank() && !raw.contains('=') && !raw.contains(';')) return raw
            return null
        }
    }
}

private fun JsonObject?.objectOrNull(): JsonObject? = this
private fun kotlinx.serialization.json.JsonElement.objectOrNull(): JsonObject? = this as? JsonObject
private fun kotlinx.serialization.json.JsonElement.primitiveText(): String? =
    (this as? JsonPrimitive)?.contentOrNull
