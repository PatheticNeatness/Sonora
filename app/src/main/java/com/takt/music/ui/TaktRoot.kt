package com.takt.music.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import java.util.Locale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.takt.music.TaktApp
import com.takt.music.core.Album
import com.takt.music.core.Artist
import com.takt.music.core.ChromeBarEffect
import com.takt.music.core.ChromeBarTintMode
import com.takt.music.core.MiniPlayerButton
import com.takt.music.core.Playlist
import com.takt.music.core.ProgressBarPassedEffect
import com.takt.music.core.Track
import com.takt.music.core.artworkAt
import com.takt.music.core.formatBytes
import com.takt.music.download.DownloadRepository
import com.takt.music.playback.PlaybackCoordinator
import com.takt.music.playback.PlaybackOrigin
import com.takt.music.update.UpdateState
import com.takt.music.update.AppReleaseInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface Route {
    data object Tabs : Route
    data class PlaylistRoute(val playlist: Playlist, val focusTrackKey: String? = null) : Route
    data class AlbumRoute(
        val album: Album,
        val focusTrackKey: String? = null,
        val previousRoute: Route? = null,
    ) : Route
    data class ArtistRoute(
        val id: String,
        val name: String,
        val previousRoute: Route? = null,
    ) : Route
    data class ChartsRoute(val type: String, val focusTrackKey: String? = null) : Route
    data class DownloadsRoute(val focusTrackKey: String? = null, val returnToSettings: Boolean = false) : Route
    data class HistoryRoute(val focusTrackKey: String? = null, val returnToSettings: Boolean = false) : Route
}

private enum class BottomTab { HOME, SEARCH, LIBRARY, DOWNLOADS, HISTORY }

private data class TabSpec(val label: String, val icon: ImageVector)

internal data class PillNavMetrics(
    val barHeightDp: Int,
    val outerPaddingDp: Int,
    val activePillHeightDp: Int,
    val maxBarWidthDp: Int,
    val selectedWeight: Float,
)

internal fun pillNavMetricsForTabCount(tabCount: Int): PillNavMetrics {
    val clamped = tabCount.coerceIn(2, 5)
    return when {
        clamped >= 5 -> PillNavMetrics(
            barHeightDp = 64,
            outerPaddingDp = 6,
            activePillHeightDp = 52,
            maxBarWidthDp = 380,
            selectedWeight = 2.65f,
        )
        clamped == 4 -> PillNavMetrics(
            barHeightDp = 64,
            outerPaddingDp = 6,
            activePillHeightDp = 52,
            maxBarWidthDp = 348,
            selectedWeight = 2.20f,
        )
        else -> PillNavMetrics(
            barHeightDp = 64,
            outerPaddingDp = 6,
            activePillHeightDp = 52,
            maxBarWidthDp = 296,
            selectedWeight = 1.95f,
        )
    }
}

