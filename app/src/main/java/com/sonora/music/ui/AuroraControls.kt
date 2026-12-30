package com.sonora.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import com.sonora.music.core.SoundEnhancementSettings
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sonora.music.core.AuroraSettings
import com.sonora.music.core.AuroraTuning
import com.sonora.music.core.HeadphoneSignature
import com.sonora.music.core.auroraCenters
import com.sonora.music.playback.AuroraResponse
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
internal fun SoundMethodTabs(settings: SoundEnhancementSettings, select: (Boolean) -> Unit) {
    val s = LocalStrings.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val inactive = if (dark) Color(0xFF353535) else Color(0xFFE7E7E7)
    val mutedText = if (dark) Color(0xFFC6C6C6) else Color(0xFF555555)
    val classic = s.audioText("Classic", "Классика", "Classique", "클래식")
    val aurora = settings.aurora.enabled
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (useAurora in listOf(false, true)) {
            val selected = useAurora == aurora
            val foreground = if (selected) scheme.onPrimary else mutedText
            Tab(
                selected = selected,
                onClick = { select(useAurora) },
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (selected) scheme.primary else inactive)
                    .heightIn(min = 52.dp),
                selectedContentColor = foreground,
                unselectedContentColor = foreground,
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        if (useAurora) "Aurora" else classic,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
    val method = if (aurora) "Aurora" else classic
    val status = when {
        settings.compareDry -> s.compareDryActive
        !settings.hasActiveProcessing -> s.effectBypass
        else -> s.audioText("Active", "Активно", "Actif", "사용 중")
    }
    Text("$method · $status", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun AuroraControls(settings: AuroraSettings, change: (AuroraSettings) -> Unit) {
    val s = LocalStrings.current
    val t = settings.tuning
    fun update(next: AuroraTuning) = change(settings.copy(tuning = next))
    var advanced by rememberSaveable { mutableStateOf(false) }
    var equalizer by rememberSaveable { mutableStateOf(false) }
    Text("Aurora", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
    Hint(s.audioText(
        "Adapts bass and vocal presence to the mix, protects attacks and adds harmonics where treble rolls off.",
        "Подстраивает бас и вокал под запись, сохраняет атаки и добавляет гармоники при нехватке высоких частот.",
        "Adapte les graves et la présence vocale au mixage, préserve les attaques et complète les aigus atténués.",
        "곡에 맞춰 저음과 보컬을 조절하고 어택을 보호하며 부족한 고역에 배음을 더합니다.",
    ))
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
        AuroraSlider(s.fullness, t.bass) { update(t.copy(bass = it)) }
        AuroraSlider(s.vocalPresence, t.presence) { update(t.copy(presence = it)) }
        AuroraSlider(s.stereoWidth, t.width) { update(t.copy(width = it)) }
        AuroraSlider(s.detailLevel, t.detail) { update(t.copy(detail = it)) }
        AuroraSlider(s.audioText("Attack", "Атака", "Attaque", "어택"), t.transients) { update(t.copy(transients = it)) }
    }
    HorizontalDivider()
    Text(s.audioText("Headphone correction", "Коррекция наушников", "Correction du casque", "헤드폰 보정"),
        style = MaterialTheme.typography.titleMedium)
    Hint(s.audioText("Choose what you hear before correction. These are general profiles.",
        "Выберите характер звука до коррекции. Это универсальные профили.",
        "Choisissez le son avant correction. Ces profils sont génériques.",
        "보정 전 들리는 음색을 선택하세요. 범용 프로필입니다."))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (h in HeadphoneSignature.entries) {
            val label = when (h) {
                HeadphoneSignature.NEUTRAL -> s.audioText("Off", "Выкл.", "Désactivée", "끄기")
                HeadphoneSignature.BASS_HEAVY -> s.audioText("Too much bass", "Избыток баса", "Trop de graves", "저음 과다")
                HeadphoneSignature.BASS_LIGHT -> s.audioText("Weak bass", "Слабый бас", "Graves faibles", "저음 부족")
                HeadphoneSignature.BRIGHT -> s.audioText("Too bright", "Резкие ВЧ", "Trop brillant", "고음 과다")
                HeadphoneSignature.RECESSED_MIDS -> s.audioText("Distant vocals", "Далёкий вокал", "Voix en retrait", "묻히는 보컬")
            }
            FilterChip(selected = t.headphones == h, onClick = { update(t.copy(headphones = h)) }, label = { Text(label) })
        }
    }
    ResponseGraph(t)
    OutlinedButton(onClick = { equalizer = !equalizer }, modifier = Modifier.fillMaxWidth()) {
        Text(if (equalizer) s.hide else s.soundEqualizerTitle)
    }
    if (equalizer) EqualizerControls(t, ::update)
    HorizontalDivider()
    ProfileControls(settings, change)
    TextButton(onClick = { update(AuroraTuning()) }) { Text(s.resetSound) }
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
        FilterChip(!t.parametric, { update(t.copy(parametric = false)) }, { Text(graphic) })
        FilterChip(t.parametric, { update(t.copy(parametric = true)) }, { Text(parametric) })
    }
    if (t.parametric) {
        var index by rememberSaveable { mutableIntStateOf(0) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.bands.forEachIndexed { i, band ->
                FilterChip(index == i, { index = i }, { Text("${i+1} · ${band.hz} Hz") })
            }
        }
        val band = t.bands[index]
        fun edit(hz: Int = band.hz, db: Int = band.db, q: Int = band.qTenths) {
            val bands = t.bands.toMutableList()
            bands[index] = band.copy(hz = hz, db = db, qTenths = q)
            update(t.copy(bands = bands))
        }
        fun hz(x: Int) = (30 * 600.0.pow(x / 1000.0)).roundToInt()
        val x = (1000 * ln(band.hz / 30.0) / ln(600.0)).roundToInt()
        AuroraSlider(s.audioText("Frequency", "Частота", "Fréquence", "주파수"),
            x, 0..1000, 0, { "${if (it == x) band.hz else hz(it)} Hz" }) { edit(hz = hz(it)) }
        AuroraSlider(s.audioText("Gain", "Усиление", "Gain", "게인"),
            band.db, -9..9, 17, { "$it dB" }) { edit(db = it) }
        AuroraSlider("Q", band.qTenths, 3..60, 56, { "%.1f".format(Locale.ROOT, it / 10.0) }) { edit(q = it) }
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
    AuroraSlider(s.audioText("Balance", "Баланс", "Balance", "밸런스"), t.balance, -100..100, 39,
        { if (it == 0) "0" else if (it < 0) "L ${-it}%" else "R $it%" }) { update(t.copy(balance = it)) }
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
    Text(s.audioText("My profiles", "Мои профили", "Mes profils", "내 프로필"), style = MaterialTheme.typography.titleMedium)
    for (profile in a.profiles) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            FilterChip(
                selected = profile.tuning == a.tuning,
                onClick = { change(a.copy(tuning = profile.tuning)) },
                label = { Text(profile.name) }, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { change(a.copy(profiles = a.profiles - profile)) }) { Text(s.delete) }
        }
    }
    if (a.profiles.size < AuroraSettings.MAX_PROFILES) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(32) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(s.audioText("New profile name", "Имя нового профиля", "Nom du nouveau profil", "새 프로필 이름")) },
            trailingIcon = {
                TextButton(enabled = name.isNotBlank() && a.profiles.none { it.name == name.trim() }, onClick = {
                    change(a.saveProfile(name))
                    name = ""
                }) { Text(s.save) }
            },
        )
    }
}
