package com.sonora.music.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.BuildConfig
import com.sonora.music.auth.SessionStore
import com.sonora.music.core.AppPrefs
import com.sonora.music.core.AudioQuality
import com.sonora.music.core.ThemeMode
import com.sonora.music.core.formatBytes
import com.sonora.music.data.MusicRepository
import com.sonora.music.playback.AppleHlsResolver
import com.sonora.music.update.UpdateChecker
import com.sonora.music.update.UpdateState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: AppPrefs,
    sessionStore: SessionStore,
    repo: MusicRepository,
    updater: UpdateChecker,
    onSignIn: () -> Unit,
) {
    val context = LocalContext.current
    val settings by prefs.settings.collectAsStateWithLifecycle()
    val session by sessionStore.session.collectAsStateWithLifecycle()
    val updateState by updater.state.collectAsStateWithLifecycle()
    val alacSupported = remember { AppleHlsResolver.hasDeviceAlacDecoder() }
    val bottomOverlayPadding = LocalBottomOverlayPadding.current
    val activeStorefront = settings.preferredStorefront.takeIf { it.isNotBlank() }
        ?: session?.storefront?.takeIf { it.isNotBlank() }
        ?: "us"
    var confirmSignOut by remember { mutableStateOf(false) }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out of Apple Music?") },
            text = { Text("This removes the saved web session and scraped developer token from this device. Downloads and preferences stay.") },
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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { TopAppBar(title = { Text("Settings", fontWeight = FontWeight.SemiBold) }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomOverlayPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsCard(icon = Icons.Rounded.AccountCircle, title = "Apple Music account") {
                    val currentSession = session
                    if (currentSession == null) {
                        Text(
                            "Not signed in. Sign in with Apple's web page to stream full tracks, see your library and download music.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onSignIn) { Text("Sign in with Apple ID") }
                    } else {
                        Text("Signed in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        InfoLine("Storefront", "${storefrontName(currentSession.storefront)} (${currentSession.storefront.uppercase()})")
                        InfoLine("Subscription", subscriptionLabel(currentSession.subscriptionType))
                        InfoLine(
                            "Catalog playback",
                            if (currentSession.canPlayCatalog) "Full tracks available" else "Not available — preview clips only",
                        )
                        InfoLine(
                            "Session",
                            "media-user-token saved on ${java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(currentSession.savedAt))}",
                        )
                        OutlinedButton(onClick = { confirmSignOut = true }) { Text("Sign out") }
                    }
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.GraphicEq, title = "Audio quality") {
                    Text("Streaming quality", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        AudioQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = settings.streamingQuality == quality,
                                onClick = { prefs.setStreamingQuality(quality) },
                                label = { Text(quality.label) },
                            )
                        }
                    }
                    Text(
                        settings.streamingQuality.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Text("Download quality", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        AudioQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = settings.downloadQuality == quality,
                                onClick = { prefs.setDownloadQuality(quality) },
                                label = { Text(quality.label) },
                            )
                        }
                    }
                    Text(
                        settings.downloadQuality.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Text(
                        text = if (alacSupported) {
                            "Device ALAC decoder detected. Lossless streams are used whenever Apple provides a Widevine-keyed ALAC variant; otherwise Sonora falls back to AAC 256 kbps."
                        } else {
                            "This device does not expose a native ALAC decoder. Lossless selections will automatically fall back to the highest Widevine AAC stream (256 kbps)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.Palette, title = "Appearance") {
                    Text("Theme", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { prefs.setThemeMode(mode) },
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> "System"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.DARK -> "Dark"
                                        },
                                    )
                                },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dynamic color", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Use Material You colors from your wallpaper"
                                else "Requires Android 12 or newer — using Sonora's standard theme",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            onCheckedChange = { prefs.setDynamicColor(it) },
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        )
                    }
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.Language, title = "Storefront") {
                    Text(
                        "Used for Apple Music charts, search and catalog pages. Active: ${storefrontName(activeStorefront)} (${activeStorefront.uppercase()}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        STOREFRONTS.forEach { (code, name) ->
                            FilterChip(
                                selected = activeStorefront.equals(code, ignoreCase = true),
                                onClick = { repo.setStorefront(code) },
                                label = { Text(code.uppercase()) },
                            )
                        }
                    }
                    Text(
                        "Tap a country code. If you have no preference saved, Sonora uses your Apple ID's storefront after sign-in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.SystemUpdate, title = "Updates") {
                    InfoLine("Installed version", "${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
                    if (updater.isConfigured) {
                        InfoLine("GitHub repository", updater.githubRepo)
                    }
                    when (val state = updateState) {
                        UpdateState.Idle -> {
                            Text(
                                "Check GitHub Releases for newer versions of Sonora.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { updater.checkForUpdates(manual = true) }) {
                                Text("Check for updates")
                            }
                        }
                        UpdateState.Checking -> {
                            InlineLoading(label = "Checking GitHub Releases…")
                        }
                        is UpdateState.UpToDate -> {
                            Text(
                                "You are up to date (v${state.currentVersion}).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OutlinedButton(onClick = { updater.checkForUpdates(manual = true) }) {
                                Text("Check again")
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
                                "Downloaded ${state.release.tagName}. Tap below to install.",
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
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { updater.checkForUpdates(manual = true) }) {
                                    Text("Retry")
                                }
                                updater.releasesPageUrl?.let { url ->
                                    OutlinedButton(onClick = {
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
                }
            }

            item {
                SettingsCard(icon = Icons.Rounded.Info, title = "About Sonora") {
                    Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "A native Material 3 Expressive player for Apple Music. Sign-in happens entirely on Apple's website; Sonora stores only the resulting web session, encrypted with Android Keystore.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Full-track streaming and downloads use Apple's Widevine HLS pipeline and require an active Apple Music subscription. Not affiliated with or endorsed by Apple Inc.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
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
