package com.sonora.music.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.BuildConfig
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppIconOption
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.core.ThemeMode
import com.sonora.music.core.formatBytes
import com.sonora.music.data.MusicRepository
import com.sonora.music.fairplay.NativeFairPlay
import com.sonora.music.transcode.TranscodeCapabilities
import com.sonora.music.update.UpdateChecker
import com.sonora.music.update.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    sessionStore: SessionStore,
    repo: MusicRepository,
    updater: UpdateChecker,
    nativeFairPlay: NativeFairPlay,
    onBack: () -> Unit = {},
    onSignIn: () -> Unit,
) {
    val context = LocalContext.current
    val settings by prefs.settings.collectAsStateWithLifecycle()
    val session by sessionStore.session.collectAsStateWithLifecycle()
    val updateState by updater.state.collectAsStateWithLifecycle()
    val nativeState by nativeFairPlay.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val caps = remember { TranscodeCapabilities.current() }
    val losslessPlayable = caps.losslessPlayable
    val transcodesLossless = !caps.nativeAlacDecoder && caps.supportsLosslessTranscode
    val transcodeOutput = caps.preferredOutput?.label ?: "FLAC"
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val activeStorefront = settings.preferredStorefront.takeIf { it.isNotBlank() }
        ?: session?.storefront?.takeIf { it.isNotBlank() }
        ?: "us"

    val nativeFairPlaySignedIn = nativeState.signedIn
    val effectiveStreaming = settings.streamingQuality.effectiveForDevice(
        losslessPlayable,
        nativeFairPlaySignedIn,
    )
    val effectiveDownload = settings.downloadQuality.effectiveForDevice(
        losslessPlayable,
        nativeFairPlaySignedIn,
    )
    val bestSupported = AudioQuality.bestSupported(losslessPlayable, nativeFairPlaySignedIn)

    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmNativeSignOut by remember { mutableStateOf(false) }
    var showStorefrontPicker by remember { mutableStateOf(false) }
    var iconChangedNote by remember { mutableStateOf<String?>(null) }
    var showNativeLogin by remember { mutableStateOf(false) }
    var nativeBusy by remember { mutableStateOf(false) }
    var nativeError by remember { mutableStateOf<String?>(null) }
    var nativeUsername by remember { mutableStateOf("") }
    var nativePassword by remember { mutableStateOf("") }
    var nativeCodePrompt by remember { mutableStateOf<CompletableDeferred<String?>?>(null) }
    var nativeCodeDialog by remember { mutableStateOf(false) }
    var nativeCode by remember { mutableStateOf("") }
    var nativeCodeNotice by remember { mutableStateOf<String?>(null) }
    var nativeResending by remember { mutableStateOf(false) }
    var subscriptionChecking by remember { mutableStateOf(false) }
    var subscriptionError by remember { mutableStateOf(false) }
    var subscriptionRefreshTick by remember { mutableStateOf(0) }

    // Refresh the Apple Music subscription state whenever Settings opens or the account changes.
    // Apple exposes this on /v1/me/account?meta=subscription as meta.subscription.active.
    LaunchedEffect(session?.mediaUserToken, subscriptionRefreshTick) {
        if (sessionStore.current == null) {
            subscriptionChecking = false
            subscriptionError = false
            return@LaunchedEffect
        }
        subscriptionChecking = true
        subscriptionError = false
        val result = try {
            Result.success(repo.accountSubscription())
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            Result.failure(error)
        }
        val subscription = result.getOrNull()
        val active = subscription?.active
        if (active != null) {
            sessionStore.updateSubscription(active, subscription.storefront)
        } else {
            subscriptionError = true
        }
        subscriptionChecking = false
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out of Apple Music?") },
            text = {
                Text("This removes the saved web session and scraped developer token from this device. Downloads and preferences stay.")
            },
            confirmButton = {
                Button(onClick = {
                    confirmSignOut = false
                    sessionStore.clear()
                }) { Text("Sign out") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") }
            },
        )
    }

    if (showStorefrontPicker) {
        AlertDialog(
            onDismissRequest = { showStorefrontPicker = false },
            title = { Text("Choose storefront") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                    items(STOREFRONTS, key = { it.first }) { (code, name) ->
                        val selected = activeStorefront.equals(code, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    repo.setStorefront(code)
                                    showStorefrontPicker = false
                                }
                                .padding(horizontal = 4.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = code.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorefrontPicker = false }) { Text("Close") }
            },
        )
    }

    if (confirmNativeSignOut) {
        AlertDialog(
            onDismissRequest = { confirmNativeSignOut = false },
            title = { Text("Sign out of native FairPlay?") },
            text = {
                Text("This removes the FairPlay helper's saved Apple ID session from app-private storage. You stay signed in to the web session and downloads are kept.")
            },
            confirmButton = {
                Button(onClick = {
                    confirmNativeSignOut = false
                    scope.launch { nativeFairPlay.logout() }
                }) { Text("Sign out") }
            },
            dismissButton = {
                TextButton(onClick = { confirmNativeSignOut = false }) { Text("Cancel") }
            },
        )
    }

    if (showNativeLogin) {
        AlertDialog(
            onDismissRequest = {
                if (!nativeBusy) {
                    showNativeLogin = false
                    nativeError = null
                    nativePassword = ""
                }
            },
            title = { Text("Native FairPlay sign-in") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Apple only releases lossless ALAC keys to native apps. Sign in to Apple's FairPlay endpoints on this device; your password is sent only to Apple over TLS and is not stored. Two-factor authentication is supported.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = nativeUsername,
                        onValueChange = { nativeUsername = it },
                        label = { Text("Apple ID") },
                        singleLine = true,
                        enabled = !nativeBusy,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.Username },
                    )
                    OutlinedTextField(
                        value = nativePassword,
                        onValueChange = { nativePassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        enabled = !nativeBusy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.Password },
                    )
                    nativeError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (nativeBusy) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Contacting Apple…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !nativeBusy && nativeUsername.isNotBlank() && nativePassword.isNotEmpty(),
                    onClick = {
                        nativeError = null
                        nativeBusy = true
                        scope.launch {
                            try {
                                nativeFairPlay.login(
                                    username = nativeUsername.trim(),
                                    password = nativePassword,
                                    onCodeNeeded = {
                                        val deferred = CompletableDeferred<String?>()
                                        withContext(Dispatchers.Main.immediate) {
                                            nativeCode = ""
                                            nativeCodeNotice = null
                                            nativeResending = false
                                            nativeCodePrompt = deferred
                                            nativeCodeDialog = true
                                        }
                                        deferred.await()
                                    },
                                    onCodeResent = {
                                        withContext(Dispatchers.Main.immediate) {
                                            nativeResending = false
                                            nativeCodeNotice = "New verification code sent — check your trusted devices."
                                        }
                                    },
                                )
                                showNativeLogin = false
                                nativePassword = ""
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (error: Throwable) {
                                nativeError = error.message ?: "Native sign-in failed"
                            } finally {
                                nativeBusy = false
                                nativeResending = false
                                nativeCodeNotice = null
                                val pending = nativeCodePrompt
                                nativeCodePrompt = null
                                nativeCodeDialog = false
                                if (pending != null && !pending.isCompleted) pending.complete(null)
                            }
                        }
                    },
                ) { Text(if (nativeBusy) "Signing in…" else "Sign in") }
            },
            dismissButton = {
                TextButton(
                    enabled = !nativeBusy,
                    onClick = {
                        showNativeLogin = false
                        nativeError = null
                        nativePassword = ""
                    },
                ) { Text("Cancel") }
            },
        )
    }

    if (nativeCodeDialog) {
        val submitCode = {
            val pending = nativeCodePrompt
            nativeCodePrompt = null
            nativeCodeDialog = false
            nativeResending = false
            nativeCodeNotice = null
            val code = nativeCode
            nativeCode = ""
            pending?.complete(code)
        }
        AlertDialog(
            onDismissRequest = {
                val pending = nativeCodePrompt
                nativeCodePrompt = null
                nativeCodeDialog = false
                nativeResending = false
                nativeCodeNotice = null
                nativeCode = ""
                if (pending != null && !pending.isCompleted) pending.complete(null)
            },
            title = { Text("Apple two-factor authentication") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter the 6-digit code shown on your trusted Apple device.")
                    OutlinedTextField(
                        value = nativeCode,
                        onValueChange = { value -> nativeCode = value.filter { it.isDigit() }.take(6) },
                        label = { Text("6-digit code") },
                        singleLine = true,
                        enabled = !nativeResending,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (nativeCode.length == 6) submitCode() },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { contentType = ContentType.SmsOtpCode },
                    )
                    TextButton(
                        enabled = !nativeResending,
                        onClick = {
                            if (!nativeResending) {
                                nativeResending = true
                                nativeCodeNotice = "Requesting a new code…"
                                scope.launch {
                                    val requested = nativeFairPlay.resendTwoFactorCode()
                                    if (!requested) {
                                        nativeResending = false
                                        nativeCodeNotice = "Couldn't request a new code — cancel and sign in again."
                                    }
                                }
                            }
                        },
                    ) {
                        if (nativeResending) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (nativeResending) "Requesting new code…" else "Resend verification code")
                    }
                    nativeCodeNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = nativeCode.length == 6 && !nativeResending,
                    onClick = { submitCode() },
                ) { Text("Verify") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val pending = nativeCodePrompt
                    nativeCodePrompt = null
                    nativeCodeDialog = false
                    nativeResending = false
                    nativeCodeNotice = null
                    nativeCode = ""
                    pending?.complete(null)
                }) { Text("Cancel") }
            },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ── Account ──────────────────────────────────────────────
            item { SettingsSectionLabel("Account") }
            item {
                SettingsGroupCard {
                    val currentSession = session
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentSession == null) "Apple Music" else "Signed in",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (currentSession == null) {
                                    "Sign in to unlock full tracks, library & downloads"
                                } else {
                                    "${storefrontName(currentSession.storefront)} (${currentSession.storefront.uppercase()})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (currentSession == null) {
                            Button(onClick = onSignIn) { Text("Sign in") }
                        } else {
                            OutlinedButton(onClick = { confirmSignOut = true }) { Text("Sign out") }
                        }
                    }
                    if (currentSession != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SubscriptionStatusRow(
                            subscriptionType = currentSession.subscriptionType,
                            checking = subscriptionChecking,
                            failed = subscriptionError,
                            onRetry = { subscriptionRefreshTick++ },
                        )
                        KeyValueRow(
                            label = "Catalog playback",
                            value = if (currentSession.canPlayCatalog) "Full tracks" else "Preview clips only",
                        )
                        KeyValueRow(
                            label = "Session saved",
                            value = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                                .format(java.util.Date(currentSession.savedAt)),
                        )
                    }
                }
            }
            item {
                SettingsGroupCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Native FairPlay lossless",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    !nativeState.available -> "Helper unavailable for this device ABI"
                                    nativeState.signedIn -> buildString {
                                        append("Signed in")
                                        nativeState.accountName?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                        nativeState.region?.takeIf { it.isNotBlank() }?.let { append(" · ${it.uppercase()}") }
                                    }
                                    nativeState.loading -> "Checking native session…"
                                    else -> "Not signed in"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            !nativeState.available -> Unit
                            nativeState.loading && !nativeState.signedIn -> {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                            nativeState.signedIn -> {
                                OutlinedButton(onClick = { confirmNativeSignOut = true }) { Text("Sign out") }
                            }
                            else -> {
                                Button(onClick = {
                                    nativeError = null
                                    showNativeLogin = true
                                }) { Text("Sign in") }
                            }
                        }
                    }
                    Text(
                        text = "Apple only issues lossless ALAC keys to native apps. Sonora uses an on-device FairPlay helper (amcore-hiro-go, AGPL-3.0) with 2FA; the session stays in app-private storage. Used for lossless streaming and downloads when available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ── Audio & Playback ─────────────────────────────────────
            item { SettingsSectionLabel("Audio & Playback") }
            item {
                SettingsGroupCard {
                    QualitySelectorBlock(
                        title = "Streaming quality",
                        selected = effectiveStreaming,
                        losslessPlayable = losslessPlayable,
                        nativeFairPlaySignedIn = nativeFairPlaySignedIn,
                        transcodesLossless = transcodesLossless,
                        transcodeOutput = transcodeOutput,
                        bestSupported = bestSupported,
                        onSelect = { prefs.setStreamingQuality(it) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    QualitySelectorBlock(
                        title = "Download quality",
                        selected = effectiveDownload,
                        losslessPlayable = losslessPlayable,
                        nativeFairPlaySignedIn = nativeFairPlaySignedIn,
                        transcodesLossless = transcodesLossless,
                        transcodeOutput = transcodeOutput,
                        bestSupported = bestSupported,
                        onSelect = { prefs.setDownloadQuality(it) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SettingsSwitchRow(
                        title = "Show downloaded quality on songs",
                        subtitle = "Display a compact quality tag (e.g. AAC 256k, FLAC) next to the offline icon",
                        checked = settings.showDownloadQualityBadge,
                        onCheckedChange = { prefs.setShowDownloadQualityBadge(it) },
                    )
                    if (!nativeFairPlaySignedIn || !losslessPlayable || transcodesLossless) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                when {
                                    !nativeFairPlaySignedIn -> Icons.Rounded.Lock
                                    transcodesLossless -> Icons.Rounded.SyncAlt
                                    else -> Icons.Rounded.Memory
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp),
                            )
                            Text(
                                text = when {
                                    !nativeFairPlaySignedIn && !losslessPlayable ->
                                        "Lossless and Hi-Res Lossless require Native FairPlay sign-in, and this device does not support lossless playback. Highest supported: ${bestSupported.label} (${bestSupported.shortLabel})."
                                    !nativeFairPlaySignedIn ->
                                        "Lossless and Hi-Res Lossless require Native FairPlay sign-in above. Highest supported: ${bestSupported.label} (${bestSupported.shortLabel})."
                                    transcodesLossless ->
                                        "Lossless options are transcoded on this device: Apple's ALAC stream is decrypted with Native FairPlay and converted to $transcodeOutput (shown as \"Transcoded\" next to the quality indicator while playing and in downloads)."
                                    !losslessPlayable ->
                                        "Lossless playback is unavailable on this device. Highest supported: ${bestSupported.label} (${bestSupported.shortLabel})."
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // ── Appearance & Now Playing ─────────────────────────────
            item { SettingsSectionLabel("Appearance & Player") }
            item {
                SettingsGroupCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Theme", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = ThemeMode.entries
                        modes.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { prefs.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            ) {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    SettingsSwitchRow(
                        title = "Dynamic color",
                        subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            "Adapt app colors to your wallpaper"
                        } else {
                            "Requires Android 12 or newer"
                        },
                        checked = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onCheckedChange = { prefs.setDynamicColor(it) },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    SettingsSwitchRow(
                        title = "Artwork-matched player background",
                        subtitle = "Tint the fullscreen player with colors from the song cover",
                        checked = settings.nowPlayingArtworkBackground,
                        onCheckedChange = { prefs.setNowPlayingArtworkBackground(it) },
                    )

                    SettingsSwitchRow(
                        title = "Animate player background",
                        subtitle = "Slowly transform and blend across the song cover's colors",
                        checked = settings.nowPlayingArtworkBackground && settings.nowPlayingAnimateBackground,
                        enabled = settings.nowPlayingArtworkBackground,
                        onCheckedChange = { prefs.setNowPlayingAnimateBackground(it) },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Player progress bar",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = settings.nowPlayingProgressBarStyle.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val styles = PlayerProgressBarStyle.entries
                            styles.forEachIndexed { index, style ->
                                SegmentedButton(
                                    selected = settings.nowPlayingProgressBarStyle == style,
                                    onClick = { prefs.setNowPlayingProgressBarStyle(style) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = styles.size),
                                ) {
                                    Text(style.label, maxLines = 1)
                                }
                            }
                        }
                        Text(
                            "Choose the seek bar style in the fullscreen player, including Material 3 Expressive linear and wavy progress.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("App icon", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${settings.appIcon.label} · ${settings.appIcon.styleTag}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(AppIconOption.entries, key = { it.name }) { option ->
                                AppIconChoiceTile(
                                    option = option,
                                    selected = settings.appIcon == option,
                                    onClick = {
                                        if (settings.appIcon != option) {
                                            prefs.setAppIcon(option)
                                            iconChangedNote = "App icon switched to ${option.label} — your launcher may take a moment to refresh."
                                        }
                                    },
                                )
                            }
                        }
                        if (iconChangedNote != null) {
                            Text(
                                text = iconChangedNote.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // ── Catalog ──────────────────────────────────────────────
            item { SettingsSectionLabel("Catalog") }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showStorefrontPicker = true }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Storefront", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "${storefrontName(activeStorefront)} (${activeStorefront.uppercase()}) · Charts & catalog region",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "Change storefront",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ── Updates & About ──────────────────────────────────────
            item { SettingsSectionLabel("Updates & About") }
            item {
                SettingsGroupCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sonora v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                buildString {
                                    append("Build ${BuildConfig.VERSION_CODE}")
                                    if (updater.isConfigured) append(" · ${updater.githubRepo}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Check for updates on startup",
                        subtitle = "Automatically check GitHub Releases when Sonora opens",
                        checked = settings.checkUpdatesOnStartup,
                        onCheckedChange = { prefs.setCheckUpdatesOnStartup(it) },
                    )

                    when (val state = updateState) {
                        UpdateState.Idle -> {
                            OutlinedButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                Text("Check for updates")
                            }
                        }
                        UpdateState.Checking -> {
                            InlineLoading(label = "Checking GitHub Releases…")
                        }
                        is UpdateState.UpToDate -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "Up to date (v${state.currentVersion})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                TextButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                    Text("Check again")
                                }
                            }
                        }
                        is UpdateState.Available -> {
                            Text(
                                "Update available: ${state.release.title} (v${state.release.version})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (state.release.notes.isNotBlank()) {
                                Text(
                                    state.release.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!state.release.apkUrl.isNullOrBlank()) {
                                    Button(onClick = { updater.downloadApk(state.release) }) {
                                        val sizeHint = state.release.apkSizeBytes.takeIf { it > 0L }
                                            ?.let { " (${formatBytes(it)})" }.orEmpty()
                                        Text("Download APK$sizeHint")
                                    }
                                }
                                if (state.release.htmlUrl.isNotBlank()) {
                                    OutlinedButton(onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.release.htmlUrl)))
                                        } catch (_: Exception) {
                                        }
                                    }) {
                                        Text("View on GitHub")
                                    }
                                }
                            }
                        }
                        is UpdateState.Downloading -> {
                            Text(
                                "Downloading ${state.release.tagName}… ${(state.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        is UpdateState.ReadyToInstall -> {
                            Text(
                                "Downloaded ${state.release.tagName}. Ready to install.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Button(onClick = {
                                try {
                                    context.startActivity(updater.createInstallIntent(context, state.apkFile))
                                } catch (_: Exception) {
                                }
                            }) {
                                Text("Install update")
                            }
                        }
                        is UpdateState.Error -> {
                            Text(
                                state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                    Text("Retry")
                                }
                                updater.releasesPageUrl?.let { url ->
                                    TextButton(onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        } catch (_: Exception) {
                                        }
                                    }) {
                                        Text("Open GitHub")
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp),
                        )
                        Text(
                            "Native Material 3 Expressive player for Apple Music. Web sign-in stays on Apple's page and sessions are encrypted with Android Keystore. Not affiliated with Apple Inc.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualitySelectorBlock(
    title: String,
    selected: AudioQuality,
    losslessPlayable: Boolean,
    nativeFairPlaySignedIn: Boolean,
    transcodesLossless: Boolean,
    transcodeOutput: String,
    bestSupported: AudioQuality,
    onSelect: (AudioQuality) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape,
            ) {
                Text(
                    text = selected.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            AudioQuality.entries.forEach { quality ->
                val supported = !quality.wantsLossless || (losslessPlayable && nativeFairPlaySignedIn)
                val isTranscodedTier = quality.wantsLossless && transcodesLossless
                val isBest = quality == bestSupported
                FilterChip(
                    selected = selected == quality,
                    enabled = supported,
                    onClick = { onSelect(quality) },
                    leadingIcon = when {
                        !supported -> {
                            {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = if (quality.wantsLossless && !nativeFairPlaySignedIn) {
                                        "Requires Native FairPlay sign-in"
                                    } else {
                                        "Unavailable on this device"
                                    },
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        isTranscodedTier -> {
                            {
                                Icon(
                                    Icons.Rounded.SyncAlt,
                                    contentDescription = "Transcoded on device",
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        else -> null
                    },
                    label = {
                        Text(
                            if (isBest) "${quality.label} · Best" else quality.label,
                            maxLines = 1,
                        )
                    },
                )
            }
        }
        Text(
            text = if (selected.wantsLossless && transcodesLossless) {
                "${selected.detail} · Transcoded on device from ALAC to $transcodeOutput"
            } else {
                selected.detail
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 6.dp),
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun AppIconChoiceTile(
    option: AppIconOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    },
                    shape = shape,
                )
                .padding(3.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(15.dp)),
            ) {
                Image(
                    painter = painterResource(option.bgDrawableRes),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().scale(1.5f),
                )
                Image(
                    painter = painterResource(option.fgDrawableRes),
                    contentDescription = "${option.label} app icon",
                    modifier = Modifier.fillMaxSize().scale(1.5f),
                )
            }
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Selected",
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = option.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = option.styleTag,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SubscriptionStatusRow(
    subscriptionType: String,
    checking: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
) {
    val normalized = subscriptionType.lowercase()
    val hasKnownStatus = normalized.isNotBlank()
    val active = normalized == "active"
    val inactive = normalized == "inactive"
    val label = when {
        hasKnownStatus -> subscriptionLabel(normalized)
        checking -> "Checking…"
        failed -> "Unavailable"
        else -> "Not reported"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Subscription",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (checking && !hasKnownStatus) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = when {
                    active -> MaterialTheme.colorScheme.primaryContainer
                    inactive -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        active -> MaterialTheme.colorScheme.onPrimaryContainer
                        inactive -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            if (failed && !hasKnownStatus && !checking) {
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private fun subscriptionLabel(type: String): String = when (type.lowercase()) {
    "active" -> "Active"
    "inactive" -> "Inactive"
    "individual" -> "Individual"
    "family" -> "Family"
    "student" -> "Student"
    "" -> "Not reported"
    else -> type.replaceFirstChar { it.uppercase() }
}
