package com.sonora.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonora.music.SonoraApp
import com.sonora.music.core.AuroraStyle
import com.sonora.music.playback.PlaybackCoordinator
import com.sonora.music.playback.amplitudeDb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.music.core.AuroraSettings
import com.sonora.music.core.AuroraTuning
import com.sonora.music.core.HeadphoneSignature
import com.sonora.music.core.SoundEnhancementSettings
import com.sonora.music.core.auroraCenters
import com.sonora.music.playback.AuroraResponse
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

internal fun auroraActiveSummary(tuning: AuroraTuning, s: SonoraStrings): String = when {
    tuning.isV2 -> "Aurora 2.0 · ${tuning.style.label(s)}"
    tuning.intensity > 0 -> "Aurora · ${tuning.intensity}%"
    tuning.hasEqOrCorrection -> "Aurora · EQ"
    tuning.noise > 0 -> "Aurora · ${s.audioText("Noise", "Шумопод.", "Bruit", "노이즈")} ${tuning.noise}%"
    else -> "Aurora · 0%"
}

/**
 * High-readability Classic vs Aurora engine switcher for Settings -> Sound & quality.
 * Uses native Material 3 Expressive surface and container roles so contrast adapts to
 * light, dark, wallpaper dynamic color, and custom seed palettes.
 */
