package com.sonora.music.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.sonora.music.SonoraApp
import com.sonora.music.BuildConfig
import com.sonora.music.auth.AppleAuthException
import com.sonora.music.auth.AppleAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private data class LoginAttempt(val id: Int, val clearCookies: Boolean)

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onClose: () -> Unit,
    onSignedIn: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val container = (context.applicationContext as SonoraApp).container
    val scope = rememberCoroutineScope()

    var attempt by remember { mutableStateOf(LoginAttempt(0, true)) }
    var verifying by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Loading Apple's sign-in page…") }

    val webView = remember {
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true)
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.setSupportMultipleWindows(false)
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.userAgentString = AppleAuthManager.DESKTOP_UA
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.setSupportZoom(true)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    status = if (url?.contains("music.apple.com") == true) {
                        "Finish signing in, or open the web player if already signed in."
                    } else {
                        "Sign in with your Apple ID on Apple's website."
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.destroy()
            } catch (_: Throwable) {
                // The WebView can already be detached during teardown; nothing left to clean.
            }
        }
    }

    LaunchedEffect(attempt) {
        error = null
        verifying = false
        if (attempt.clearCookies) {
            status = strings.loadingAppleSignIn
            clearWebViewCookies()
            webView.loadUrl(AppleAuthManager.LOGIN_URL)
        }
        while (isActive) {
            delay(650)
            val cookieJar = collectAppleCookies()
            val mediaUserToken = AppleAuthManager.mediaUserTokenFromCookie(cookieJar) ?: continue
            verifying = true
            status = "Session found — verifying with Apple Music…"
            val result = runUiCatching { container.authManager.buildSession(cookieJar) }
            result.onSuccess { session ->
                container.sessionStore.save(session)
                verifying = false
                onSignedIn()
            }.onFailure { failure ->
                verifying = false
                error = friendlyLoadMessage(failure, "Apple did not accept the web session. Please try again.", strings)
            }
            break
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(strings.signInWithApple, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            strings.secureWebSignIn,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize(),
                )
                if (verifying) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            AppLoading(
                                label = strings.verifyingWithApple,
                                modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                            )
                        }
                    }
                }
            }
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (error != null) {
                        Text(
                            text = error.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    attempt = LoginAttempt(attempt.id + 1, clearCookies = false)
                                },
                                enabled = !verifying,
                            ) { Text("Try again") }
                            OutlinedButton(
                                onClick = {
                                    attempt = LoginAttempt(attempt.id + 1, clearCookies = true)
                                },
                                enabled = !verifying,
                            ) { Text("Reload sign-in page") }
                        }
                    } else {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Your password stays on Apple's page. Sonora only keeps the session cookies Apple issues after sign-in, encrypted on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

internal suspend fun clearWebViewCookies() {
    android.webkit.WebStorage.getInstance().deleteAllData()
    val manager = CookieManager.getInstance()
    withTimeoutOrNull(2000L) {
        suspendCancellableCoroutine<Unit> { cont ->
            manager.removeAllCookies {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }
    manager.flush()
}

private fun collectAppleCookies(): String {
    val manager = CookieManager.getInstance()
    val urls = listOf(
        "https://music.apple.com/",
        "https://music.apple.com/us/",
        "https://beta.music.apple.com/",
    )
    val byName = LinkedHashMap<String, String>()
    for (url in urls) {
        val cookie = manager.getCookie(url) ?: continue
        cookie.split(';').forEach { raw ->
            val part = raw.trim()
            val idx = part.indexOf('=')
            if (idx > 0) {
                val name = part.substring(0, idx).trim()
                if (name.isNotEmpty()) byName.putIfAbsent(name, part)
            }
        }
    }
    return byName.values.joinToString("; ")
}
