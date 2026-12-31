package com.takt.music.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import com.takt.music.core.PlaylistStart
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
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
import com.takt.music.BuildConfig
import com.takt.music.auth.SessionStore
import com.takt.music.core.AppIconOption
import com.takt.music.core.AppLanguage
import com.takt.music.core.AppPrefs
import com.takt.music.core.AudioQuality
import com.takt.music.core.ChromeBarEffect
import com.takt.music.core.ChromeBarTintMode
import com.takt.music.core.DEFAULT_MINI_PLAYER_BUTTONS
import com.takt.music.core.DynamicColorStyle
import com.takt.music.core.ExpressiveSeedPalette
import com.takt.music.core.MAX_CROSSFADE_SECONDS
import com.takt.music.core.MAX_MINI_PLAYER_BUTTONS
import com.takt.music.core.MiniPlayerButton
import com.takt.music.core.PlayerProgressBarStyle
import com.takt.music.core.ProgressBarPassedEffect
import com.takt.music.core.AdaptiveSound
import com.takt.music.core.DEFAULT_ADAPTIVE_SOUND
import com.takt.music.core.EnhancementMode
import com.takt.music.core.SoundEnhancementPreset
import com.takt.music.core.SoundEnhancementSettings
import com.takt.music.core.ThemeMode
import com.takt.music.core.formatBytes
import com.takt.music.data.BackupManager
import com.takt.music.data.BackupOptions
import com.takt.music.data.BackupPhase
import com.takt.music.data.ListeningHistoryStore
import com.takt.music.data.MusicRepository
import com.takt.music.data.PortableAudioSummary
import com.takt.music.download.DownloadRepository
import com.takt.music.fairplay.NativeFairPlay
import com.takt.music.transcode.TranscodeCapabilities
import com.takt.music.update.UpdateChecker
import com.takt.music.update.AppReleaseInfo
import com.takt.music.update.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class SettingsPage {
    HUB,
    ACCOUNT,
    APPEARANCE,
    AUDIO,
    LIBRARY,
    BACKUP,
    UPDATES,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    sessionStore: SessionStore,
    repo: MusicRepository,
    backup: BackupManager,
    downloads: DownloadRepository,
    listeningHistory: ListeningHistoryStore,
    updater: UpdateChecker,
    onUpdate: (AppReleaseInfo) -> Unit,
    nativeFairPlay: NativeFairPlay,
    onBack: () -> Unit = {},
    onSignIn: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val configuration = LocalConfiguration.current
    val systemLanguage = remember(configuration) {
        resolveAppLanguage(AppLanguage.SYSTEM, configuration.locales[0] ?: Locale.getDefault())
    }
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

    var activePage by rememberSaveable { mutableStateOf(SettingsPage.HUB) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmNativeSignOut by remember { mutableStateOf(false) }
    var showStorefrontPicker by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showPlaylistStartPicker by remember { mutableStateOf(false) }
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
    var subscriptionRefreshTick by remember { mutableIntStateOf(0) }

    val downloadedEntries by downloads.downloads.collectAsStateWithLifecycle()
    val historyData by listeningHistory.data.collectAsStateWithLifecycle()
    var audioSummary by remember { mutableStateOf(PortableAudioSummary(downloadedEntries.size, 0, 0L, 0)) }
    LaunchedEffect(downloadedEntries) {
        audioSummary = withContext(Dispatchers.IO) { backup.summarizePortableOfflineAudio() }
    }
    var exportSettings by rememberSaveable { mutableStateOf(true) }
    var exportPlaylists by rememberSaveable { mutableStateOf(true) }
    var exportSession by remember(session) { mutableStateOf(false) }
    var exportOffline by rememberSaveable { mutableStateOf(true) }
    var exportOfflineAudio by rememberSaveable { mutableStateOf(true) }
    val backupJob by backup.jobState.collectAsStateWithLifecycle()
    val backupBusy = backupJob.isBusy
    val backupProgress = backupJob.progress
    val exportSuccessMessage = backupJob.lastExportResult?.let { result ->
        strings.backupExportSuccess(
            sizeLabel = formatBytes(result.archiveBytes),
            trackCount = result.manifest.offlineTrackCount,
            audioCount = result.manifest.portableAudioCount,
        )
    }
    val exportErrorMessage = backupJob.exportError?.let { msg ->
        "${strings.backupFailedPrefix}: ${msg.ifBlank { strings.somethingWentWrong }}"
    }
    val importErrorMessage = backupJob.importError?.let { msg ->
        "${strings.backupRestoreFailedPrefix}: ${msg.ifBlank { strings.somethingWentWrong }}"
    }
    val pendingImportUri = backupJob.pendingImportUri
    val pendingImportManifest = backupJob.pendingImportManifest
    val lastImportResult = backupJob.lastImportResult
    var redownloadQueuedMessage by remember { mutableStateOf<String?>(null) }

    val exportOptions = BackupOptions(
        includeSettings = exportSettings,
        includePlaylists = exportPlaylists,
        includeSession = exportSession && session != null,
        includeOfflineTracks = exportOffline,
        includeOfflineAudio = exportOffline && exportOfflineAudio && audioSummary.portableCount > 0,
    )

    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { destUri ->
        // Consent is for one export only, including a cancelled document picker.
        val approvedSession = session.takeIf { exportSession }
        exportSession = false
        if (destUri == null) return@rememberLauncherForActivityResult
        backup.startExport(destUri, exportOptions, approvedSession)
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { sourceUri ->
        if (sourceUri == null) return@rememberLauncherForActivityResult
        redownloadQueuedMessage = null
        backup.startInspect(sourceUri)
    }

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

    fun signOut(includeNative: Boolean) {
        confirmSignOut = false
        (context.applicationContext as com.takt.music.TaktApp).container.authManager.signOut()
        scope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                val cleared = runCatching { clearWebViewCookies() }
                if (includeNative) nativeFairPlay.logout()
                if (cleared.isFailure) {
                    AppNoticeBus.show(strings.somethingWentWrong, long = true)
                }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(strings.signOutConfirmTitle) },
            text = {
                Column {
                    Text(strings.signOutConfirmMessage)
                    if (nativeFairPlaySignedIn) {
                        TextButton(onClick = { signOut(includeNative = true) }) { Text(strings.signOutAll) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { signOut(includeNative = false) }) { Text(strings.signOut) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text(strings.cancel) }
            },
        )
    }

    if (showPlaylistStartPicker) {
        AlertDialog(
            onDismissRequest = { showPlaylistStartPicker = false },
            title = { Text(strings.playlistStartTitle) },
            text = {
                Column(Modifier.selectableGroup()) {
                    PlaylistStart.entries.forEach { mode ->
                        val selected = settings.playlistStart == mode
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .selectable(selected, role = Role.RadioButton) {
                                    prefs.setPlaylistStart(mode)
                                    showPlaylistStartPicker = false
                                }
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(strings.playlistStartLabel(mode), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistStartPicker = false }) { Text(strings.close) }
            },
        )
    }

    if (showLanguagePicker) {
        AlertDialog(
            onDismissRequest = { showLanguagePicker = false },
            title = { Text(strings.chooseLanguage) },
            text = {
                Column {
                    AppLanguage.entries.forEach { lang ->
                        val selected = settings.language == lang
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    prefs.setLanguage(lang)
                                    showLanguagePicker = false
                                }
                                .padding(horizontal = 4.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (lang == AppLanguage.SYSTEM) strings.languageSystemDefault else lang.nativeName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                if (lang == AppLanguage.SYSTEM) {
                                    Text(
                                        text = systemLanguage.nativeName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = strings.selected,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguagePicker = false }) { Text(strings.close) }
            },
        )
    }

    if (showStorefrontPicker) {
        AlertDialog(
            onDismissRequest = { showStorefrontPicker = false },
            title = { Text(strings.chooseStorefront) },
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
                                    contentDescription = strings.selected,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStorefrontPicker = false }) { Text(strings.close) }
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

    val confirmManifest = pendingImportManifest
    val confirmUri = pendingImportUri
    if (confirmManifest != null && confirmUri != null) {
        val dateText = remember(confirmManifest.createdAt) {
            java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT,
            ).format(java.util.Date(confirmManifest.createdAt))
        }
        AlertDialog(
            onDismissRequest = { backup.dismissPendingImport() },
            title = { Text(strings.backupConfirmTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.backupManifestCreated(
                            confirmManifest.appVersionName.ifBlank { "?" },
                            dateText,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (confirmManifest.includesSettings) {
                            Text("• ${strings.backupOptionSettingsTitle}", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (confirmManifest.includesSession) {
                            Text(
                                "• ${strings.backupManifestSessionLine(confirmManifest.sessionStorefront)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (confirmManifest.includesPlaylists) {
                            Text(
                                "• ${strings.backupManifestPlaylistsLine(confirmManifest.playlistOverrideCount, confirmManifest.playlistCoverCount, confirmManifest.cacheSnapshotCount)}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (confirmManifest.includesOfflineTracks) {
                            Text(
                                "• ${strings.backupManifestOfflineLine(confirmManifest.offlineTrackCount, confirmManifest.portableAudioCount, formatBytes(confirmManifest.portableAudioBytes))}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Text(
                        text = strings.backupConfirmMergeNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        redownloadQueuedMessage = null
                        backup.startImport(confirmUri)
                    },
                ) {
                    Text(strings.backupConfirmButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { backup.dismissPendingImport() }) {
                    Text(strings.cancel)
                }
            },
        )
    }

    BackHandler(enabled = activePage != SettingsPage.HUB) {
        activePage = SettingsPage.HUB
    }

    val topBarTitle = when (activePage) {
        SettingsPage.HUB -> strings.settings
        SettingsPage.ACCOUNT -> strings.settingsCategoryAccount
        SettingsPage.APPEARANCE -> strings.settingsCategoryAppearance
        SettingsPage.AUDIO -> strings.settingsCategoryAudio
        SettingsPage.LIBRARY -> strings.settingsCategoryLibrary
        SettingsPage.BACKUP -> strings.settingsCategoryBackup
        SettingsPage.UPDATES -> strings.sectionUpdatesAbout
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(topBarTitle, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activePage != SettingsPage.HUB) activePage = SettingsPage.HUB else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { padding ->
        AnimatedContent(
            targetState = activePage,
            modifier = Modifier.fillMaxSize().padding(padding),
            transitionSpec = {
                val forward = targetState != SettingsPage.HUB && initialState == SettingsPage.HUB
                if (forward) {
                    (slideInHorizontally(tween(190)) { it / 18 } + fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(160)) { -it / 20 } + fadeOut(tween(130)))
                } else {
                    (slideInHorizontally(tween(190)) { -it / 18 } + fadeIn(tween(170))) togetherWith
                        (slideOutHorizontally(tween(160)) { it / 20 } + fadeOut(tween(130)))
                }
            },
            label = "settingsPageTransition",
        ) { page ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    SettingsPage.HUB -> {
                        if (!settings.showDownloadsInBottomBar || !settings.showHistoryInBottomBar) {
                            item { SettingsSectionLabel(strings.settingsQuickAccessSection) }
                            if (!settings.showDownloadsInBottomBar) {
                                item {
                                    val totalBytes = remember(downloadedEntries) { downloadedEntries.sumOf { it.bytes } }
                                    val downloadsSummary = if (downloadedEntries.isNotEmpty()) {
                                        strings.savedCountSummary(downloadedEntries.size, formatBytes(totalBytes))
                                    } else {
                                        strings.noDownloadsYet
                                    }
                                    SettingsCategoryCard(
                                        icon = Icons.Rounded.Download,
                                        title = strings.tabDownloads,
                                        subtitle = downloadsSummary,
                                        onClick = onOpenDownloads,
                                    )
                                }
                            }
                            if (!settings.showHistoryInBottomBar) {
                                item {
                                    val historySummary = if (historyData.totalPlayCount > 0) {
                                        strings.historySummary(historyData.totalPlayCount, historyData.uniqueTrackCount)
                                    } else {
                                        strings.noHistoryYet
                                    }
                                    SettingsCategoryCard(
                                        icon = Icons.Rounded.History,
                                        title = strings.listeningHistoryTitle,
                                        subtitle = historySummary,
                                        onClick = onOpenHistory,
                                    )
                                }
                            }
                            item { SettingsSectionLabel(strings.settings) }
                        }
                        item {
                            val accountSummary = buildString {
                                if (session != null) {
                                    append(strings.signedIn)
                                    append(" · ")
                                    append(activeStorefront.uppercase())
                                } else {
                                    append(strings.signInAccountPrompt)
                                }
                                if (nativeState.signedIn) append(" · FairPlay")
                            }
                            SettingsCategoryCard(
                                icon = Icons.Rounded.AccountCircle,
                                title = strings.settingsCategoryAccount,
                                subtitle = accountSummary,
                                onClick = { activePage = SettingsPage.ACCOUNT },
                            )
                        }
                        item {
                            val appearanceSummary = buildList {
                                add(strings.themeLabel(settings.themeMode))
                                add(strings.dynamicColorStyleLabel(settings.dynamicColorStyle))
                                when (settings.chromeBarTintMode) {
                                    ChromeBarTintMode.THEME -> add("${strings.chromeBarTintModeLabel(ChromeBarTintMode.THEME)} ${settings.chromeDynamicColorPercent}%")
                                    ChromeBarTintMode.ARTWORK -> add("${strings.chromeBarTintModeLabel(ChromeBarTintMode.ARTWORK)} ${settings.miniPlayerArtworkIntensityPercent}%")
                                    ChromeBarTintMode.DEFAULT -> Unit
                                }
                            }.joinToString(" · ")
                            SettingsCategoryCard(
                                icon = Icons.Rounded.Palette,
                                title = strings.settingsCategoryAppearance,
                                subtitle = appearanceSummary,
                                onClick = { activePage = SettingsPage.APPEARANCE },
                            )
                        }
                        item {
                            val audioSummary = buildList {
                                add(effectiveStreaming.shortLabel)
                                if (settings.soundEnhancement.aurora.enabled) {
                                    add(if (settings.soundEnhancement.aurora.tuning.isV2) "Aurora 2.0" else "Aurora")
                                } else if (settings.soundEnhancement.adaptive.active) {
                                    add(strings.modeLabel(settings.soundEnhancement.adaptive.mode))
                                }
                                if (settings.soundEnhancement.eqActive) {
                                    add(strings.soundPresetLabel(settings.soundEnhancement.preset))
                                }
                                if (settings.crossfadeSeconds > 0) {
                                    add(strings.crossfadeSummaryShort(settings.crossfadeSeconds))
                                }
                            }.joinToString(" · ")
                            SettingsCategoryCard(
                                icon = Icons.Rounded.GraphicEq,
                                title = strings.settingsCategoryAudio,
                                subtitle = audioSummary,
                                onClick = { activePage = SettingsPage.AUDIO },
                            )
                        }
                        item {
                            val librarySummary = strings.playlistStartLabel(settings.playlistStart)
                            SettingsCategoryCard(
                                icon = Icons.Rounded.LibraryMusic,
                                title = strings.settingsCategoryLibrary,
                                subtitle = librarySummary,
                                onClick = { activePage = SettingsPage.LIBRARY },
                            )
                        }
                        item {
                            val backupSummary = if (audioSummary.totalOfflineCount > 0) {
                                "${strings.trackCountText(audioSummary.totalOfflineCount)} · ${formatBytes(audioSummary.portableBytes)}"
                            } else {
                                strings.backupHubSubtitle
                            }
                            SettingsCategoryCard(
                                icon = Icons.Rounded.Backup,
                                title = strings.settingsCategoryBackup,
                                subtitle = backupSummary,
                                onClick = { activePage = SettingsPage.BACKUP },
                            )
                        }
                        item {
                            val availableUpdate = updateState as? UpdateState.Available
                            val updatesSummary = availableUpdate?.let {
                                strings.updateAvailableTitle(it.release.version)
                            } ?: "Takt v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}"
                            SettingsCategoryCard(
                                icon = Icons.Rounded.SystemUpdate,
                                title = strings.sectionUpdatesAbout,
                                subtitle = updatesSummary,
                                highlightSubtitle = availableUpdate != null,
                                onClick = { activePage = SettingsPage.UPDATES },
                            )
                        }
                    }

                    SettingsPage.ACCOUNT -> {
                        item { SettingsSectionLabel(strings.sectionAccount) }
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
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Apple Music",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (currentSession != null) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = strings.signedIn,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = "Not signed in",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (currentSession == null) {
                                    Text(
                                        text = strings.signInAccountPrompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    KeyValueRow(
                                        label = strings.storefront,
                                        value = "${storefrontName(currentSession.storefront)} (${currentSession.storefront.uppercase()})",
                                    )
                                    SubscriptionStatusRow(
                                        subscriptionType = currentSession.subscriptionType,
                                        checking = subscriptionChecking,
                                        failed = subscriptionError,
                                        onRetry = { subscriptionRefreshTick++ },
                                    )
                                    KeyValueRow(
                                        label = strings.catalogPlayback,
                                        value = if (currentSession.canPlayCatalog) strings.fullTracks else strings.previewClipsOnly,
                                    )
                                    KeyValueRow(
                                        label = strings.sessionSaved,
                                        value = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                                            .format(java.util.Date(currentSession.savedAt)),
                                    )
                                }
                                if (currentSession == null) {
                                    Button(
                                        onClick = onSignIn,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(strings.signIn, maxLines = 1, softWrap = false)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { confirmSignOut = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(strings.signOut, maxLines = 1, softWrap = false)
                                    }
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
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Native FairPlay lossless",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        when {
                                            !nativeState.available -> Text(
                                                text = "Helper unavailable for this device ABI",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            nativeState.signedIn -> Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = strings.signedIn,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                                )
                                            }
                                            nativeState.loading -> Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                                Text(
                                                    text = "Checking native session…",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            else -> Text(
                                                text = "Not signed in",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (nativeState.signedIn) {
                                    val accountLine = listOfNotNull(
                                        nativeState.accountName?.takeIf { it.isNotBlank() },
                                        nativeState.region?.takeIf { it.isNotBlank() }?.uppercase(),
                                    ).joinToString(" · ")
                                    if (accountLine.isNotBlank()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        Text(
                                            text = accountLine,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                Text(
                                    text = "Apple only issues lossless ALAC keys to native apps. Takt uses an on-device FairPlay helper (amcore-hiro-go, AGPL-3.0) with 2FA; the session stays in app-private storage. Used for lossless streaming and downloads when available.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                when {
                                    !nativeState.available -> Unit
                                    nativeState.loading && !nativeState.signedIn -> Unit
                                    nativeState.signedIn -> {
                                        OutlinedButton(
                                            onClick = { confirmNativeSignOut = true },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(strings.signOut, maxLines = 1, softWrap = false)
                                        }
                                    }
                                    else -> {
                                        Button(
                                            onClick = {
                                                nativeError = null
                                                showNativeLogin = true
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(strings.signIn, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                        item { SettingsSectionLabel(strings.sectionCatalog) }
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
                                        Text(strings.storefront, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${storefrontName(activeStorefront)} (${activeStorefront.uppercase()}) · ${strings.storefrontRegionHint}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = strings.chooseStorefront,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    SettingsPage.AUDIO -> {
                        item { SettingsSectionLabel(strings.settingsGroupAudioQuality) }
                        item {
                            SettingsGroupCard {
                                QualitySelectorBlock(
                                    title = strings.streamingQuality,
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
                                    title = strings.downloadQuality,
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
                                    title = strings.showDownloadQualityBadgeTitle,
                                    subtitle = strings.showDownloadQualityBadgeSubtitle,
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
                                                    "Lossless and Hi-Res Lossless require Native FairPlay sign-in in Account & Region. Highest supported: ${bestSupported.label} (${bestSupported.shortLabel})."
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
                        item { SettingsSectionLabel(strings.soundEnhancementTitle) }
                        item {
                            SettingsGroupCard {
                                SoundEnhancementBlock(
                                    settings = settings.soundEnhancement,
                                    onChange = prefs::setSound,
                                )
                            }
                        }
                        item { SettingsSectionLabel(strings.playbackTransitionsSectionTitle) }
                        item {
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    title = strings.skipTrailingNoiseTitle,
                                    subtitle = strings.skipTrailingNoiseSubtitle,
                                    checked = settings.skipTrailingSilenceAndNoise,
                                    onCheckedChange = { prefs.setSkipTrailingSilenceAndNoise(it) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SyncAlt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = strings.crossfadeTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Surface(
                                            color = if (settings.crossfadeSeconds > 0) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            shape = CircleShape,
                                        ) {
                                            Text(
                                                text = strings.crossfadeDurationLabel(settings.crossfadeSeconds),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (settings.crossfadeSeconds > 0) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = strings.crossfadeSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Slider(
                                        value = settings.crossfadeSeconds.toFloat(),
                                        onValueChange = { prefs.setCrossfadeSeconds(it.roundToInt()) },
                                        valueRange = 0f..MAX_CROSSFADE_SECONDS.toFloat(),
                                        steps = MAX_CROSSFADE_SECONDS - 1,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = strings.crossfadeDurationLabel(0),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = strings.crossfadeDurationLabel(MAX_CROSSFADE_SECONDS),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsPage.LIBRARY -> {
                        item { SettingsSectionLabel(strings.settingsCategoryLibrary) }
                        item {
                            SettingsGroupCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .clickable { showPlaylistStartPicker = true }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f)) {
                                        Text(strings.playlistStartTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            strings.playlistStartLabel(settings.playlistStart),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                SettingsSwitchRow(
                                    title = strings.playlistNumbersTitle,
                                    subtitle = strings.playlistNumbersDescription,
                                    checked = settings.showPlaylistNumbers,
                                    onCheckedChange = prefs::setShowPlaylistNumbers,
                                )
                            }
                        }
                    }

                    SettingsPage.APPEARANCE -> {
                        item { SettingsSectionLabel(strings.appearancePreviewTitle) }
                        item {
                            AppearanceLivePreviewStrip(
                                chromeBarTintMode = settings.chromeBarTintMode,
                                chromeDynamicPercent = settings.chromeDynamicColorPercent,
                                progressBarStyle = settings.nowPlayingProgressBarStyle,
                                progressBarPassedEffect = settings.nowPlayingProgressBarPassedEffect,
                                artworkBackground = settings.nowPlayingArtworkBackground,
                                miniPlayerArtworkIntensityPercent = settings.miniPlayerArtworkIntensityPercent,
                                miniPlayerAnimateBackground = settings.miniPlayerAnimateBackground,
                                bottomBarArtworkBackground = settings.bottomBarArtworkBackground,
                                chromeBarEffect = settings.chromeBarEffect,
                                miniPlayerOutlineEnabled = settings.miniPlayerOutlineEnabled,
                                bottomBarOutlineEnabled = settings.bottomBarOutlineEnabled,
                                outlineIntensityPercent = settings.miniPlayerOutlineIntensityPercent,
                            )
                        }
                        item { SettingsSectionLabel(strings.settingsGroupDynamicColors) }
                        item {
                            SettingsGroupCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(strings.theme, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                }
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    val modes = ThemeMode.entries
                                    modes.forEachIndexed { index, mode ->
                                        SegmentedButton(
                                            selected = settings.themeMode == mode,
                                            onClick = { prefs.setThemeMode(mode) },
                                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                        ) {
                                            Text(strings.themeLabel(mode), maxLines = 1)
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                val wallpaperDynamicActive = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                SettingsSwitchRow(
                                    title = strings.dynamicColor,
                                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        strings.dynamicColorSubtitle
                                    } else {
                                        strings.dynamicColorUnsupported
                                    },
                                    checked = wallpaperDynamicActive,
                                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                                    onCheckedChange = { prefs.setDynamicColor(it) },
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = strings.dynamicColorStyleTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(0.dp),
                                    ) {
                                        DynamicColorStyle.entries.forEach { style ->
                                            val selected = settings.dynamicColorStyle == style
                                            FilterChip(
                                                selected = selected,
                                                onClick = { prefs.setDynamicColorStyle(style) },
                                                label = { Text(strings.dynamicColorStyleLabel(style)) },
                                                leadingIcon = if (selected) {
                                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                } else null,
                                            )
                                        }
                                    }
                                    Text(
                                        text = strings.dynamicColorStyleHint(settings.dynamicColorStyle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (!wallpaperDynamicActive) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = strings.expressivePaletteTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            ExpressiveSeedPalette.entries.forEach { seed ->
                                                val selected = settings.expressiveSeedPalette == seed
                                                val swatch = Color(seed.seedArgb)
                                                Surface(
                                                    onClick = { prefs.setExpressiveSeedPalette(seed) },
                                                    shape = RoundedCornerShape(14.dp),
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.secondaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    border = if (selected) {
                                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                                    } else null,
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(16.dp)
                                                                .clip(CircleShape)
                                                                .background(swatch),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            if (selected) {
                                                                Icon(
                                                                    Icons.Rounded.Check,
                                                                    contentDescription = null,
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(11.dp),
                                                                )
                                                            }
                                                        }
                                                        Text(
                                                            text = strings.expressiveSeedLabel(seed),
                                                            style = MaterialTheme.typography.labelMedium,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionLabel(strings.settingsGroupFloatingBars) }
                        item {
                            SettingsGroupCard {
                                FloatingBarsLivePreview(
                                    tintMode = settings.chromeBarTintMode,
                                    themeTintPercent = settings.chromeDynamicColorPercent,
                                    artworkIntensityPercent = settings.miniPlayerArtworkIntensityPercent,
                                    animateArtwork = settings.miniPlayerAnimateBackground,
                                    extendArtworkToBottomBar = settings.bottomBarArtworkBackground,
                                    barEffect = settings.chromeBarEffect,
                                    miniPlayerButtons = settings.miniPlayerButtons,
                                    outlineEnabled = settings.miniPlayerOutlineEnabled,
                                    bottomBarOutlineEnabled = settings.bottomBarOutlineEnabled,
                                    outlineIntensityPercent = settings.miniPlayerOutlineIntensityPercent,
                                    bottomBarTabCount = 3 +
                                        (if (settings.showDownloadsInBottomBar) 1 else 0) +
                                        (if (settings.showHistoryInBottomBar) 1 else 0),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = strings.floatingBarColorSourceTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        val modes = ChromeBarTintMode.entries
                                        modes.forEachIndexed { index, mode ->
                                            SegmentedButton(
                                                selected = settings.chromeBarTintMode == mode,
                                                onClick = { prefs.setChromeBarTintMode(mode) },
                                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                            ) {
                                                Text(
                                                    strings.chromeBarTintModeLabel(mode),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = strings.chromeBarTintModeHint(settings.chromeBarTintMode),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                when (settings.chromeBarTintMode) {
                                    ChromeBarTintMode.DEFAULT -> Unit
                                    ChromeBarTintMode.THEME -> {
                                        SoundBoostSlider(
                                            label = strings.chromeDynamicColorPercentLabel,
                                            percent = settings.chromeDynamicColorPercent,
                                            onPercentChange = { prefs.setChromeDynamicColorPercent(it) },
                                            signed = false,
                                            steps = 19,
                                        )
                                    }
                                    ChromeBarTintMode.ARTWORK -> {
                                        SoundBoostSlider(
                                            label = strings.miniPlayerArtworkIntensityLabel,
                                            percent = settings.miniPlayerArtworkIntensityPercent,
                                            onPercentChange = { prefs.setMiniPlayerArtworkIntensityPercent(it) },
                                            signed = false,
                                            steps = 19,
                                        )
                                        SettingsSwitchRow(
                                            title = strings.miniPlayerAnimateBgTitle,
                                            subtitle = strings.miniPlayerAnimateBgSubtitle,
                                            checked = settings.miniPlayerAnimateBackground,
                                            onCheckedChange = { prefs.setMiniPlayerAnimateBackground(it) },
                                        )
                                        SettingsSwitchRow(
                                            title = strings.bottomBarArtworkBgTitle,
                                            subtitle = strings.bottomBarArtworkBgSubtitle,
                                            checked = settings.bottomBarArtworkBackground,
                                            onCheckedChange = { prefs.setBottomBarArtworkBackground(it) },
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = strings.barEffectTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(0.dp),
                                            ) {
                                                ChromeBarEffect.entries.forEach { effect ->
                                                    val selected = settings.chromeBarEffect == effect
                                                    FilterChip(
                                                        selected = selected,
                                                        onClick = { prefs.setChromeBarEffect(effect) },
                                                        label = { Text(strings.chromeBarEffectLabel(effect)) },
                                                        leadingIcon = if (selected) {
                                                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                        } else null,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = strings.chromeBarEffectHint(settings.chromeBarEffect),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                SettingsSwitchRow(
                                    title = strings.miniPlayerOutlineTitle,
                                    subtitle = strings.miniPlayerOutlineSubtitle,
                                    checked = settings.miniPlayerOutlineEnabled,
                                    onCheckedChange = { prefs.setMiniPlayerOutlineEnabled(it) },
                                )
                                SettingsSwitchRow(
                                    title = strings.bottomBarOutlineTitle,
                                    subtitle = strings.bottomBarOutlineSubtitle,
                                    checked = settings.bottomBarOutlineEnabled,
                                    onCheckedChange = { prefs.setBottomBarOutlineEnabled(it) },
                                )
                                if (settings.miniPlayerOutlineEnabled || settings.bottomBarOutlineEnabled) {
                                    SoundBoostSlider(
                                        label = strings.miniPlayerOutlineIntensityLabel,
                                        percent = settings.miniPlayerOutlineIntensityPercent,
                                        onPercentChange = { prefs.setMiniPlayerOutlineIntensityPercent(it) },
                                        signed = false,
                                        steps = 19,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                MiniPlayerButtonsConfigurator(
                                    buttons = settings.miniPlayerButtons,
                                    onChange = { prefs.setMiniPlayerButtons(it) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Text(
                                    text = strings.bottomBarTabsTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                SettingsSwitchRow(
                                    title = strings.showDownloadsInBottomBarTitle,
                                    subtitle = strings.showDownloadsInBottomBarSubtitle,
                                    checked = settings.showDownloadsInBottomBar,
                                    onCheckedChange = { prefs.setShowDownloadsInBottomBar(it) },
                                )
                                SettingsSwitchRow(
                                    title = strings.showHistoryInBottomBarTitle,
                                    subtitle = strings.showHistoryInBottomBarSubtitle,
                                    checked = settings.showHistoryInBottomBar,
                                    onCheckedChange = { prefs.setShowHistoryInBottomBar(it) },
                                )
                            }
                        }

                        item { SettingsSectionLabel(strings.settingsGroupNowPlaying) }
                        item {
                            SettingsGroupCard {
                                SettingsSwitchRow(
                                    title = strings.artworkBgTitle,
                                    subtitle = strings.artworkBgSubtitle,
                                    checked = settings.nowPlayingArtworkBackground,
                                    onCheckedChange = { prefs.setNowPlayingArtworkBackground(it) },
                                )
                                SettingsSwitchRow(
                                    title = strings.animateBgTitle,
                                    subtitle = strings.animateBgSubtitle,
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
                                            strings.progressBarTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = strings.progressBarStyleLabel(settings.nowPlayingProgressBarStyle),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        strings.progressBarSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val styles = PlayerProgressBarStyle.entries
                                    styles.chunked(2).forEach { rowStyles ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowStyles.forEach { style ->
                                                val selected = settings.nowPlayingProgressBarStyle == style
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .clickable { prefs.setNowPlayingProgressBarStyle(style) },
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    border = if (selected) {
                                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                                    } else null,
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                        ) {
                                                            Text(
                                                                text = strings.progressBarStyleLabel(style),
                                                                style = MaterialTheme.typography.titleSmall,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                maxLines = 1,
                                                            )
                                                            if (selected) {
                                                                Icon(
                                                                    Icons.Rounded.Check,
                                                                    contentDescription = strings.selected,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(16.dp),
                                                                )
                                                            }
                                                        }
                                                        ProgressStylePreview(
                                                            style = style,
                                                            passedEffect = settings.nowPlayingProgressBarPassedEffect,
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowStyles.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                strings.progressPassedEffectTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = strings.progressPassedEffectLabel(settings.nowPlayingProgressBarPassedEffect),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            strings.progressPassedEffectSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        val passedEffects = ProgressBarPassedEffect.entries
                                        passedEffects.chunked(2).forEach { rowEffects ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                rowEffects.forEach { effect ->
                                                    val selected = settings.nowPlayingProgressBarPassedEffect == effect
                                                    Surface(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .clickable { prefs.setNowPlayingProgressBarPassedEffect(effect) },
                                                        shape = RoundedCornerShape(14.dp),
                                                        color = if (selected) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                                        },
                                                        border = if (selected) {
                                                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                                        } else null,
                                                    ) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                        ) {
                                                            Text(
                                                                text = strings.progressPassedEffectLabel(effect),
                                                                style = MaterialTheme.typography.labelLarge,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                color = if (selected) {
                                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurface
                                                                },
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                            if (selected) {
                                                                Icon(
                                                                    Icons.Rounded.Check,
                                                                    contentDescription = strings.selected,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(16.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                if (rowEffects.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionLabel(strings.settingsGroupAppAndLanguage) }
                        item {
                            SettingsGroupCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { showLanguagePicker = true }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(strings.language, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = strings.languageDisplayName(settings.language, systemLanguage),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = strings.chooseLanguage,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(strings.appIcon, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${settings.appIcon.label} · ${settings.appIcon.styleTag}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(AppIconOption.entries, key = { it.name }) { option ->
                                            AppIconChoiceTile(
                                                option = option,
                                                selected = settings.appIcon == option,
                                                onClick = {
                                                    if (settings.appIcon != option) {
                                                        prefs.setAppIcon(option)
                                                        iconChangedNote = strings.iconSwitchedNotice(option.label)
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
                    }

                    SettingsPage.BACKUP -> {
                        item { SettingsSectionLabel(strings.backupExportSectionTitle) }
                        item {
                            SettingsGroupCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.FileUpload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            strings.backupExportSectionTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            strings.backupExportSectionSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                SettingsSwitchRow(
                                    title = strings.backupOptionSettingsTitle,
                                    subtitle = strings.backupOptionSettingsSubtitle,
                                    checked = exportSettings,
                                    enabled = !backupBusy,
                                    onCheckedChange = { exportSettings = it },
                                )
                                SettingsSwitchRow(
                                    title = strings.backupOptionPlaylistsTitle,
                                    subtitle = strings.backupOptionPlaylistsSubtitle,
                                    checked = exportPlaylists,
                                    enabled = !backupBusy,
                                    onCheckedChange = { exportPlaylists = it },
                                )
                                SettingsSwitchRow(
                                    title = strings.backupOptionSessionTitle,
                                    subtitle = session?.let {
                                        strings.backupOptionSessionSubtitleSignedIn(it.storefront)
                                    } ?: strings.backupOptionSessionSubtitleSignedOut,
                                    checked = exportSession && session != null,
                                    enabled = !backupBusy && session != null,
                                    onCheckedChange = { exportSession = it },
                                )
                                if (exportSession && session != null) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.WarningAmber,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                            )
                                            Text(
                                                text = strings.backupSessionPrivacyWarning,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                    }
                                }
                                SettingsSwitchRow(
                                    title = strings.backupOptionOfflineTitle,
                                    subtitle = strings.backupOptionOfflineSubtitle(audioSummary.totalOfflineCount),
                                    checked = exportOffline,
                                    enabled = !backupBusy,
                                    onCheckedChange = { exportOffline = it },
                                )
                                if (exportOffline && audioSummary.totalOfflineCount > 0) {
                                    Box(modifier = Modifier.padding(start = 14.dp)) {
                                        SettingsSwitchRow(
                                            title = strings.backupOptionOfflineAudioTitle,
                                            subtitle = strings.backupOptionOfflineAudioSubtitle(
                                                portableCount = audioSummary.portableCount,
                                                portableSize = formatBytes(audioSummary.portableBytes),
                                                deviceBoundCount = audioSummary.deviceBoundCount,
                                            ),
                                            checked = exportOfflineAudio && audioSummary.portableCount > 0,
                                            enabled = !backupBusy && audioSummary.portableCount > 0,
                                            onCheckedChange = { exportOfflineAudio = it },
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                            .format(java.util.Date())
                                        exportDocumentLauncher.launch("Takt-backup-$stamp.zip")
                                    },
                                    enabled = !backupBusy && exportOptions.hasAnySelection,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        Icons.Rounded.Backup,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.backupExportButton)
                                }

                                if (backupJob.phase == BackupPhase.EXPORTING) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (backupProgress >= 0f) {
                                                "${strings.backupExporting} ${(backupProgress * 100).roundToInt()}%"
                                            } else {
                                                strings.backupExporting
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (backupProgress >= 0f) {
                                            LinearProgressIndicator(
                                                progress = { backupProgress.coerceIn(0f, 1f) },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                }

                                exportErrorMessage?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }

                                exportSuccessMessage?.let { success ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = success,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionLabel(strings.backupImportSectionTitle) }
                        item {
                            SettingsGroupCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            strings.backupImportSectionTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            strings.backupImportSectionSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        importDocumentLauncher.launch(
                                            arrayOf(
                                                "application/zip",
                                                "application/x-zip-compressed",
                                                "application/octet-stream",
                                                "*/*",
                                            ),
                                        )
                                    },
                                    enabled = !backupBusy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.backupImportButton)
                                }

                                if (backupJob.phase == BackupPhase.INSPECTING || backupJob.phase == BackupPhase.IMPORTING) {
                                    val label = if (backupJob.phase == BackupPhase.INSPECTING) {
                                        strings.backupInspecting
                                    } else {
                                        strings.backupImporting
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (backupProgress >= 0f) {
                                                "$label ${(backupProgress * 100).roundToInt()}%"
                                            } else {
                                                label
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (backupProgress >= 0f) {
                                            LinearProgressIndicator(
                                                progress = { backupProgress.coerceIn(0f, 1f) },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                }

                                importErrorMessage?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }

                                lastImportResult?.let { restored ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    text = strings.backupRestoreCompleteTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                )
                                            }
                                            Text(
                                                text = strings.backupRestoreSummary(
                                                    settings = restored.restoredSettings,
                                                    session = restored.restoredSession,
                                                    covers = restored.restoredPlaylistCovers,
                                                    caches = restored.restoredCacheSnapshots,
                                                    offlineAudio = restored.restoredOfflineAudio,
                                                    pendingDownloadCount = restored.tracksNeedingDownload.size,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                            if (restored.tracksNeedingDownload.isNotEmpty()) {
                                                Button(
                                                    onClick = {
                                                        val queued = downloads.enqueueAll(restored.tracksNeedingDownload)
                                                        redownloadQueuedMessage = if (queued > 0) {
                                                            strings.queuedSongsNotice(queued)
                                                        } else {
                                                            strings.allSongsAlreadyDownloadedNotice
                                                        }
                                                    },
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Download,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(strings.backupRedownloadButton(restored.tracksNeedingDownload.size))
                                                }
                                            }
                                            redownloadQueuedMessage?.let { note ->
                                                Text(
                                                    text = note,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsPage.UPDATES -> {
                        item { SettingsSectionLabel(strings.sectionUpdatesAbout) }
                        item {
                            SettingsGroupCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Takt v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
                                    title = strings.checkUpdatesStartupTitle,
                                    subtitle = strings.checkUpdatesStartupSubtitle,
                                    checked = settings.checkUpdatesOnStartup,
                                    onCheckedChange = { prefs.setCheckUpdatesOnStartup(it) },
                                )

                                when (val state = updateState) {
                                    UpdateState.Idle -> {
                                        OutlinedButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                            Text(strings.checkForUpdates)
                                        }
                                    }
                                    UpdateState.Checking -> {
                                        InlineLoading(label = strings.checkingReleases)
                                    }
                                    is UpdateState.UpToDate -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Text(
                                                text = strings.upToDateText(state.currentVersion),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                                Text(strings.checkAgain, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                    is UpdateState.Available -> {
                                        Text(
                                            "${strings.updateAvailableTitle(state.release.version)} (${state.release.title})",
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
                                                Button(onClick = { onUpdate(state.release) }) {
                                                    val sizeHint = state.release.apkSizeBytes.takeIf { it > 0L }
                                                        ?.let { " (${formatBytes(it)})" }.orEmpty()
                                                    Text("${strings.installUpdate}$sizeHint")
                                                }
                                            }
                                            if (state.release.htmlUrl.isNotBlank()) {
                                                OutlinedButton(onClick = {
                                                    try {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.release.htmlUrl)))
                                                    } catch (_: Exception) {
                                                    }
                                                }) {
                                                    Text(strings.viewOnGitHub)
                                                }
                                            }
                                        }
                                    }
                                    is UpdateState.Downloading -> {
                                        Text(
                                            "${strings.downloadingVersionTitle(state.release.version)}… ${(state.progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        LinearProgressIndicator(
                                            progress = { state.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    is UpdateState.Installing -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(strings.installingUpdate, modifier = Modifier.weight(1f))
                                            TextButton(onClick = { updater.cancelInstall() }) {
                                                Text(strings.cancel)
                                            }
                                        }
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    is UpdateState.Error -> {
                                        Text(
                                            state.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                                Text(strings.retry)
                                            }
                                            updater.releasesPageUrl?.let { url ->
                                                TextButton(onClick = {
                                                    try {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    } catch (_: Exception) {
                                                    }
                                                }) {
                                                    Text(strings.openGitHub)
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
                                        strings.aboutFooter,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlightSubtitle: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (highlightSubtitle) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (highlightSubtitle) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppearanceLivePreviewStrip(
    chromeBarTintMode: ChromeBarTintMode,
    chromeDynamicPercent: Int,
    progressBarStyle: PlayerProgressBarStyle,
    progressBarPassedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
    artworkBackground: Boolean,
    miniPlayerArtworkIntensityPercent: Int = 75,
    miniPlayerAnimateBackground: Boolean = true,
    bottomBarArtworkBackground: Boolean = false,
    chromeBarEffect: ChromeBarEffect = ChromeBarEffect.FLUID,
    miniPlayerOutlineEnabled: Boolean = false,
    bottomBarOutlineEnabled: Boolean = false,
    outlineIntensityPercent: Int = 40,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val animSpec = tween<Color>(durationMillis = 220)
    val bg by animateColorAsState(scheme.background, animSpec, label = "prevBg")
    val primary by animateColorAsState(scheme.primary, animSpec, label = "prevPrimary")
    val onPrimary by animateColorAsState(scheme.onPrimary, animSpec, label = "prevOnPrimary")
    val primaryContainer by animateColorAsState(scheme.primaryContainer, animSpec, label = "prevPrimaryCont")
    val onPrimaryContainer by animateColorAsState(scheme.onPrimaryContainer, animSpec, label = "prevOnPrimaryCont")
    val secondaryContainer by animateColorAsState(scheme.secondaryContainer, animSpec, label = "prevSecondaryCont")
    val tertiary by animateColorAsState(scheme.tertiary, animSpec, label = "prevTertiary")
    val tertiaryContainer by animateColorAsState(scheme.tertiaryContainer, animSpec, label = "prevTertiaryCont")
    val surfaceLow by animateColorAsState(scheme.surfaceContainerLow, animSpec, label = "prevSurfaceLow")
    val surfaceHigh by animateColorAsState(scheme.surfaceContainerHigh, animSpec, label = "prevSurfaceHigh")
    val onSurface by animateColorAsState(scheme.onSurface, animSpec, label = "prevOnSurface")
    val onSurfaceVariant by animateColorAsState(scheme.onSurfaceVariant, animSpec, label = "prevOnSurfaceVar")
    val outlineVariant by animateColorAsState(scheme.outlineVariant, animSpec, label = "prevOutlineVar")

    val rawBarColors = chromeBarColors(
        scheme = scheme,
        enabled = chromeBarTintMode == ChromeBarTintMode.THEME,
        percent = chromeDynamicPercent,
    )
    val barBg by animateColorAsState(rawBarColors.container, animSpec, label = "prevBarBg")
    val barFg by animateColorAsState(rawBarColors.content, animSpec, label = "prevBarFg")
    val barSub by animateColorAsState(rawBarColors.secondaryContent, animSpec, label = "prevBarSub")
    val previewArtPalette = remember {
        ArtworkColorPalette(
            base = Color(0xFF1A1026),
            primary = Color(0xFF7A2E62),
            secondary = Color(0xFF1F4C73),
            accent = Color(0xFFA8425E),
        )
    }
    val miniArtworkActive = chromeBarTintMode == ChromeBarTintMode.ARTWORK && miniPlayerArtworkIntensityPercent > 0
    val bottomBarArtworkActive = miniArtworkActive && bottomBarArtworkBackground
    val miniEffective = remember(rawBarColors, previewArtPalette, miniArtworkActive, miniPlayerArtworkIntensityPercent, chromeBarEffect) {
        miniPlayerArtworkColors(rawBarColors, previewArtPalette, miniArtworkActive, miniPlayerArtworkIntensityPercent, chromeBarEffect)
    }
    val miniOutline = remember(miniPlayerOutlineEnabled, outlineIntensityPercent, chromeBarTintMode, scheme, previewArtPalette, miniArtworkActive) {
        miniPlayerOutlineBorder(
            enabled = miniPlayerOutlineEnabled,
            intensityPercent = outlineIntensityPercent,
            tintMode = chromeBarTintMode,
            scheme = scheme,
            palette = previewArtPalette,
            artworkActive = miniArtworkActive,
        )
    }
    val bottomOutline = remember(bottomBarOutlineEnabled, outlineIntensityPercent, chromeBarTintMode, scheme, previewArtPalette, bottomBarArtworkActive) {
        miniPlayerOutlineBorder(
            enabled = bottomBarOutlineEnabled,
            intensityPercent = outlineIntensityPercent,
            tintMode = chromeBarTintMode,
            scheme = scheme,
            palette = previewArtPalette,
            artworkActive = bottomBarArtworkActive,
        )
    }
    val (navActiveBg, _) = remember(scheme, rawBarColors.container, previewArtPalette, bottomBarArtworkActive, miniPlayerArtworkIntensityPercent, chromeBarEffect) {
        bottomBarActivePillColors(
            scheme = scheme,
            baseContainer = rawBarColors.container,
            palette = previewArtPalette,
            artworkActive = bottomBarArtworkActive,
            intensityPercent = miniPlayerArtworkIntensityPercent,
            effect = chromeBarEffect,
        )
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        // 1) Home / Library screen preview
        item(key = "preview-home") {
            PreviewPhoneFrame(
                caption = strings.tabHome,
                background = bg,
                borderColor = outlineVariant.copy(alpha = 0.7f),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                Modifier
                                    .width(42.dp)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(onSurface.copy(alpha = 0.85f)),
                            )
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(primaryContainer),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(primaryContainer, primary.copy(alpha = 0.55f)))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.MusicNote, null, tint = onPrimaryContainer, modifier = Modifier.size(16.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(tertiaryContainer, tertiary.copy(alpha = 0.55f)))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.LibraryMusic, null, tint = onSurface.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
                            }
                        }
                        repeat(2) { idx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(surfaceLow)
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (idx == 0) primaryContainer else secondaryContainer),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(Modifier.width(46.dp).height(4.dp).clip(CircleShape).background(onSurface.copy(alpha = 0.8f)))
                                    Box(Modifier.width(30.dp).height(3.dp).clip(CircleShape).background(onSurfaceVariant.copy(alpha = 0.55f)))
                                }
                            }
                        }
                    }
                    // Tinted miniplayer + floating nav pill
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (miniOutline != null) {
                                        Modifier.border(
                                            width = (miniOutline.first * 0.75f).dp,
                                            color = miniOutline.second,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                    } else Modifier,
                                )
                                .background(barBg),
                        ) {
                            if (miniArtworkActive) {
                                MiniPlayerArtworkBackground(
                                    palette = previewArtPalette,
                                    baseContainer = barBg,
                                    intensity = miniPlayerArtworkIntensityPercent / 100f,
                                    animate = miniPlayerAnimateBackground,
                                    effect = chromeBarEffect,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (miniArtworkActive) {
                                                    Brush.linearGradient(listOf(previewArtPalette.accent, previewArtPalette.secondary))
                                                } else {
                                                    Brush.linearGradient(listOf(primary.copy(alpha = 0.35f), primary.copy(alpha = 0.35f)))
                                                },
                                            ),
                                    )
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background((if (miniArtworkActive) miniEffective.content else barFg).copy(alpha = 0.85f)),
                                    )
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        null,
                                        tint = if (miniArtworkActive) miniEffective.content else barFg,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                                val miniPreviewBaseColor = if (miniArtworkActive) miniEffective.content.copy(alpha = 0.88f) else primary
                                val miniPreviewPassedColors = remember(previewArtPalette, miniArtworkActive, primary, scheme.secondary, tertiary) {
                                    resolvePassedEffectColors(
                                        palette = if (miniArtworkActive) previewArtPalette else null,
                                        onDarkSurface = miniArtworkActive,
                                        primary = primary,
                                        secondary = scheme.secondary,
                                        tertiary = tertiary,
                                    )
                                }
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(2.5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LinearProgressIndicator(
                                        progress = { 0.56f },
                                        modifier = Modifier.fillMaxWidth().height(2.dp),
                                        color = miniPreviewBaseColor,
                                        trackColor = Color.Transparent,
                                    )
                                    if (progressBarPassedEffect != ProgressBarPassedEffect.NONE) {
                                        PassedProgressEffectOverlay(
                                            effect = progressBarPassedEffect,
                                            style = PlayerProgressBarStyle.LINEAR,
                                            progress = { 0.56f },
                                            isPlaying = true,
                                            baseColor = miniPreviewBaseColor,
                                            passedColors = miniPreviewPassedColors,
                                            onDarkSurface = miniArtworkActive,
                                            horizontalInsetOverride = 0.dp,
                                            barHeightOverride = 2.dp,
                                            modifier = Modifier.fillMaxWidth().height(2.5.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .then(
                                    if (bottomOutline != null) {
                                        Modifier.border(
                                            width = (bottomOutline.first * 0.75f).dp,
                                            color = bottomOutline.second,
                                            shape = CircleShape,
                                        )
                                    } else Modifier,
                                )
                                .background(barBg),
                        ) {
                            if (bottomBarArtworkActive) {
                                MiniPlayerArtworkBackground(
                                    palette = previewArtPalette,
                                    baseContainer = barBg,
                                    intensity = miniPlayerArtworkIntensityPercent / 100f,
                                    animate = miniPlayerAnimateBackground,
                                    effect = chromeBarEffect,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                            val navSub = if (bottomBarArtworkActive) miniEffective.secondaryContent else barSub
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 5.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Box(Modifier.width(28.dp).height(11.dp).clip(CircleShape).background(navActiveBg))
                                Box(Modifier.size(6.dp).clip(CircleShape).background(navSub.copy(alpha = 0.65f)))
                                Box(Modifier.size(6.dp).clip(CircleShape).background(navSub.copy(alpha = 0.65f)))
                                Box(Modifier.size(6.dp).clip(CircleShape).background(navSub.copy(alpha = 0.65f)))
                            }
                        }
                    }
                }
            }
        }

        // 2) Playlist screen preview
        item(key = "preview-playlist") {
            PreviewPhoneFrame(
                caption = strings.playlists,
                background = bg,
                borderColor = outlineVariant.copy(alpha = 0.7f),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Brush.linearGradient(listOf(tertiaryContainer, primaryContainer))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.MusicNote, null, tint = onPrimaryContainer, modifier = Modifier.size(16.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.width(52.dp).height(6.dp).clip(CircleShape).background(onSurface.copy(alpha = 0.88f)))
                                Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(onSurfaceVariant.copy(alpha = 0.6f)))
                                Box(Modifier.width(28.dp).height(3.dp).clip(CircleShape).background(primary.copy(alpha = 0.7f)))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier.weight(1f).height(18.dp).clip(CircleShape).background(primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = onPrimary, modifier = Modifier.size(12.dp))
                            }
                            Box(
                                modifier = Modifier.weight(1f).height(18.dp).clip(CircleShape).background(secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.width(18.dp).height(4.dp).clip(CircleShape).background(onSurface.copy(alpha = 0.7f)))
                            }
                        }
                        // Highlighted active track + regular tracks
                        repeat(3) { idx ->
                            val activeRow = idx == 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (activeRow) primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                                    .padding(horizontal = 5.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (activeRow) primary else surfaceHigh),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(
                                        Modifier
                                            .width(if (activeRow) 50.dp else 40.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(if (activeRow) primary else onSurface.copy(alpha = 0.78f)),
                                    )
                                    Box(Modifier.width(28.dp).height(3.dp).clip(CircleShape).background(onSurfaceVariant.copy(alpha = 0.55f)))
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .then(
                                if (bottomOutline != null) {
                                    Modifier.border(
                                        width = (bottomOutline.first * 0.75f).dp,
                                        color = bottomOutline.second,
                                        shape = CircleShape,
                                    )
                                } else Modifier,
                            )
                            .background(barBg),
                    ) {
                        if (bottomBarArtworkActive) {
                            MiniPlayerArtworkBackground(
                                palette = previewArtPalette,
                                baseContainer = barBg,
                                intensity = miniPlayerArtworkIntensityPercent / 100f,
                                animate = miniPlayerAnimateBackground,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        val navSub = if (bottomBarArtworkActive) miniEffective.secondaryContent else barSub
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(navSub.copy(alpha = 0.65f)))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(navSub.copy(alpha = 0.65f)))
                            Box(Modifier.width(28.dp).height(11.dp).clip(CircleShape).background(navActiveBg))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(navSub.copy(alpha = 0.65f)))
                        }
                    }
                }
            }
        }

        // 3) Fullscreen Player preview
        item(key = "preview-player") {
            val playerBg = if (artworkBackground) {
                androidx.compose.ui.graphics.lerp(bg, primaryContainer, 0.42f)
            } else {
                bg
            }
            PreviewPhoneFrame(
                caption = strings.appearancePreviewPlayer,
                background = playerBg,
                borderColor = outlineVariant.copy(alpha = 0.7f),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(listOf(primaryContainer, tertiaryContainer))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = onPrimaryContainer, modifier = Modifier.size(28.dp))
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(Modifier.width(68.dp).height(6.dp).clip(CircleShape).background(onSurface.copy(alpha = 0.88f)))
                        Box(Modifier.width(44.dp).height(4.dp).clip(CircleShape).background(onSurfaceVariant.copy(alpha = 0.65f)))
                    }
                    val previewPassedColors = remember(primary, scheme.secondary, tertiary) {
                        resolvePassedEffectColors(
                            palette = null,
                            onDarkSurface = false,
                            primary = primary,
                            secondary = scheme.secondary,
                            tertiary = tertiary,
                        )
                    }
                    if (progressBarStyle == PlayerProgressBarStyle.SLIDER) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.weight(0.45f).height(4.dp).clip(CircleShape).background(primary))
                                Box(Modifier.size(8.dp).clip(CircleShape).background(primary))
                                Box(Modifier.weight(0.55f).height(4.dp).clip(CircleShape).background(onSurfaceVariant.copy(alpha = 0.3f)))
                            }
                            if (progressBarPassedEffect != ProgressBarPassedEffect.NONE) {
                                PassedProgressEffectOverlay(
                                    effect = progressBarPassedEffect,
                                    style = PlayerProgressBarStyle.LINEAR,
                                    progress = { 0.45f },
                                    isPlaying = true,
                                    baseColor = primary,
                                    passedColors = previewPassedColors,
                                    onDarkSurface = false,
                                    modifier = Modifier.fillMaxWidth().height(16.dp),
                                )
                            }
                        }
                    } else {
                        ProgressBarVisual(
                            style = progressBarStyle,
                            fraction = 0.48f,
                            isPlaying = true,
                            activeColor = primary,
                            trackColor = onSurfaceVariant.copy(alpha = 0.28f),
                            passedEffect = progressBarPassedEffect,
                            passedColors = previewPassedColors,
                            onDarkSurface = false,
                            modifier = Modifier.fillMaxWidth().height(18.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(secondaryContainer))
                        Box(
                            modifier = Modifier.size(28.dp).clip(CircleShape).background(primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = onPrimary, modifier = Modifier.size(16.dp))
                        }
                        Box(Modifier.size(18.dp).clip(CircleShape).background(secondaryContainer))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPhoneFrame(
    caption: String,
    background: Color,
    borderColor: Color,
    content: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Surface(
            modifier = Modifier.width(134.dp).height(198.dp),
            shape = RoundedCornerShape(20.dp),
            color = background,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 1.dp,
            content = content,
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun FloatingBarsLivePreview(
    tintMode: ChromeBarTintMode,
    themeTintPercent: Int,
    artworkIntensityPercent: Int,
    animateArtwork: Boolean,
    extendArtworkToBottomBar: Boolean,
    barEffect: ChromeBarEffect,
    miniPlayerButtons: List<MiniPlayerButton>,
    outlineEnabled: Boolean,
    bottomBarOutlineEnabled: Boolean,
    outlineIntensityPercent: Int,
    bottomBarTabCount: Int = 5,
) {
    val strings = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val baseChrome = chromeBarColors(
        scheme = scheme,
        enabled = tintMode == ChromeBarTintMode.THEME,
        percent = themeTintPercent,
    )
    val samplePalette = remember {
        ArtworkColorPalette(
            base = Color(0xFF1A1026),
            primary = Color(0xFF7A2E62),
            secondary = Color(0xFF1F4C73),
            accent = Color(0xFFA8425E),
        )
    }
    val miniArtworkActive = tintMode == ChromeBarTintMode.ARTWORK && artworkIntensityPercent > 0
    val bottomArtworkActive = miniArtworkActive && extendArtworkToBottomBar
    val miniColors = remember(baseChrome, samplePalette, miniArtworkActive, artworkIntensityPercent, barEffect) {
        miniPlayerArtworkColors(baseChrome, samplePalette, miniArtworkActive, artworkIntensityPercent, barEffect)
    }
    val bottomColors = remember(baseChrome, samplePalette, bottomArtworkActive, artworkIntensityPercent, barEffect) {
        miniPlayerArtworkColors(baseChrome, samplePalette, bottomArtworkActive, artworkIntensityPercent, barEffect)
    }
    val miniOutline = remember(outlineEnabled, outlineIntensityPercent, tintMode, scheme, samplePalette, miniArtworkActive) {
        miniPlayerOutlineBorder(
            enabled = outlineEnabled,
            intensityPercent = outlineIntensityPercent,
            tintMode = tintMode,
            scheme = scheme,
            palette = samplePalette,
            artworkActive = miniArtworkActive,
        )
    }
    val (pillBgRaw, pillFgRaw) = remember(scheme, baseChrome.container, samplePalette, bottomArtworkActive, artworkIntensityPercent, barEffect) {
        bottomBarActivePillColors(
            scheme = scheme,
            baseContainer = baseChrome.container,
            palette = samplePalette,
            artworkActive = bottomArtworkActive,
            intensityPercent = artworkIntensityPercent,
            effect = barEffect,
        )
    }
    val animSpec = tween<Color>(240)
    val miniBg by animateColorAsState(miniColors.container, animSpec, label = "fltMiniBg")
    val miniFg by animateColorAsState(miniColors.content, animSpec, label = "fltMiniFg")
    val miniSub by animateColorAsState(miniColors.secondaryContent, animSpec, label = "fltMiniSub")
    val bottomBg by animateColorAsState(bottomColors.container, animSpec, label = "fltBotBg")
    val bottomSub by animateColorAsState(bottomColors.secondaryContent, animSpec, label = "fltBotSub")
    val pillBg by animateColorAsState(pillBgRaw, animSpec, label = "fltPillBg")
    val pillFg by animateColorAsState(pillFgRaw, animSpec, label = "fltPillFg")

    val subtitleLabel = when (tintMode) {
        ChromeBarTintMode.DEFAULT -> strings.chromeBarTintModeLabel(ChromeBarTintMode.DEFAULT)
        ChromeBarTintMode.THEME -> "${strings.chromeBarTintModeLabel(ChromeBarTintMode.THEME)} · $themeTintPercent%"
        ChromeBarTintMode.ARTWORK -> "${strings.chromeBarTintModeLabel(ChromeBarTintMode.ARTWORK)} · $artworkIntensityPercent%"
    }

    val isMiniTranslucent = miniArtworkActive && barEffect.isTranslucent
    val isBottomTranslucent = bottomArtworkActive && barEffect.isTranslucent
    val bottomOutline = remember(bottomBarOutlineEnabled, outlineIntensityPercent, tintMode, scheme, samplePalette, bottomArtworkActive) {
        miniPlayerOutlineBorder(
            enabled = bottomBarOutlineEnabled,
            intensityPercent = outlineIntensityPercent,
            tintMode = tintMode,
            scheme = scheme,
            palette = samplePalette,
            artworkActive = bottomArtworkActive,
        )
    }
    val previewMiniBorder = miniOutline?.let { (widthDp, borderColor) -> BorderStroke(widthDp.dp, borderColor) }
        ?: if (isMiniTranslucent) BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)) else null
    val previewBottomBorder = bottomOutline?.let { (widthDp, borderColor) -> BorderStroke(widthDp.dp, borderColor) }
        ?: if (isBottomTranslucent) BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)) else null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = scheme.background,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle simulated list rows behind the bars so translucent Glass / Space effects are visible live.
            Column(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repeat(3) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    when (idx) {
                                        0 -> scheme.primaryContainer.copy(alpha = 0.7f)
                                        1 -> scheme.tertiaryContainer.copy(alpha = 0.7f)
                                        else -> scheme.secondaryContainer.copy(alpha = 0.7f)
                                    },
                                ),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.width(124.dp).height(7.dp).clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.22f)))
                            Box(Modifier.width(82.dp).height(5.dp).clip(CircleShape).background(scheme.onSurfaceVariant.copy(alpha = 0.16f)))
                        }
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Live Miniplayer Preview
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = if (miniArtworkActive) Color.Transparent else miniBg,
                    contentColor = miniFg,
                    border = previewMiniBorder,
                    tonalElevation = if (miniArtworkActive) 0.dp else 3.dp,
                ) {
                    Box {
                        if (miniArtworkActive) {
                            MiniPlayerArtworkBackground(
                                palette = samplePalette,
                                baseContainer = baseChrome.container,
                                intensity = artworkIntensityPercent.coerceIn(0, 100) / 100f,
                                animate = animateArtwork,
                                effect = barEffect,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.linearGradient(listOf(samplePalette.accent, samplePalette.secondary))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Takt",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = miniFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = miniSub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(if (miniPlayerButtons.size >= 4) 4.dp else 6.dp),
                                ) {
                                    miniPlayerButtons.forEach { btn ->
                                        val tint = when (btn) {
                                            MiniPlayerButton.FAVORITE -> FavoriteHeartColor
                                            MiniPlayerButton.SHUFFLE, MiniPlayerButton.REPEAT -> miniSub
                                            else -> miniFg
                                        }
                                        val size = when (btn) {
                                            MiniPlayerButton.PLAY_PAUSE -> 21.dp
                                            MiniPlayerButton.PREVIOUS, MiniPlayerButton.NEXT -> 19.dp
                                            else -> 17.dp
                                        }
                                        Icon(
                                            imageVector = miniPlayerButtonIcon(btn),
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(size),
                                        )
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { 0.45f },
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = if (miniArtworkActive) miniFg.copy(alpha = 0.88f) else scheme.primary,
                                trackColor = Color.Transparent,
                            )
                        }
                    }
                }

                // Live Floating Bottom Navigation Pill Preview
                val previewNavMetrics = remember(bottomBarTabCount) { pillNavMetricsForTabCount(bottomBarTabCount) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(44.dp),
                    shape = CircleShape,
                    color = if (bottomArtworkActive) Color.Transparent else bottomBg,
                    contentColor = bottomSub,
                    border = previewBottomBorder,
                    tonalElevation = if (bottomArtworkActive) 0.dp else 3.dp,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (bottomArtworkActive) {
                            MiniPlayerArtworkBackground(
                                palette = samplePalette,
                                baseContainer = baseChrome.container,
                                intensity = artworkIntensityPercent.coerceIn(0, 100) / 100f,
                                animate = animateArtwork,
                                effect = barEffect,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(previewNavMetrics.selectedWeight)
                                    .fillMaxHeight(),
                                shape = CircleShape,
                                color = pillBg,
                                contentColor = pillFg,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = strings.tabHome,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pillFg,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                }
                            }
                            repeat((bottomBarTabCount - 1).coerceAtLeast(1)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(bottomSub.copy(alpha = 0.7f)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun miniPlayerButtonIcon(button: MiniPlayerButton): ImageVector = when (button) {
    MiniPlayerButton.PREVIOUS -> Icons.Rounded.SkipPrevious
    MiniPlayerButton.PLAY_PAUSE -> Icons.Rounded.PlayArrow
    MiniPlayerButton.NEXT -> Icons.Rounded.SkipNext
    MiniPlayerButton.FAVORITE -> Icons.Rounded.Favorite
    MiniPlayerButton.SHUFFLE -> Icons.Rounded.Shuffle
    MiniPlayerButton.REPEAT -> Icons.Rounded.Repeat
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiniPlayerButtonsConfigurator(
    buttons: List<MiniPlayerButton>,
    onChange: (List<MiniPlayerButton>) -> Unit,
) {
    val strings = LocalStrings.current
    val availableToAdd = remember(buttons) {
        MiniPlayerButton.entries.filter { it !in buttons }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.miniPlayerButtonsTitle} (${buttons.size}/$MAX_MINI_PLAYER_BUTTONS)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = strings.miniPlayerButtonsSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (buttons != DEFAULT_MINI_PLAYER_BUTTONS) {
                TextButton(
                    onClick = { onChange(DEFAULT_MINI_PLAYER_BUTTONS) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(strings.miniPlayerButtonsReset, maxLines = 1, softWrap = false)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            buttons.forEachIndexed { index, btn ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(14.dp),
                        )
                        Icon(
                            imageVector = miniPlayerButtonIcon(btn),
                            contentDescription = null,
                            tint = if (btn == MiniPlayerButton.FAVORITE) FavoriteHeartColor else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.miniPlayerButtonLabel(btn),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    val mutable = buttons.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    onChange(mutable)
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = strings.moveLeftLabel,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (index < buttons.lastIndex) {
                                    val mutable = buttons.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index + 1, moved)
                                    onChange(mutable)
                                }
                            },
                            enabled = index < buttons.lastIndex,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = strings.moveRightLabel,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                if (buttons.size > 1) {
                                    onChange(buttons.filterIndexed { i, _ -> i != index })
                                }
                            },
                            enabled = buttons.size > 1,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = strings.delete,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (availableToAdd.isNotEmpty()) {
            val canAddMore = buttons.size < MAX_MINI_PLAYER_BUTTONS
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.miniPlayerButtonsAddLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    availableToAdd.forEach { candidate ->
                        AssistChip(
                            onClick = {
                                if (canAddMore) onChange(buttons + candidate)
                            },
                            enabled = canAddMore,
                            label = { Text(strings.miniPlayerButtonLabel(candidate)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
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
    val strings = LocalStrings.current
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
                        val label = strings.audioQualityLabel(quality)
                        Text(
                            if (isBest) "$label · ${strings.bestTag}" else label,
                            maxLines = 1,
                        )
                    },
                )
            }
        }
        Text(
            text = if (selected.wantsLossless && transcodesLossless) {
                "${strings.audioQualityDetail(selected)} · ${strings.qualityTranscodedOnDevice} → $transcodeOutput"
            } else {
                strings.audioQualityDetail(selected)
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
private fun AdaptiveSoundControls(sound: AdaptiveSound, update: (AdaptiveSound) -> Unit) {
    val strings = LocalStrings.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    Text(strings.detailRestorationTitle, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EnhancementMode.entries.forEach { mode ->
            FilterChip(
                selected = mode == sound.mode,
                onClick = { update(sound.copy(mode = mode)) },
                label = { Text(strings.modeLabel(mode)) },
                leadingIcon = if (mode == sound.mode) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
            )
        }
    }
    Text(
        strings.modeDescription(sound.mode),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (sound.mode == EnhancementMode.OFF) return
    SoundBoostSlider(strings.intensity, sound.intensity, { update(sound.copy(intensity = it)) }, steps = 19)
    SettingsSwitchRow(strings.preserveVolume, strings.preserveVolumeHint, sound.preserveVolume) {
        update(sound.copy(preserveVolume = it))
    }
    SettingsSwitchRow(strings.reduceNoise, strings.reduceNoiseHint, sound.reduceNoise) {
        update(sound.copy(reduceNoise = it))
    }
    TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) strings.hide else strings.advancedSound)
    }
    if (expanded) {
        if (sound.mode.full) {
            SoundBoostSlider(strings.fullness, sound.fullness, { update(sound.copy(fullness = it)) })
            SoundBoostSlider(strings.stereoWidth, sound.width, { update(sound.copy(width = it)) })
            SoundBoostSlider(strings.vocalPresence, sound.presence, { update(sound.copy(presence = it)) })
        }
        SoundBoostSlider(strings.detailLevel, sound.detail, { update(sound.copy(detail = it)) })
        if (sound.reduceNoise) {
            SoundBoostSlider(strings.noiseLevel, sound.noiseReduction, { update(sound.copy(noiseReduction = it)) })
        }
        TextButton(onClick = {
            update(DEFAULT_ADAPTIVE_SOUND)
        }) { Text(strings.resetSound) }
    }
}

@Composable
private fun SoundEnhancementBlock(
    settings: SoundEnhancementSettings,
    onChange: (SoundEnhancementSettings) -> Unit,
) {
    val strings = LocalStrings.current
    val resetComparison = androidx.compose.runtime.rememberUpdatedState {
        if (settings.compareDry) onChange(settings.copy(compareDry = false))
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SoundMethodTabs(settings) { useAurora ->
            onChange(settings.selectAurora(useAurora))
        }
        if (settings.hasActiveProcessing) {
            val activeCompare = settings.compareDry
            Surface(
                onClick = { onChange(settings.copy(compareDry = !activeCompare)) },
                shape = RoundedCornerShape(16.dp),
                color = if (activeCompare) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = if (activeCompare) null else BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (activeCompare) Icons.Rounded.Check else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = if (activeCompare) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = strings.compareDry,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (activeCompare) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = strings.compareDryHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activeCompare) {
                                MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (activeCompare) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondary,
                        ) {
                            Text(
                                text = strings.compareDryActive,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { resetComparison.value() }
            }
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).padding(top = 2.dp),
                )
                Text(
                    text = strings.soundEnhancementNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (settings.aurora.enabled) {
            AuroraControls(settings.aurora) {
                onChange(settings.copy(aurora = it, compareDry = false))
            }
        } else {
            ClassicControls(settings) { onChange(it.copy(compareDry = false)) }
        }
    }
}

@Composable
private fun ClassicControls(settings: SoundEnhancementSettings, onChange: (SoundEnhancementSettings) -> Unit) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AdaptiveSoundControls(settings.adaptive) {
            onChange(settings.copy(adaptive = it, compareDry = false))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        SettingsSwitchRow(
            title = strings.soundEqualizerTitle,
            subtitle = strings.soundEnhancementSubtitle,
            checked = settings.enabled,
            onCheckedChange = { onChange(settings.copy(enabled = it, compareDry = false)) },
        )
        if (settings.enabled) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                SoundEnhancementPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = settings.preset == preset,
                        onClick = { onChange(settings.copy(preset = preset, compareDry = false)) },
                        label = { Text(strings.soundPresetLabel(preset)) },
                        leadingIcon = if (settings.preset == preset) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                    )
                }
            }
            Text(
                text = strings.soundPresetDescription(settings.preset),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = strings.soundEnhancementExtraHint(settings.preset),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SoundBoostSlider(strings.effectStrength, settings.strengthPercent, {
                onChange(settings.copy(strengthPercent = it))
            })
            if (settings.preset == SoundEnhancementPreset.OLD_RECORDINGS) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    FilterChip(
                        selected = settings.rumbleCut,
                        onClick = { onChange(settings.copy(rumbleCut = !settings.rumbleCut)) },
                        label = { Text(strings.rumbleCut) },
                        leadingIcon = if (settings.rumbleCut) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                    FilterChip(
                        selected = settings.airLift,
                        onClick = { onChange(settings.copy(airLift = !settings.airLift)) },
                        label = { Text(strings.airLift) },
                        leadingIcon = if (settings.airLift) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                    FilterChip(
                        selected = settings.hissReduction,
                        onClick = { onChange(settings.copy(hissReduction = !settings.hissReduction)) },
                        label = { Text(strings.hissReduction) },
                        leadingIcon = if (settings.hissReduction) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                }
            }
            SoundBoostSlider(
                label = strings.soundBassBoostLabel,
                percent = settings.bassBoostPercent,
                onPercentChange = { onChange(settings.copy(bassBoostPercent = it)) },
                signed = true,
            )
            SoundBoostSlider(
                label = strings.soundClarityBoostLabel,
                percent = settings.clarityPercent,
                onPercentChange = { onChange(settings.copy(clarityPercent = it)) },
                signed = true,
            )
        }
    }
}

@Composable
private fun SoundBoostSlider(
    label: String,
    percent: Int,
    onPercentChange: (Int) -> Unit,
    signed: Boolean = false,
    steps: Int = if (signed) 19 else 9,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = percent.toFloat(),
            onValueChange = {
                val rounded = it.roundToInt()
                if (rounded != percent) onPercentChange(rounded)
            },
            valueRange = if (signed) -100f..100f else 0f..100f,
            steps = steps,
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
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
    val strings = LocalStrings.current
    val normalized = subscriptionType.lowercase()
    val hasKnownStatus = normalized.isNotBlank()
    val active = normalized == "active"
    val inactive = normalized == "inactive"
    val label = when {
        hasKnownStatus -> strings.subscriptionLabel(normalized)
        checking -> strings.subChecking
        failed -> strings.subUnavailable
        else -> strings.subNotReported
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            strings.subscription,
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
                    Text(strings.retry)
                }
            }
        }
    }
}

@Composable
private fun ProgressStylePreview(
    style: PlayerProgressBarStyle,
    passedEffect: ProgressBarPassedEffect = ProgressBarPassedEffect.NONE,
) {
    val scheme = MaterialTheme.colorScheme
    val activeColor = scheme.primary
    val trackColor = scheme.surfaceVariant
    val previewPassedColors = remember(scheme) {
        resolvePassedEffectColors(
            palette = null,
            onDarkSurface = false,
            primary = scheme.primary,
            secondary = scheme.secondary,
            tertiary = scheme.tertiary,
        )
    }
    if (style == PlayerProgressBarStyle.SLIDER) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Slider(
                value = 0.42f,
                onValueChange = {},
                enabled = false,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    disabledThumbColor = activeColor,
                    disabledActiveTrackColor = activeColor,
                    disabledInactiveTrackColor = trackColor,
                    disabledActiveTickColor = activeColor,
                    disabledInactiveTickColor = trackColor,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (passedEffect != ProgressBarPassedEffect.NONE) {
                PassedProgressEffectOverlay(
                    effect = passedEffect,
                    style = PlayerProgressBarStyle.SLIDER,
                    progress = { 0.42f },
                    isPlaying = true,
                    baseColor = activeColor,
                    passedColors = previewPassedColors,
                    onDarkSurface = false,
                    modifier = Modifier.fillMaxWidth().height(28.dp),
                )
            }
        }
    } else {
        ProgressBarVisual(
            style = style,
            fraction = 0.42f,
            isPlaying = true,
            activeColor = activeColor,
            trackColor = trackColor,
            passedEffect = passedEffect,
            passedColors = previewPassedColors,
            onDarkSurface = false,
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        )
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