@Composable
internal fun SoundMethodTabs(settings: SoundEnhancementSettings, select: (Boolean) -> Unit) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val view = LocalView.current
    val classicTitle = s.audioText("Classic", "Классика", "Classique", "클래식")
    val classicSubtitle = s.audioText(
        "Adaptive modes & EQ presets",
        "Адаптивные режимы и пресеты EQ",
        "Modes adaptatifs et préréglages EQ",
        "어댑티브 모드 및 EQ 프리셋",
    )
    val auroraSubtitle = s.audioText(
        "Dynamic DSP, headphones & 10-band EQ",
        "Динамический DSP, наушники и 10-полосный EQ",
        "DSP dynamique, casque et EQ 10 bandes",
        "다이내믹 DSP, 헤드폰 보정 및 10밴드 EQ",
    )
    val aurora = settings.aurora.enabled
    val statusBadgeText = when {
        settings.compareDry -> s.compareDryActive
        !settings.hasActiveProcessing -> s.effectBypass
        aurora -> auroraActiveSummary(settings.aurora.tuning, s)
        else -> "$classicTitle · ${s.audioText("Active", "Активно", "Actif", "사용 중")}"
    }
    val (badgeBg, badgeFg) = when {
        settings.compareDry -> scheme.secondaryContainer to scheme.onSecondaryContainer
        !settings.hasActiveProcessing -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = s.audioText("Sound engine", "Звуковой движок", "Moteur audio", "사운드 엔진"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Surface(
                shape = CircleShape,
                color = badgeBg,
            ) {
                Text(
                    text = statusBadgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (useAurora in listOf(false, true)) {
                val selected = useAurora == aurora
                val containerColor by animateColorAsState(
                    targetValue = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    animationSpec = tween(180),
                    label = "soundMethodCardBg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f),
                    animationSpec = tween(180),
                    label = "soundMethodCardBorder",
                )
                val titleColor by animateColorAsState(
                    targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                    animationSpec = tween(180),
                    label = "soundMethodCardTitle",
                )
                val subtitleColor by animateColorAsState(
                    targetValue = if (selected) {
                        scheme.onPrimaryContainer.copy(alpha = 0.85f)
                    } else {
                        scheme.onSurfaceVariant
                    },
                    animationSpec = tween(180),
                    label = "soundMethodCardSub",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) scheme.primary else scheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "soundMethodCardIcon",
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = containerColor,
                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = {
                                if (!selected) {
                                    view.performSoftHaptic()
                                    select(useAurora)
                                }
                            },
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 13.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = if (useAurora) Icons.Rounded.AutoAwesome else Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (useAurora) "Aurora" else classicTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .background(scheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = s.selected,
                                        tint = scheme.onPrimary,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (useAurora) auroraSubtitle else classicSubtitle,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                            color = subtitleColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact, translucent Material 3 pill switcher tailored for the fullscreen player's
 * Audio Quality modal so switching between Classic and Aurora matches the glass card
 * aesthetic without adding vertical clutter.
 */
@Composable
internal fun CompactSoundMethodSelector(
    settings: SoundEnhancementSettings,
    select: (Boolean) -> Unit,
) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val view = LocalView.current
    val classicTitle = s.audioText("Classic", "Классика", "Classique", "클래식")
    val aurora = settings.aurora.enabled

    HorizontalDivider(
        color = scheme.outlineVariant.copy(alpha = 0.28f),
        modifier = Modifier.padding(vertical = 4.dp),
    )
    Surface(
        shape = CircleShape,
        color = scheme.surfaceContainerHighest.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (useAurora in listOf(false, true)) {
                val selected = useAurora == aurora
                val pillBg by animateColorAsState(
                    targetValue = if (selected) scheme.primaryContainer else Color.Transparent,
                    animationSpec = tween(180),
                    label = "compactMethodBg",
                )
                val pillFg by animateColorAsState(
                    targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "compactMethodFg",
                )
                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    border = if (selected) BorderStroke(1.dp, scheme.primary.copy(alpha = 0.5f)) else null,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = {
                                if (!selected) {
                                    view.performSoftHaptic()
                                    select(useAurora)
                                }
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(
                            imageVector = if (useAurora) Icons.Rounded.AutoAwesome else Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (selected) scheme.primary else pillFg,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (useAurora) "Aurora" else classicTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = pillFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = s.selected,
                                tint = scheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun AuroraControls(settings: AuroraSettings, change: (AuroraSettings) -> Unit) {
    val s = LocalStrings.current
    val t = settings.tuning
    val playback = (LocalContext.current.applicationContext as SonoraApp).container.playback
    val routes = playback.auroraRoutes
    val output = if (t.isV2) routes.route.collectAsStateWithLifecycle().value else null
    val correction = output?.correction ?: t.headphones
    fun update(next: AuroraTuning) = change(settings.withTuning(
        if (t.isV2) next.copy(style = AuroraStyle.CUSTOM) else next
    ))
    var advanced by rememberSaveable { mutableStateOf(false) }
    var equalizer by rememberSaveable { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = "Aurora",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
    Hint(s.audioText(
        "Adapts bass and vocal presence to the mix, protects attacks and adds harmonics where treble rolls off.",
        "Подстраивает бас и вокал под запись, сохраняет атаки и добавляет гармоники при нехватке высоких частот.",
        "Adapte les graves et la présence vocale au mixage, préserve les attaques et complète les aigus atténués.",
        "곡에 맞춰 저음과 보컬을 조절하고 어택을 보호하며 부족한 고역에 배음을 더합니다.",
    ))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (v2 in listOf(false, true)) {
            FilterChip(selected = v2 == t.isV2, onClick = {
                if (v2 != t.isV2) change(settings.switchVersion())
            }, label = { Text(if (v2) "Aurora 2.0" else "Aurora 1.0") })
        }
    }
    if (t.isV2) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (style in AuroraStyle.entries.drop(1)) {
                FilterChip(selected = style == t.style, onClick = { change(settings.withTuning(t.preset(style))) },
                    label = { Text(style.label(s)) })
            }
        }
        LiveAnalysis(playback)
    }
    AuroraSlider(s.intensity, t.intensity) { update(t.copy(intensity = it)) }
    AuroraSlider(s.noiseLevel, t.noise) { update(t.copy(noise = it)) }
    SettingsSwitchRow(s.preserveVolume, s.preserveVolumeHint, t.preserveVolume) { update(t.copy(preserveVolume = it)) }
    SettingsSwitchRow(
        s.audioText("Low-volume bass", "Бас на малой громкости", "Graves à faible volume", "작은 음량에서 저음 보정"),
        s.audioText("Adds warmth at lower media volume.", "Усиливает бас при низкой громкости мультимедиа.",
            "Renforce les graves à bas volume.", "미디어 음량이 낮을 때 저음을 보강합니다."),
        t.lowVolumeCompensation,
    ) { update(t.copy(lowVolumeCompensation = it)) }
    OutlinedButton(onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth()) {
        Text(if (advanced) s.hide else s.advancedSound)
    }
    if (advanced) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (t.isV2) {
                    AuroraSlider(s.audioText("Separation", "Разделение", "Séparation", "분리도"), t.separation) { update(t.copy(separation = it)) }
                    AuroraSlider(s.audioText("De-essing", "Смягчение свистящих", "Réduction des sifflantes", "치찰음 완화"), t.deEss) { update(t.copy(deEss = it)) }
                    AuroraSlider(s.audioText("Virtual bass", "Виртуальный бас", "Graves virtuels", "가상 저음"), t.virtualBass) { update(t.copy(virtualBass = it)) }
                    AuroraSlider(s.audioText("Crossfeed", "Подмешивание каналов", "Mélange des canaux", "크로스피드"), t.crossfeed) { update(t.copy(crossfeed = it)) }
                }
                AuroraSlider(s.fullness, t.bass) { update(t.copy(bass = it)) }
                AuroraSlider(s.vocalPresence, t.presence) { update(t.copy(presence = it)) }
                AuroraSlider(s.stereoWidth, t.width) { update(t.copy(width = it)) }
                AuroraSlider(s.detailLevel, t.detail) { update(t.copy(detail = it)) }
                AuroraSlider(s.audioText("Attack", "Атака", "Attaque", "어택"), t.transients) { update(t.copy(transients = it)) }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    Text(
        s.audioText("Headphone correction", "Коррекция наушников", "Correction du casque", "헤드폰 보정"),
        style = MaterialTheme.typography.titleMedium,
    )
    Hint(s.audioText("Choose what you hear before correction. These are general profiles.",
        "Выберите характер звука до коррекции. Это универсальные профили.",
        "Choisissez le son avant correction. Ces profils sont génériques.",
        "보정 전 들리는 음색을 선택하세요. 범용 프로필입니다."))
    if (output != null) {
        SettingsSwitchRow(s.audioText("Remember correction for this output", "Запомнить коррекцию для этого выхода",
            "Mémoriser la correction pour cette sortie", "이 출력의 보정 기억"), output.name, output.correction != null) {
            routes.bind(output, if (it) t.headphones else null)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (h in HeadphoneSignature.entries) {
            val label = when (h) {
                HeadphoneSignature.NEUTRAL -> s.audioText("Off", "Выкл.", "Désactivée", "끄기")
                HeadphoneSignature.BASS_HEAVY -> s.audioText("Too much bass", "Избыток баса", "Trop de graves", "저음 과다")
                HeadphoneSignature.BASS_LIGHT -> s.audioText("Weak bass", "Слабый бас", "Graves faibles", "저음 부족")
                HeadphoneSignature.BRIGHT -> s.audioText("Too bright", "Резкие ВЧ", "Trop brillant", "고음 과다")
                HeadphoneSignature.RECESSED_MIDS -> s.audioText("Distant vocals", "Далёкий вокал", "Voix en retrait", "묻히는 보컬")
            }
            val selected = correction == h
            FilterChip(
                selected = selected,
                onClick = {
                    if (output?.correction != null) routes.bind(output, h)
                    else change(settings.withTuning(t.copy(headphones = h)))
                },
                label = { Text(label) },
                leadingIcon = if (selected) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
            )
        }
    }
    ResponseGraph(t.copy(headphones = correction))
    OutlinedButton(onClick = { equalizer = !equalizer }, modifier = Modifier.fillMaxWidth()) {
        Text(if (equalizer) s.hide else s.soundEqualizerTitle)
    }
    if (equalizer) EqualizerControls(t, ::update)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ProfileControls(settings, change)
    TextButton(onClick = {
        val defaults = AuroraTuning()
        change(settings.withTuning(if (t.isV2) defaults.preset(AuroraStyle.ADAPTIVE) else defaults))
    }) { Text(s.resetSound) }
}

// Preview the value during a drag. Commit on release to avoid rebuilding an FFT bank every frame.
@Composable
private fun AuroraSlider(
    label: String,
    value: Int,
    range: IntRange = 0..100,
    steps: Int = 19,
    display: (Int) -> String = { "$it%" },
    change: (Int) -> Unit,
) {
    var position by remember(label, value) { mutableFloatStateOf(value.toFloat()) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(display(position.roundToInt()), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
    Slider(
        value = position,
        onValueChange = { position = it },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = steps,
        onValueChangeFinished = { change(position.roundToInt()) },
    )
}

@Composable
private fun EqualizerControls(t: AuroraTuning, update: (AuroraTuning) -> Unit) {
    val s = LocalStrings.current
    val graphic = s.audioText("10 bands", "10 полос", "10 bandes", "10밴드")
    val parametric = s.audioText("Parametric", "Параметрический", "Paramétrique", "파라메트릭")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = !t.parametric,
            onClick = { update(t.copy(parametric = false)) },
            label = { Text(graphic) },
            leadingIcon = if (!t.parametric) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else null,
        )
        FilterChip(
            selected = t.parametric,
            onClick = { update(t.copy(parametric = true)) },
            label = { Text(parametric) },
            leadingIcon = if (t.parametric) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else null,
        )
    }
    if (t.parametric && t.bands.isNotEmpty()) {
        var index by rememberSaveable { mutableIntStateOf(0) }
        val safeIndex = index.coerceIn(0, t.bands.lastIndex)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.bands.forEachIndexed { i, band ->
                val selected = safeIndex == i
                FilterChip(
                    selected = selected,
                    onClick = { index = i },
                    label = { Text("${i + 1} · ${band.hz} Hz") },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                )
            }
        }
        val band = t.bands[safeIndex]
        fun edit(hz: Int = band.hz, db: Int = band.db, q: Int = band.qTenths) {
            val bands = t.bands.toMutableList()
            bands[safeIndex] = band.copy(hz = hz, db = db, qTenths = q)
            update(t.copy(bands = bands))
        }
        fun hz(x: Int) = (30 * 600.0.pow(x / 1000.0)).roundToInt()
        val x = (1000 * ln(band.hz / 30.0) / ln(600.0)).roundToInt()
        key(safeIndex) {
            AuroraSlider(
                s.audioText("Frequency", "Частота", "Fréquence", "주파수"),
                x, 0..1000, 0, { "${if (it == x) band.hz else hz(it)} Hz" },
            ) { edit(hz = hz(it)) }
            AuroraSlider(
                s.audioText("Gain", "Усиление", "Gain", "게인"),
                band.db, -9..9, 17, { "$it dB" },
            ) { edit(db = it) }
            AuroraSlider(
                "Q", band.qTenths, 3..60, 56, { "%.1f".format(Locale.ROOT, it / 10.0) },
            ) { edit(q = it) }
        }
    } else {
        for ((i, hz) in auroraCenters.withIndex()) {
            AuroraSlider("$hz Hz", t.graphic[i], -9..9, 17, { "$it dB" }) { db ->
                update(t.copy(graphic = t.graphic.toMutableList().apply { set(i, db) }))
            }
        }
    }
    SettingsSwitchRow(
        s.audioText("Auto preamp", "Автопредусиление", "Préampli automatique", "자동 프리앰프"),
        s.audioText("Makes room for EQ boosts by lowering the level.", "Снижает уровень с учётом усиления эквалайзера.",
            "Baisse le niveau pour compenser les amplifications.", "EQ 증폭에 맞춰 레벨을 낮춥니다."),
        t.autoPreamp,
    ) { update(t.copy(autoPreamp = it)) }
    AuroraSlider(
        s.audioText("Balance", "Баланс", "Balance", "밸런스"),
        t.balance,
        -100..100,
        39,
        { if (it == 0) "0" else if (it < 0) "L ${-it}%" else "R $it%" },
    ) { update(t.copy(balance = it)) }
}

@Composable
private fun ResponseGraph(t: AuroraTuning) {
    val s = LocalStrings.current
    val response = remember(t) { AuroraResponse(t, 48000) }
    val values = remember(response) { List(161) { response.db(20.0 * 1000.0.pow(it / 160.0)).toFloat() } }
    val scale = maxOf(6f, values.maxOf { kotlin.math.abs(it) }.roundToInt() + 1f)
    val color = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = s.audioText("EQ + correction", "Эквалайзер и коррекция", "Égaliseur et correction", "EQ 및 보정")
    val trim = s.audioText("Preamp", "Предусиление", "Préampli", "프리앰프")
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$label · ±${scale.toInt()} dB", style = MaterialTheme.typography.labelLarge)
            Canvas(Modifier.fillMaxWidth().height(100.dp).semantics { contentDescription = label }) {
                val mid = size.height / 2
                for (i in 0..4) {
                    val y = i * size.height / 4
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), if (i == 2) 2.dp.toPx() else 1.dp.toPx())
                }
                for (i in 0..3) {
                    val x = i * size.width / 3
                    drawLine(grid, Offset(x, 0f), Offset(x, size.height))
                }
                val path = Path()
                values.forEachIndexed { i, db ->
                    val x = i * size.width / values.lastIndex
                    val y = mid - db * mid / scale
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Brush.horizontalGradient(listOf(color, secondary)), style = Stroke(2.5.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (labelHz in listOf("20", "200", "2k", "20k Hz")) Hint(labelHz)
            }
            Hint("$trim %.1f dB · 48 kHz".format(Locale.ROOT, response.preampDb))
        }
    }
}

@Composable
private fun ProfileControls(a: AuroraSettings, change: (AuroraSettings) -> Unit) {
    val s = LocalStrings.current
    var name by rememberSaveable { mutableStateOf("") }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            s.audioText("My profiles", "Мои профили", "Mes profils", "내 프로필"),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "${a.profiles.size}/${AuroraSettings.MAX_PROFILES}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    for (profile in a.profiles) {
        val activeProfile = profile.tuning == a.tuning
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = activeProfile,
                onClick = { change(a.withTuning(profile.tuning)) },
                leadingIcon = if (activeProfile) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null,
                label = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { change(a.copy(profiles = a.profiles - profile)) }) { Text(s.delete) }
        }
    }
    if (a.profiles.size < AuroraSettings.MAX_PROFILES) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(32) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    s.audioText("New profile name", "Имя нового профиля", "Nom du nouveau profil", "새 프로필 이름"),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                TextButton(
                    enabled = name.isNotBlank() && a.profiles.none { it.name == name.trim() },
                    onClick = {
                        change(a.saveProfile(name))
                        name = ""
                    },
                ) { Text(s.save) }
            },
        )
    }
}