/**
 * Floating capsule navigator with concentric outer/inner pill geometry and equal slot rhythm:
 * the active destination expands smoothly into a labeled pill while the remaining tabs stay
 * evenly distributed across symmetric icon slots.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TaktPillNav(
    tabs: List<TabSpec>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tintMode: ChromeBarTintMode = ChromeBarTintMode.DEFAULT,
    artworkUrl: String? = null,
    artworkBackground: Boolean = false,
    artworkIntensityPercent: Int = 75,
    animateArtworkBackground: Boolean = true,
    barEffect: ChromeBarEffect = ChromeBarEffect.FLUID,
    outlineEnabled: Boolean = false,
    outlineIntensityPercent: Int = 40,
) {
    val scheme = MaterialTheme.colorScheme
    val baseChromeColors = LocalChromeBarColors.current ?: ChromeBarColors(
        container = scheme.surfaceContainerHigh,
        content = scheme.onSurface,
        secondaryContent = scheme.onSurfaceVariant,
        border = null,
    )
    val useArtworkTint = artworkBackground && !artworkUrl.isNullOrBlank() && artworkIntensityPercent > 0
    val isTranslucent = useArtworkTint && barEffect.isTranslucent
    val palette = if (useArtworkTint) rememberArtworkPalette(artworkUrl) else ArtworkColorPalette.Default
    val effectiveColors = remember(baseChromeColors, palette, useArtworkTint, artworkIntensityPercent, barEffect) {
        miniPlayerArtworkColors(baseChromeColors, palette, useArtworkTint, artworkIntensityPercent, barEffect)
    }
    val (selectedBg, selectedFg) = remember(scheme, baseChromeColors.container, palette, useArtworkTint, artworkIntensityPercent, barEffect) {
        bottomBarActivePillColors(
            scheme = scheme,
            baseContainer = baseChromeColors.container,
            palette = palette,
            artworkActive = useArtworkTint,
            intensityPercent = artworkIntensityPercent,
            effect = barEffect,
        )
    }
    val outlineSpec = remember(outlineEnabled, outlineIntensityPercent, tintMode, scheme, palette, useArtworkTint, isTranslucent) {
        miniPlayerOutlineBorder(
            enabled = outlineEnabled,
            intensityPercent = outlineIntensityPercent,
            tintMode = tintMode,
            scheme = scheme,
            palette = palette,
            artworkActive = useArtworkTint,
        ) ?: if (isTranslucent) {
            1.0f to Color.White.copy(alpha = 0.22f)
        } else null
    }
    val unselectedColor by animateColorAsState(effectiveColors.secondaryContent, tween(280), label = "pillUnselectedFg")
    val pillBorder = outlineSpec?.let { (widthDp, borderColor) -> BorderStroke(widthDp.dp, borderColor) }
    val metrics = remember(tabs.size) { pillNavMetricsForTabCount(tabs.size) }
    val compact = tabs.size >= 5
    Surface(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = metrics.maxBarWidthDp.dp)
            .fillMaxWidth()
            .height(metrics.barHeightDp.dp),
        shape = CircleShape,
        color = if (useArtworkTint) Color.Transparent else effectiveColors.container,
        contentColor = unselectedColor,
        border = pillBorder,
        shadowElevation = if (isTranslucent) 0.dp else 8.dp,
        tonalElevation = if (useArtworkTint) 0.dp else 3.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (useArtworkTint) {
                MiniPlayerArtworkBackground(
                    palette = palette,
                    baseContainer = baseChromeColors.container,
                    intensity = artworkIntensityPercent.coerceIn(0, 100) / 100f,
                    animate = animateArtworkBackground,
                    effect = barEffect,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(metrics.outerPaddingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, spec ->
                    val isSelected = index == selectedIndex
                    val slotWeight by animateFloatAsState(
                        targetValue = if (isSelected) metrics.selectedWeight else 1f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f),
                        label = "pillNavSlotWeight",
                    )
                    PillNavButton(
                        spec = spec,
                        selected = isSelected,
                        compact = compact,
                        selectedBgColor = selectedBg,
                        selectedFgColor = selectedFg,
                        unselectedContentColor = unselectedColor,
                        onClick = { onSelect(index) },
                        modifier = Modifier
                            .weight(slotWeight)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PillNavButton(
    spec: TabSpec,
    selected: Boolean,
    compact: Boolean = false,
    selectedBgColor: Color = MaterialTheme.colorScheme.primary,
    selectedFgColor: Color = MaterialTheme.colorScheme.onPrimary,
    unselectedContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<IntSize>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    val bg by animateColorAsState(
        if (selected) selectedBgColor else Color.Transparent,
        animationSpec = effects,
        label = "pillNavBg",
    )
    val fg by animateColorAsState(
        if (selected) selectedFgColor else unselectedContentColor,
        animationSpec = effects,
        label = "pillNavFg",
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        modifier = modifier.semantics {
            role = Role.Tab
            this.selected = selected
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (selected) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                spec.icon,
                contentDescription = spec.label,
                modifier = Modifier.size(if (compact) 22.dp else 24.dp),
            )
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(spatial) + fadeIn(tween(170, delayMillis = 35)),
                exit = shrinkHorizontally(spatial) + fadeOut(tween(85)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(if (compact) 6.dp else 7.dp))
                    Text(
                        text = spec.label,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * A full-screen layer that consumes taps on blank space so nothing leaks to the layers
 * underneath. While covered it is also hidden from accessibility traversal.
 */
@Composable
private fun ScreenLayer(
    covered: Boolean = false,
    interactive: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
            .then(if (interactive) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier),
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TaktRoot() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as TaktApp).container }
    val settings by container.prefs.settings.collectAsStateWithLifecycle()
    val session by container.sessionStore.session.collectAsStateWithLifecycle()
    val currentSong by container.playback.currentSong.collectAsStateWithLifecycle()
    val hasNowPlaying = currentSong != null
    val updateState by container.updater.state.collectAsStateWithLifecycle()

    // As soon as a song starts playing, prefetch its high-resolution 1200x1200 artwork into
    // Coil's persistent filesDir/image_cache so the fullscreen player displays crisp artwork
    // immediately and keeps it cached.
    LaunchedEffect(currentSong?.track) {
        val track = currentSong?.track ?: return@LaunchedEffect
        val preferredUrl = container.downloads.readyFor(track)?.displayArtworkUrl ?: track.artworkUrl
        val hiResUrl = artworkAt(preferredUrl, DownloadRepository.OFFLINE_ARTWORK_SIZE) ?: return@LaunchedEffect
        if (hiResUrl.startsWith("file:", ignoreCase = true) || hiResUrl.startsWith("content:", ignoreCase = true)) {
            return@LaunchedEffect
        }
        val request = ImageRequest.Builder(context)
            .data(hiResUrl)
            .size(DownloadRepository.OFFLINE_ARTWORK_SIZE, DownloadRepository.OFFLINE_ARTWORK_SIZE)
            .build()
        SingletonImageLoader.get(context).enqueue(request)
    }

    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableStateOf(BottomTab.HOME) }
    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var showSettings by remember { mutableStateOf(false) }
    var showLogin by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var nowPlayingPresentation by remember { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current
    val openNowPlaying: () -> Unit = {
        if (container.playback.state.value.nowPlaying != null) {
            focusManager.clearFocus()
            nowPlayingPresentation++
            showNowPlaying = true
        }
    }
    var dismissedUpdateTag by rememberSaveable { mutableStateOf<String?>(null) }
    var libraryFocusRequest by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var downloadsFocusTrackKey by remember { mutableStateOf<String?>(null) }
    var historyFocusTrackKey by remember { mutableStateOf<String?>(null) }
    var libraryRevision by remember { mutableIntStateOf(0) }
    val backupRestoreVersion by container.backup.restoreVersion.collectAsStateWithLifecycle()
    LaunchedEffect(backupRestoreVersion) {
        if (backupRestoreVersion > 0) libraryRevision++
    }

    // The floating bottom chrome hides once scrolling passes a small drag threshold and slides
    // back smoothly after scrolling settles — without cancelling/launching coroutines on every 1px frame.
    val chromeVisible = remember { mutableStateOf(true) }
    val chromeRevealJob = remember { mutableStateOf<Job?>(null) }
    val chromeScrollConnection = remember(scope) {
        object : NestedScrollConnection {
            private var accumulatedDy = 0f
            private var lastScrollAt = 0L
            private var pendingDelayMs = 90L

            private fun ensureRevealWatcher(delayMs: Long, resetTimestamp: Boolean = true) {
                if (resetTimestamp) {
                    lastScrollAt = android.os.SystemClock.uptimeMillis()
                }
                pendingDelayMs = delayMs
                if (chromeRevealJob.value?.isActive == true) return
                chromeRevealJob.value = scope.launch {
                    while (true) {
                        val elapsed = android.os.SystemClock.uptimeMillis() - lastScrollAt
                        val remaining = pendingDelayMs - elapsed
                        if (remaining <= 0L) break
                        delay(remaining)
                    }
                    accumulatedDy = 0f
                    chromeVisible.value = true
                }
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val dy = kotlin.math.abs(consumed.y)
                if (dy < 0.5f) return Offset.Zero
                if (!chromeVisible.value) {
                    ensureRevealWatcher(90L)
                    return Offset.Zero
                }
                accumulatedDy += dy
                val threshold = if (source == NestedScrollSource.SideEffect) 24f else 18f
                if (accumulatedDy >= threshold) {
                    accumulatedDy = 0f
                    chromeVisible.value = false
                    ensureRevealWatcher(90L)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                accumulatedDy = 0f
                if (!chromeVisible.value) {
                    ensureRevealWatcher(35L, resetTimestamp = false)
                }
                return Velocity.Zero
            }
        }
    }
    LaunchedEffect(selectedTab, route) {
        chromeRevealJob.value?.cancel()
        chromeVisible.value = true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(Unit) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val activeStorefront = settings.preferredStorefront.takeIf { it.isNotBlank() }
        ?: session?.storefront?.takeIf { it.isNotBlank() }
        ?: "us"
    val configuration = LocalConfiguration.current
    val activeLocale = remember(configuration) { configuration.locales[0] ?: Locale.getDefault() }
    val strings = remember(settings.language, activeLocale) { stringsFor(settings.language, activeLocale) }

    val updater = container.updater
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, settings.checkUpdatesOnStartup) {
        if (!settings.checkUpdatesOnStartup) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            updater.checkForUpdates(manual = false)
        }
    }
    LaunchedEffect(lifecycle, strings) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            container.downloads.licenseReports.collect { report ->
                val summary = strings.licenseCheckResult(report.requested, report.failed)
                AppNoticeBus.show(summary, long = true)
            }
        }
    }
    var pendingTag by rememberSaveable { mutableStateOf<String?>(null) }
    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val requested = pendingTag
        pendingTag = null
        val release = (updater.state.value as? UpdateState.Available)?.release
        if (release != null && release.tagName == requested && context.packageManager.canRequestPackageInstalls()) {
            updater.installUpdate(release)
        }
    }
    val startUpdate: (AppReleaseInfo) -> Unit = { release ->
        if (context.packageManager.canRequestPackageInstalls()) {
            updater.installUpdate(release)
        } else if (pendingTag == null) {
            pendingTag = release.tagName
            try {
                installPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            } catch (_: Exception) {
                pendingTag = null
                updater.installLaunchFailed()
            }
        }
    }
    LaunchedEffect(updateState, lifecycle) {
        val installing = updateState as? UpdateState.Installing
        if (installing?.confirmation != null) {
            lifecycle.withResumed {
                updater.takeConfirmation(installing)?.let { intent ->
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        updater.installLaunchFailed()
                    }
                }
            }
        } else if (updateState is UpdateState.Error && !showSettings) {
            AppNoticeBus.show((updateState as UpdateState.Error).message, long = true)
        }
    }

    TaktTheme(settings) {
        val initialScanComplete by container.downloads.initialScanComplete.collectAsStateWithLifecycle()
        if (!initialScanComplete) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AppLoading()
                }
            }
            return@TaktTheme
        }
        val licenses by container.downloads.licenseProgress.collectAsStateWithLifecycle()
        CompositionLocalProvider(LocalStrings provides strings, LocalLicenseProgress provides licenses) {
        val nowPlayingOpen = showNowPlaying && hasNowPlaying
        LaunchedEffect(nowPlayingOpen) {
            if (!nowPlayingOpen) {
                chromeRevealJob.value?.cancel()
                chromeVisible.value = true
            }
        }
        val closeRoute: () -> Unit = {
            when (val current = route) {
                is Route.AlbumRoute -> route = current.previousRoute ?: Route.Tabs
                is Route.ArtistRoute -> route = current.previousRoute ?: Route.Tabs
                is Route.DownloadsRoute -> {
                    route = Route.Tabs
                    if (current.returnToSettings) showSettings = true
                }
                is Route.HistoryRoute -> {
                    route = Route.Tabs
                    if (current.returnToSettings) showSettings = true
                }
                else -> route = Route.Tabs
            }
        }
        BackHandler(enabled = showLogin) { showLogin = false }
        BackHandler(enabled = nowPlayingOpen && !showLogin) { showNowPlaying = false }
        BackHandler(enabled = showSettings && !nowPlayingOpen && !showLogin) { showSettings = false }
        BackHandler(enabled = route != Route.Tabs && !showSettings && !nowPlayingOpen && !showLogin) { closeRoute() }

        // Layer tabs, detail, Settings, Now Playing and sign-in instead of replacing them, so the
        // Home/Search scroll position, search results and loaded detail pages survive navigation.
        val visibleTabEntries = buildList {
            add(BottomTab.HOME to TabSpec(strings.tabHome, Icons.Rounded.Home))
            add(BottomTab.SEARCH to TabSpec(strings.tabSearch, Icons.Rounded.Search))
            add(BottomTab.LIBRARY to TabSpec(strings.tabLibrary, Icons.Rounded.LibraryMusic))
            if (settings.showDownloadsInBottomBar) {
                add(BottomTab.DOWNLOADS to TabSpec(strings.tabDownloads, Icons.Rounded.Download))
            }
            if (settings.showHistoryInBottomBar) {
                add(BottomTab.HISTORY to TabSpec(strings.tabHistory, Icons.Rounded.History))
            }
        }
        val tabs = visibleTabEntries.map { it.second }
        LaunchedEffect(settings.showDownloadsInBottomBar, settings.showHistoryInBottomBar) {
            if (selectedTab == BottomTab.DOWNLOADS && !settings.showDownloadsInBottomBar) {
                selectedTab = BottomTab.HOME
            } else if (selectedTab == BottomTab.HISTORY && !settings.showHistoryInBottomBar) {
                selectedTab = BottomTab.HOME
            }
        }
        val activeTab = selectedTab.takeIf { current -> visibleTabEntries.any { it.first == current } } ?: BottomTab.HOME
        val selectedTabIndex = visibleTabEntries.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottomOverlayClearance = navBarBottom + if (hasNowPlaying) 172.dp else 96.dp

        val chromeSurfaceStyle = remember(
            settings.chromeBarTintMode,
            currentSong?.track?.artworkUrl,
            settings.miniPlayerArtworkIntensityPercent,
            settings.miniPlayerAnimateBackground,
            settings.chromeBarEffect,
            settings.miniPlayerOutlineEnabled,
            settings.bottomBarOutlineEnabled,
            settings.miniPlayerOutlineIntensityPercent,
        ) {
            ChromeSurfaceStyle(
                tintMode = settings.chromeBarTintMode,
                artworkUrl = currentSong?.track?.artworkUrl,
                artworkBackground = settings.chromeBarTintMode == ChromeBarTintMode.ARTWORK,
                artworkIntensityPercent = settings.miniPlayerArtworkIntensityPercent,
                animateArtworkBackground = settings.miniPlayerAnimateBackground,
                barEffect = settings.chromeBarEffect,
                outlineEnabled = settings.miniPlayerOutlineEnabled || settings.bottomBarOutlineEnabled,
                outlineIntensityPercent = settings.miniPlayerOutlineIntensityPercent,
            )
        }

        Box(modifier = Modifier.fillMaxSize().nestedScroll(chromeScrollConnection)) {
            CompositionLocalProvider(
                LocalBottomOverlayPadding provides bottomOverlayClearance,
                LocalShowDownloadQuality provides settings.showDownloadQualityBadge,
                LocalChromeSurfaceStyle provides chromeSurfaceStyle,
            ) {
                val tabsCovered = route != Route.Tabs || showSettings || nowPlayingOpen || showLogin
                val pushOverlayOpen = route != Route.Tabs || showSettings
                // Match the bottom-tab cross transition whenever any detail screen or Settings opens/closes:
                // the underlying tabs slide/fade slightly left while the overlay enters from the right.
                val tabsShift = animateFloatAsState(
                    targetValue = if (pushOverlayOpen) 1f else 0f,
                    animationSpec = tween(if (pushOverlayOpen) 160 else 190),
                    label = "Tabs overlay shift",
                )
                val tabsAlpha = animateFloatAsState(
                    targetValue = if (pushOverlayOpen) 0f else 1f,
                    animationSpec = tween(if (pushOverlayOpen) 130 else 170),
                    label = "Tabs overlay fade",
                )
                ScreenLayer(covered = tabsCovered) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        AnimatedContent(
                            targetState = activeTab,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    // Outgoing tabs use /20, incoming tabs use /18, like tab switches.
                                    translationX = -size.width * tabsShift.value / if (pushOverlayOpen) 20f else 18f
                                    alpha = tabsAlpha.value
                                },
                            transitionSpec = {
                                if (targetState == initialState) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                    (slideInHorizontally(tween(190)) { direction * it / 18 } +
                                        fadeIn(tween(170))) togetherWith
                                        (slideOutHorizontally(tween(160)) { -direction * it / 20 } +
                                            fadeOut(tween(130)))
                                }
                            },
                            label = "Bottom tabs",
                        ) { currentTab ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                when (currentTab) {
                                    BottomTab.HOME -> HomeScreen(
                                        repo = container.repo,
                                        playback = container.playback,
                                        downloads = container.downloads,
                                        session = session,
                                        storefront = activeStorefront,
                                        onSignIn = { showLogin = true },
                                        onOpenSettings = { showSettings = true },
                                        onOpenPlaylist = { route = Route.PlaylistRoute(it) },
                                        onOpenAlbum = { route = Route.AlbumRoute(it) },
                                        onOpenArtist = { route = Route.ArtistRoute(it.id, it.name) },
                                        onOpenCharts = { route = Route.ChartsRoute(it) },
                                    )
                                    BottomTab.SEARCH -> SearchScreen(
                                        repo = container.repo,
                                        playback = container.playback,
                                        downloads = container.downloads,
                                        prefs = container.prefs,
                                        signedIn = session != null,
                                        onSignIn = { showLogin = true },
                                        onOpenPlaylist = { route = Route.PlaylistRoute(it) },
                                        onOpenAlbum = { route = Route.AlbumRoute(it) },
                                        onOpenArtist = { route = Route.ArtistRoute(it.id, it.name) },
                                    )
                                    BottomTab.LIBRARY -> LibraryScreen(
                                        repo = container.repo,
                                        sync = container.sync,
                                        playback = container.playback,
                                        downloads = container.downloads,
                                        prefs = container.prefs,
                                        session = session,
                                        storefront = activeStorefront,
                                        revision = libraryRevision,
                                        focusRequest = libraryFocusRequest,
                                        onFocusHandled = { libraryFocusRequest = null },
                                        onSignIn = { showLogin = true },
                                        onOpenPlaylist = { route = Route.PlaylistRoute(it) },
                                        onOpenAlbum = { route = Route.AlbumRoute(it) },
                                        onOpenArtist = { route = Route.ArtistRoute(it.id, it.name) },
                                    )
                                    BottomTab.DOWNLOADS -> DownloadsScreen(
                                        repo = container.repo,
                                        downloads = container.downloads,
                                        playback = container.playback,
                                        session = session,
                                        compactMode = settings.downloadsCompactMode,
                                        onToggleCompactMode = {
                                            container.prefs.setDownloadsCompactMode(!settings.downloadsCompactMode)
                                        },
                                        focusTrackKey = downloadsFocusTrackKey,
                                        onFocusHandled = { downloadsFocusTrackKey = null },
                                        onSignIn = { showLogin = true },
                                    )
                                    BottomTab.HISTORY -> HistoryScreen(
                                        history = container.listeningHistory,
                                        repo = container.repo,
                                        downloads = container.downloads,
                                        playback = container.playback,
                                        session = session,
                                        focusTrackKey = historyFocusTrackKey,
                                        onFocusHandled = { historyFocusTrackKey = null },
                                        onSignIn = { showLogin = true },
                                        onOpenArtist = { route = Route.ArtistRoute(it.id, it.name) },
                                        onLibraryMutated = { libraryRevision++ },
                                    )
                                }
                            }
                        }
                    }
                }

                val detailCovered = showSettings || nowPlayingOpen || showLogin
                val detailRoute = route.takeUnless { it == Route.Tabs }
                AnimatedContent(
                    targetState = detailRoute,
                    contentKey = { r ->
                        when (r) {
                            null, Route.Tabs -> "none"
                            is Route.PlaylistRoute -> "playlist:${r.playlist.isLibrary}:${r.playlist.id}"
                            is Route.AlbumRoute -> "album:${r.album.isLibrary}:${r.album.id}"
                            is Route.ArtistRoute -> "artist:${r.id}"
                            is Route.ChartsRoute -> "charts:${r.type}"
                            is Route.DownloadsRoute -> "downloads"
                            is Route.HistoryRoute -> "history"
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        // AnimatedContent draws the incoming screen above the outgoing one. Keep exiting
                        // detail screens below the returning tabs so closing matches a tab switch.
                        .zIndex(if (detailRoute != null) 0f else -1f),
                    transitionSpec = {
                        val enterFromRight = slideInHorizontally(tween(190)) { it / 18 } + fadeIn(tween(170))
                        val enterFromLeft = slideInHorizontally(tween(190)) { -it / 18 } + fadeIn(tween(170))
                        val exitToRight = slideOutHorizontally(tween(160)) { it / 20 } + fadeOut(tween(130))
                        val exitToLeft = slideOutHorizontally(tween(160)) { -it / 20 } + fadeOut(tween(130))
                        val poppingBack = when (val from = initialState) {
                            is Route.AlbumRoute -> from.previousRoute != null && from.previousRoute == targetState
                            is Route.ArtistRoute -> from.previousRoute != null && from.previousRoute == targetState
                            else -> false
                        }
                        when {
                            targetState != null && initialState == null -> enterFromRight togetherWith ExitTransition.None
                            targetState != null && poppingBack -> enterFromLeft togetherWith exitToRight
                            targetState != null -> enterFromRight togetherWith exitToLeft
                            initialState != null && route == Route.Tabs -> EnterTransition.None togetherWith exitToRight
                            else -> EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "Detail screens",
                ) { current ->
                    when (current) {
                        null, Route.Tabs -> Unit
                        is Route.PlaylistRoute -> ScreenLayer(covered = detailCovered, interactive = current == route) {
                            PlaylistDetailScreen(
                                playlist = current.playlist,
                                repo = container.repo,
                                sync = container.sync,
                                playback = container.playback,
                                downloads = container.downloads,
                                prefs = container.prefs,
                                signedIn = session != null,
                                focusTrackKey = current.focusTrackKey,
                                onRequireSignIn = { showLogin = true },
                                onPlaylistMutated = { libraryRevision++ },
                                onBack = { route = Route.Tabs },
                                onOpenNowPlaying = openNowPlaying,
                                onOpenArtist = { route = Route.ArtistRoute(it.id, it.name, previousRoute = current) },
                            )
                        }
                        is Route.AlbumRoute -> ScreenLayer(covered = detailCovered, interactive = current == route) {
                            AlbumDetailScreen(
                                album = current.album,
                                repo = container.repo,
                                sync = container.sync,
                                playback = container.playback,
                                downloads = container.downloads,
                                prefs = container.prefs,
                                signedIn = session != null,
                                focusTrackKey = current.focusTrackKey,
                                onRequireSignIn = { showLogin = true },
                                onLibraryMutated = { libraryRevision++ },
                                onBack = closeRoute,
                                onOpenNowPlaying = openNowPlaying,
                                onOpenAlbum = { route = Route.AlbumRoute(it, previousRoute = current) },
                                onOpenArtist = { route = Route.ArtistRoute(it.id, it.name, previousRoute = current) },
                            )
                        }
                        is Route.ArtistRoute -> ScreenLayer(covered = detailCovered, interactive = current == route) {
                            ArtistScreen(
                                artistId = current.id,
                                initialName = current.name,
                                repo = container.repo,
                                playback = container.playback,
                                downloads = container.downloads,
                                signedIn = session != null,
                                onRequireSignIn = { showLogin = true },
                                onBack = closeRoute,
                                onOpenNowPlaying = openNowPlaying,
                                onOpenAlbum = { route = Route.AlbumRoute(it, previousRoute = current) },
                            )
                        }
                        is Route.ChartsRoute -> ScreenLayer(covered = detailCovered, interactive = current == route) {
                            ChartsScreen(
                                type = current.type,
                                repo = container.repo,
                                playback = container.playback,
                                downloads = container.downloads,
                                signedIn = session != null,
                                onRequireSignIn = { showLogin = true },
                                focusTrackKey = current.focusTrackKey,
                                onBack = { route = Route.Tabs },
                                onOpenNowPlaying = openNowPlaying,
                                onOpenPlaylist = { route = Route.PlaylistRoute(it) },
                                onOpenAlbum = { route = Route.AlbumRoute(it) },
                            )
                        }
                        is Route.DownloadsRoute -> ScreenLayer(covered = detailCovered, interactive = current == route) {
                            DownloadsScreen(
                                repo = container.repo,
                                downloads = container.downloads,
                                playback = container.playback,
                                session = session,
                                compactMode = settings.downloadsCompactMode,
                                onToggleCompactMode = {
                                    container.prefs.setDownloadsCompactMode(!settings.downloadsCompactMode)
                                },
                                focusTrackKey = current.focusTrackKey,
                                onFocusHandled = {
                                    if (route is Route.DownloadsRoute) {
                                        route = current.copy(focusTrackKey = null)
                                    }
                                },
                                onBack = closeRoute,
                                onSignIn = { showLogin = true },
                            )
                        }
                        is Route.HistoryRoute -> ScreenLayer(covered = detailCovered, interactive = current == route) {
                            HistoryScreen(
                                history = container.listeningHistory,
                                repo = container.repo,
                                downloads = container.downloads,
                                playback = container.playback,
                                session = session,
                                focusTrackKey = current.focusTrackKey,
                                onFocusHandled = {
                                    if (route is Route.HistoryRoute) {
                                        route = current.copy(focusTrackKey = null)
                                    }
                                },
                                onBack = closeRoute,
                                onSignIn = { showLogin = true },
                                onOpenArtist = { route = Route.ArtistRoute(it.id, it.name, previousRoute = current) },
                                onLibraryMutated = { libraryRevision++ },
                            )
                        }
                    }
                }
            }

            val favoriteKeys by container.repo.favoriteTrackKeys.collectAsStateWithLifecycle()
            val toggleMiniFavorite = rememberFavoriteToggle(
                repo = container.repo,
                signedIn = session != null,
                onSignIn = { showLogin = true },
            )
            LaunchedEffect(currentSong?.track?.stableKey, session != null) {
                val track = currentSong?.track ?: return@LaunchedEffect
                if (session != null) container.repo.refreshSongFavorites(listOf(track))
            }

            var measuredChromeHeightDp by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(hasNowPlaying) {
                measuredChromeHeightDp = 0f
            }

            FloatingBottomChrome(
                chromeVisible = chromeVisible,
                hiddenByOverlay = showSettings || nowPlayingOpen || showLogin,
                playback = container.playback,
                tabs = tabs,
                selectedTab = selectedTabIndex,
                favoriteKeys = favoriteKeys,
                onToggleFavorite = toggleMiniFavorite,
                chromeBarTintMode = settings.chromeBarTintMode,
                miniPlayerArtworkIntensityPercent = settings.miniPlayerArtworkIntensityPercent,
                miniPlayerAnimateBackground = settings.miniPlayerAnimateBackground,
                bottomBarArtworkBackground = settings.bottomBarArtworkBackground,
                chromeBarEffect = settings.chromeBarEffect,
                miniPlayerButtons = settings.miniPlayerButtons,
                miniPlayerOutlineEnabled = settings.miniPlayerOutlineEnabled,
                bottomBarOutlineEnabled = settings.bottomBarOutlineEnabled,
                chromeOutlineIntensityPercent = settings.miniPlayerOutlineIntensityPercent,
                progressBarPassedEffect = settings.nowPlayingProgressBarPassedEffect,
                onMeasuredHeightDp = { measuredChromeHeightDp = it },
                onOpenNowPlaying = openNowPlaying,
                onSelectTab = { selected ->
                    focusManager.clearFocus()
                    visibleTabEntries.getOrNull(selected)?.first?.let { target ->
                        selectedTab = target
                    }
                    route = Route.Tabs
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            AnimatedVisibility(
                visible = showSettings,
                enter = slideInHorizontally(tween(190)) { it / 18 } + fadeIn(tween(170)),
                exit = slideOutHorizontally(tween(160)) { it / 20 } + fadeOut(tween(130)),
            ) {
                ScreenLayer(covered = nowPlayingOpen || showLogin) {
                    SettingsScreen(
                        prefs = container.prefs,
                        sessionStore = container.sessionStore,
                        repo = container.repo,
                        backup = container.backup,
                        downloads = container.downloads,
                        listeningHistory = container.listeningHistory,
                        updater = container.updater,
                        onUpdate = startUpdate,
                        nativeFairPlay = container.nativeFairPlay,
                        onBack = { showSettings = false },
                        onSignIn = { showLogin = true },
                        onOpenDownloads = {
                            showSettings = false
                            route = Route.DownloadsRoute(returnToSettings = true)
                        },
                        onOpenHistory = {
                            showSettings = false
                            route = Route.HistoryRoute(returnToSettings = true)
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = nowPlayingOpen,
                modifier = Modifier.fillMaxSize(),
                enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(),
            ) {
                // Once Now Playing starts its exit transition, stop swallowing touches and
                // hide its semantics so a rapid minimize never traps input behind the layer.
                ScreenLayer(covered = !nowPlayingOpen, interactive = nowPlayingOpen) {
                    key(nowPlayingPresentation) {
                        NowPlayingScreen(
                            playback = container.playback,
                            repo = container.repo,
                            downloads = container.downloads,
                            lyricsRepo = container.lyrics,
                            signedIn = session != null,
                            artworkBackground = settings.nowPlayingArtworkBackground,
                            animateBackground = settings.nowPlayingAnimateBackground,
                            progressBarStyle = settings.nowPlayingProgressBarStyle,
                            progressBarPassedEffect = settings.nowPlayingProgressBarPassedEffect,
                            onRequireSignIn = { showLogin = true },
                            onLocateInOrigin = { origin, track ->
                                showNowPlaying = false
                                when (origin) {
                                    is PlaybackOrigin.PlaylistOrigin -> {
                                        route = Route.PlaylistRoute(origin.playlist, focusTrackKey = track.stableKey)
                                    }
                                    is PlaybackOrigin.AlbumOrigin -> {
                                        route = Route.AlbumRoute(origin.album, focusTrackKey = track.stableKey)
                                    }
                                    is PlaybackOrigin.ChartsOrigin -> {
                                        route = Route.ChartsRoute(origin.type, focusTrackKey = track.stableKey)
                                    }
                                    PlaybackOrigin.LibrarySongsOrigin -> {
                                        route = Route.Tabs
                                        selectedTab = BottomTab.LIBRARY
                                        libraryFocusRequest = 1 to track.stableKey
                                    }
                                    PlaybackOrigin.DownloadsOrigin -> {
                                        if (settings.showDownloadsInBottomBar) {
                                            route = Route.Tabs
                                            selectedTab = BottomTab.DOWNLOADS
                                            downloadsFocusTrackKey = track.stableKey
                                        } else {
                                            route = Route.DownloadsRoute(focusTrackKey = track.stableKey)
                                        }
                                    }
                                    PlaybackOrigin.HistoryOrigin -> {
                                        if (settings.showHistoryInBottomBar) {
                                            route = Route.Tabs
                                            selectedTab = BottomTab.HISTORY
                                            historyFocusTrackKey = track.stableKey
                                        } else {
                                            route = Route.HistoryRoute(focusTrackKey = track.stableKey)
                                        }
                                    }
                                    PlaybackOrigin.None -> Unit
                                }
                            },
                            onLocateInPlaylist = { playlist, track ->
                                showNowPlaying = false
                                route = Route.PlaylistRoute(playlist, focusTrackKey = track.stableKey)
                            },
                            onOpenArtist = { artist ->
                                showNowPlaying = false
                                route = Route.ArtistRoute(artist.id, artist.name)
                            },
                            onBack = { showNowPlaying = false },
                        )
                    }
                }
            }
            if (showLogin) {
                ScreenLayer {
                    LoginScreen(
                        onClose = { showLogin = false },
                        onSignedIn = {
                            showLogin = false
                            route = Route.Tabs
                        },
                    )
                }
            }

            AppNoticeHost(
                hiddenByOverlay = showSettings || nowPlayingOpen || showLogin,
                nowPlayingOpen = nowPlayingOpen,
                hasNowPlaying = hasNowPlaying,
                measuredChromeHeightDp = measuredChromeHeightDp,
                modifier = Modifier
                    .align(if (nowPlayingOpen) Alignment.TopCenter else Alignment.BottomCenter)
                    .zIndex(20f),
            )

            when (val u = updateState) {
                is UpdateState.Available -> if (!showSettings && dismissedUpdateTag != u.release.tagName) {
                    AlertDialog(
                        onDismissRequest = { dismissedUpdateTag = u.release.tagName },
                        title = { Text(strings.updateAvailableTitle(u.release.version)) },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (u.release.notes.isNotBlank()) {
                                    Text(
                                        text = u.release.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                } else {
                                    Text(
                                        text = strings.updateAvailableGeneric,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            if (!u.release.apkUrl.isNullOrBlank()) {
                                Button(onClick = { startUpdate(u.release) }) {
                                    val sizeHint = u.release.apkSizeBytes.takeIf { it > 0L }
                                        ?.let { " (${formatBytes(it)})" }.orEmpty()
                                    Text("${strings.installUpdate}$sizeHint")
                                }
                            } else if (u.release.htmlUrl.isNotBlank()) {
                                Button(onClick = {
                                    dismissedUpdateTag = u.release.tagName
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.release.htmlUrl)))
                                    } catch (_: Exception) {
                                    }
                                }) {
                                    Text(strings.openGitHub)
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { dismissedUpdateTag = u.release.tagName }) {
                                Text(strings.later)
                            }
                        },
                    )
                }
                is UpdateState.Downloading -> if (!showSettings && dismissedUpdateTag != u.release.tagName) {
                    AlertDialog(
                        onDismissRequest = { dismissedUpdateTag = u.release.tagName },
                        title = { Text(strings.downloadingVersionTitle(u.release.version)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                LinearProgressIndicator(
                                    progress = { u.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    "${(u.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { dismissedUpdateTag = u.release.tagName }) {
                                Text(strings.hide)
                            }
                        },
                    )
                }
                is UpdateState.Installing -> if (!showSettings && dismissedUpdateTag != u.release.tagName) {
                    AlertDialog(
                        onDismissRequest = { dismissedUpdateTag = u.release.tagName },
                        title = { Text(strings.installingUpdate) },
                        text = { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) },
                        confirmButton = {
                            TextButton(onClick = { dismissedUpdateTag = u.release.tagName }) {
                                Text(strings.hide)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { updater.cancelInstall() }) {
                                Text(strings.cancel)
                            }
                        },
                    )
                }
                else -> Unit
            }
        }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingBottomChrome(
    chromeVisible: State<Boolean>,
    hiddenByOverlay: Boolean,
    playback: PlaybackCoordinator,
    tabs: List<TabSpec>,
    selectedTab: Int,
    favoriteKeys: Set<String>,
    onToggleFavorite: (Track) -> Unit,
    chromeBarTintMode: ChromeBarTintMode,
    miniPlayerArtworkIntensityPercent: Int,
    miniPlayerAnimateBackground: Boolean,
    bottomBarArtworkBackground: Boolean,
    chromeBarEffect: ChromeBarEffect,
    miniPlayerButtons: List<MiniPlayerButton>,
    miniPlayerOutlineEnabled: Boolean,
    bottomBarOutlineEnabled: Boolean,
    chromeOutlineIntensityPercent: Int,
    progressBarPassedEffect: ProgressBarPassedEffect,
    onMeasuredHeightDp: (Float) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val chromeEnterEasing = remember { CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f) }
    AnimatedVisibility(
        visible = chromeVisible.value && !hiddenByOverlay,
        modifier = modifier,
        enter = slideInVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
            fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
        exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } +
            fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
    ) {
        val playbackState by playback.state.collectAsStateWithLifecycle()
        var renderedPlaybackState by remember { mutableStateOf(playbackState) }
        if (playbackState.nowPlaying != null) {
            renderedPlaybackState = playbackState
        }
        val miniPlayerVisible = playbackState.nowPlaying != null
        val nowTrack = renderedPlaybackState.nowPlaying?.track
        val isArtworkMode = chromeBarTintMode == ChromeBarTintMode.ARTWORK
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (coords.size.height > 0) {
                        onMeasuredHeightDp(with(density) { coords.size.height.toDp().value })
                    }
                }
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedVisibility(
                visible = miniPlayerVisible,
                enter = expandVertically(tween(220, easing = chromeEnterEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(190, easing = FastOutSlowInEasing)) + fadeOut(tween(130)),
            ) {
                MiniPlayerBar(
                    state = renderedPlaybackState,
                    onOpen = onOpenNowPlaying,
                    onTogglePlay = { playback.togglePlayPause() },
                    onNext = { playback.next() },
                    onPrevious = { playback.previous() },
                    onToggleShuffle = { playback.toggleShuffle() },
                    onCycleRepeat = { playback.cycleRepeat() },
                    buttons = miniPlayerButtons,
                    isFavorited = nowTrack != null && nowTrack.stableKey in favoriteKeys,
                    onToggleFavorite = nowTrack?.let { track -> { onToggleFavorite(track) } },
                    tintMode = chromeBarTintMode,
                    artworkBackground = isArtworkMode,
                    artworkIntensityPercent = miniPlayerArtworkIntensityPercent,
                    animateArtworkBackground = miniPlayerAnimateBackground,
                    barEffect = chromeBarEffect,
                    outlineEnabled = miniPlayerOutlineEnabled,
                    outlineIntensityPercent = chromeOutlineIntensityPercent,
                    progressBarPassedEffect = progressBarPassedEffect,
                    active = miniPlayerVisible,
                    onDismiss = { playback.stopAndClear() },
                )
            }
            TaktPillNav(
                tabs = tabs,
                selectedIndex = selectedTab,
                onSelect = onSelectTab,
                tintMode = chromeBarTintMode,
                artworkUrl = nowTrack?.artworkUrl,
                artworkBackground = isArtworkMode && bottomBarArtworkBackground,
                artworkIntensityPercent = miniPlayerArtworkIntensityPercent,
                animateArtworkBackground = miniPlayerAnimateBackground,
                barEffect = chromeBarEffect,
                outlineEnabled = bottomBarOutlineEnabled,
                outlineIntensityPercent = chromeOutlineIntensityPercent,
            )
        }
    }
}