private fun AuroraStyle.label(s: SonoraStrings) = when (this) {
    AuroraStyle.ORIGINAL -> "Aurora 1.0"
    AuroraStyle.ADAPTIVE -> s.audioText("Adaptive", "Адаптивный", "Adaptatif", "적응형")
    AuroraStyle.REFERENCE -> s.audioText("Reference", "Эталонный", "Référence", "레퍼런스")
    AuroraStyle.IMMERSIVE -> s.audioText("Immersive", "Объёмный", "Immersif", "몰입형")
    AuroraStyle.STUDIO -> s.audioText("Studio", "Студия", "Studio", "스튜디오")
    AuroraStyle.RESTORE -> s.audioText("Restore", "Восстановление", "Restauration", "복원")
    AuroraStyle.IMPACT -> s.audioText("Impact", "Драйв", "Impact", "임팩트")
    AuroraStyle.CUSTOM -> s.audioText("Custom", "Свой", "Personnalisé", "사용자 설정")
}

@Composable
private fun LiveAnalysis(playback: PlaybackCoordinator) {
    val s = LocalStrings.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Text(s.audioText("Live analysis", "Анализ звука", "Analyse en direct", "실시간 분석") + if (expanded) " −" else " +")
    }
    if (!expanded) return
    val r = playback.auroraReading.collectAsStateWithLifecycle().value
    if (r == null) {
        Hint(s.audioText("Play audio with Aurora 2.0 to see estimates.", "Включите музыку с Aurora 2.0 для оценки звука.",
            "Lancez la lecture avec Aurora 2.0 pour voir les estimations.", "Aurora 2.0으로 재생하면 추정치가 표시됩니다."))
        return
    }
    fun db(value: Float) = String.format(Locale.getDefault(), "%.1f dB", value)
    fun percent(value: Float) = "${(100 * value).roundToInt()}%"
    Hint(s.audioText("Input peak", "Пик входа", "Crête d’entrée", "입력 피크") + " ${db(r.peakDb)}FS  ·  " +
        s.audioText("Crest factor", "Пик-фактор", "Facteur de crête", "파고율") + " ${db(r.crestDb)}")
    Hint(s.audioText("Estimated bandwidth", "Оценка полосы", "Bande estimée", "추정 대역폭") + " ≈ ${r.cutoffHz} Hz")
    Hint(s.audioText("Stereo coherence", "Связность стерео", "Cohérence stéréo", "스테레오 일관성") + " ${percent(r.correlation)}")
    Hint(s.audioText("Gain", "Усиление", "Gain", "게인") + " ${db(r.gainDb)}  ·  " +
        s.audioText("Limiter reduction", "Ослабление лимитером", "Réduction du limiteur", "리미터 감쇠") + " ${db(r.limiterDb)}")
    Meter(s.audioText("Hiss estimate", "Оценка шума", "Souffle estimé", "히스 추정치"), r.noise, percent(r.noise))
    Meter(s.audioText("Bass", "Бас", "Graves", "저음"), r.bass, percent(r.bass))
    Meter(s.audioText("Separation", "Разделение", "Séparation", "분리도"), r.separation, percent(r.separation))
    Meter(s.audioText("Attack", "Атака", "Attaque", "어택"), r.transient, percent(r.transient))
    Meter(s.audioText("De-essing", "Смягчение свистящих", "Réduction des sifflantes", "치찰음 완화"), r.deEssDb / 6f, db(r.deEssDb))
    val peak = amplitudeDb(r.harmonics)
    Meter(s.audioText("Harmonic peak", "Пик гармоник", "Crête harmonique", "배음 피크"), (peak + 100f) / 100f, db(peak) + "FS")
}

@Composable
private fun Meter(label: String, amount: Float, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Hint(label)
        Hint(value)
    }
    LinearProgressIndicator(progress = { amount.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
}
