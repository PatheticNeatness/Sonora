package com.sonora.music.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.sonora.music.core.ChromeBarEffect
import com.sonora.music.core.ChromeBarTintMode
import com.sonora.music.core.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class ArtworkColorPalette(
    val base: Color,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
) {
    companion object {
        val Default = ArtworkColorPalette(
            base = Color(0xFF12101A),
            primary = Color(0xFF3A2449),
            secondary = Color(0xFF1F3552),
            accent = Color(0xFF5A2A3E),
        )
    }
}

private val paletteCache: MutableMap<String, ArtworkColorPalette> =
    Collections.synchronizedMap(object : LinkedHashMap<String, ArtworkColorPalette>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtworkColorPalette>?): Boolean =
            size > 64
    })

@Composable
fun rememberArtworkPalette(artworkUrl: String?): ArtworkColorPalette {
    val context = LocalContext.current
    val resolved = remember(artworkUrl) { artworkAt(artworkUrl, 128) }
    var palette by remember {
        mutableStateOf(resolved?.let { paletteCache[it] } ?: ArtworkColorPalette.Default)
    }

    LaunchedEffect(resolved) {
        if (resolved.isNullOrBlank()) {
            palette = ArtworkColorPalette.Default
            return@LaunchedEffect
        }
        paletteCache[resolved]?.let { cached ->
            palette = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                val request = ImageRequest.Builder(context)
                    .data(resolved)
                    .size(64)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(request) as? SuccessResult ?: return@runCatching null
                val bitmap = result.image.toBitmap()
                extractPaletteFromBitmap(bitmap)
            }.getOrNull()
        }
        if (extracted != null) {
            paletteCache[resolved] = extracted
            palette = extracted
        }
    }
    return palette
}

private fun extractPaletteFromBitmap(bitmap: Bitmap): ArtworkColorPalette {
    val width = bitmap.width.coerceAtLeast(1)
    val height = bitmap.height.coerceAtLeast(1)
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    return extractPaletteFromArgb(pixels)
}

/**
 * Extracts four harmonious, readable backdrop tones directly from album cover pixels.
 * Uses 12 hue buckets weighted by saturation & mid-tone vibrancy so vivid cover accents shine
 * while clamping luminance to keep white player controls legible.
 */
fun extractPaletteFromArgb(pixels: IntArray): ArtworkColorPalette {
    if (pixels.isEmpty()) return ArtworkColorPalette.Default

    data class Bucket(
        var weightSum: Float = 0f,
        var rSum: Float = 0f,
        var gSum: Float = 0f,
        var bSum: Float = 0f,
        var satSum: Float = 0f,
        var valSum: Float = 0f,
        var count: Int = 0,
    )

    val hueBuckets = Array(12) { Bucket() }
    val neutralBucket = Bucket()
    val hsv = FloatArray(3)
    val step = max(1, pixels.size / 2048)

    var i = 0
    while (i < pixels.size) {
        val argb = pixels[i]
        i += step
        val alpha = (argb ushr 24) and 0xFF
        if (alpha < 128) continue
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        rgbToHsv(r, g, b, hsv)
        val h = hsv[0]
        val s = hsv[1]
        val v = hsv[2]
        if (v < 0.05f) continue

        if (s < 0.14f) {
            val w = 0.25f + 0.5f * (1f - abs(v - 0.45f))
            neutralBucket.weightSum += w
            neutralBucket.rSum += r * w
            neutralBucket.gSum += g * w
            neutralBucket.bSum += b * w
            neutralBucket.satSum += s * w
            neutralBucket.valSum += v * w
            neutralBucket.count++
        } else {
            val bucketIdx = ((h / 30f).toInt()).coerceIn(0, 11)
            val midToneBoost = 1f - abs(v - 0.58f) * 0.7f
            val weight = (0.35f + s * 1.65f) * midToneBoost.coerceAtLeast(0.2f)
            val bucket = hueBuckets[bucketIdx]
            bucket.weightSum += weight
            bucket.rSum += r * weight
            bucket.gSum += g * weight
            bucket.bSum += b * weight
            bucket.satSum += s * weight
            bucket.valSum += v * weight
            bucket.count++
        }
    }

    val ranked = hueBuckets
        .mapIndexed { idx, bucket -> idx to bucket }
        .filter { (_, bucket) -> bucket.count > 0 && bucket.weightSum > 0f }
        .sortedByDescending { (_, bucket) -> bucket.weightSum }

    if (ranked.isEmpty()) {
        // Monochrome or very low-saturation cover: build a refined tonal charcoal gradient.
        val avgV = if (neutralBucket.weightSum > 0f) (neutralBucket.valSum / neutralBucket.weightSum) else 0.3f
        val baseV = (0.08f + avgV * 0.06f).coerceIn(0.07f, 0.14f)
        val midV = (0.18f + avgV * 0.14f).coerceIn(0.16f, 0.34f)
        val hiV = (0.26f + avgV * 0.16f).coerceIn(0.24f, 0.42f)
        return ArtworkColorPalette(
            base = hsvColor(225f, 0.10f, baseV),
            primary = hsvColor(220f, 0.12f, midV),
            secondary = hsvColor(240f, 0.10f, (midV * 0.85f).coerceAtLeast(0.14f)),
            accent = hsvColor(210f, 0.14f, hiV),
        )
    }

    fun bucketToColor(bucket: Bucket, minV: Float, maxV: Float, satBoost: Float = 1.05f): Color {
        val r = (bucket.rSum / bucket.weightSum).coerceIn(0f, 1f)
        val g = (bucket.gSum / bucket.weightSum).coerceIn(0f, 1f)
        val b = (bucket.bSum / bucket.weightSum).coerceIn(0f, 1f)
        val localHsv = FloatArray(3)
        rgbToHsv(r, g, b, localHsv)
        val sat = (localHsv[1] * satBoost).coerceIn(0.22f, 0.84f)
        val value = localHsv[2].coerceIn(minV, maxV)
        return hsvColor(localHsv[0], sat, value)
    }

    val primaryEntry = ranked.first()
    val primaryColor = bucketToColor(primaryEntry.second, minV = 0.28f, maxV = 0.48f, satBoost = 1.08f)

    // Pick a visually distinct secondary hue (at least 2 buckets away if available).
    val secondaryEntry = ranked.drop(1).firstOrNull { (idx, _) ->
        circularBucketDistance(idx, primaryEntry.first) >= 2
    } ?: ranked.getOrNull(1)

    val secondaryColor = if (secondaryEntry != null) {
        bucketToColor(secondaryEntry.second, minV = 0.22f, maxV = 0.44f, satBoost = 1.04f)
    } else {
        shiftHue(primaryColor, deltaHue = 28f, targetV = 0.34f)
    }

    // Pick a third accent hue distinct from both primary and secondary if present.
    val accentEntry = ranked.drop(1).firstOrNull { (idx, _) ->
        idx != secondaryEntry?.first &&
            circularBucketDistance(idx, primaryEntry.first) >= 1 &&
            (secondaryEntry == null || circularBucketDistance(idx, secondaryEntry.first) >= 1)
    }
    val accentColor = if (accentEntry != null) {
        bucketToColor(accentEntry.second, minV = 0.30f, maxV = 0.52f, satBoost = 1.12f)
    } else {
        shiftHue(primaryColor, deltaHue = -26f, targetV = 0.42f)
    }

    val baseColor = bucketToColor(primaryEntry.second, minV = 0.08f, maxV = 0.15f, satBoost = 0.85f)
    return ArtworkColorPalette(
        base = baseColor,
        primary = primaryColor,
        secondary = secondaryColor,
        accent = accentColor,
    )
}

/**
 * Apple Music-style ambient mesh backdrop using colors extracted from the track's album cover.
 * When [animate] is enabled, radial color fields slowly drift and continuously transform within
 * the song cover's extracted color range.
 */
@Composable
fun ArtworkMeshBackground(
    palette: ArtworkColorPalette,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val base by animateColorAsState(palette.base, tween(900), label = "npBgBase")
    val primary by animateColorAsState(palette.primary, tween(900), label = "npBgPrimary")
    val secondary by animateColorAsState(palette.secondary, tween(900), label = "npBgSecondary")
    val accent by animateColorAsState(palette.accent, tween(900), label = "npBgAccent")

    val phaseA: Float
    val phaseB: Float
    val phaseC: Float
    if (animate) {
        val transition = rememberInfiniteTransition(label = "npBgFlow")
        phaseA = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phaseA",
        ).value
        phaseB = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 25_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phaseB",
        ).value
        phaseC = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 33_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phaseC",
        ).value
    } else {
        phaseA = 0.4f
        phaseB = 1.9f
        phaseC = 3.6f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val radius = max(w, h) * 0.85f

        val t1 = (sin(phaseA) * 0.5f + 0.5f)
        val t2 = (sin(phaseB) * 0.5f + 0.5f)
        val t3 = (cos(phaseC) * 0.5f + 0.5f)

        // Slow color transformations staying strictly inside the cover's extracted palette.
        val blob1Color = lerp(primary, accent, t1 * 0.65f)
        val blob2Color = lerp(secondary, primary, t2 * 0.65f)
        val blob3Color = lerp(accent, secondary, t3 * 0.65f)
        val topTint = lerp(base, blob1Color, 0.35f)
        val bottomTint = lerp(base, blob2Color, 0.22f)

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topTint, base, bottomTint),
            ),
        )

        val c1 = Offset(
            x = w * (0.22f + 0.24f * cos(phaseA)),
            y = h * (0.18f + 0.14f * sin(phaseB)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob1Color.copy(alpha = 0.88f), blob1Color.copy(alpha = 0f)),
                center = c1,
                radius = radius,
            ),
            radius = radius,
            center = c1,
        )

        val c2 = Offset(
            x = w * (0.78f + 0.20f * sin(phaseB)),
            y = h * (0.42f + 0.18f * cos(phaseC)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob2Color.copy(alpha = 0.82f), blob2Color.copy(alpha = 0f)),
                center = c2,
                radius = radius * 0.95f,
            ),
            radius = radius * 0.95f,
            center = c2,
        )

        val c3 = Offset(
            x = w * (0.35f + 0.30f * sin(phaseC)),
            y = h * (0.76f + 0.14f * cos(phaseA)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob3Color.copy(alpha = 0.72f), blob3Color.copy(alpha = 0f)),
                center = c3,
                radius = radius * 0.9f,
            ),
            radius = radius * 0.9f,
            center = c3,
        )

        // Subtle scrim guarantees crisp contrast for player text, slider, and queue rows.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.16f),
                    Color.Black.copy(alpha = 0.22f),
                    Color.Black.copy(alpha = 0.42f),
                ),
            ),
        )
    }
}

/**
 * Computes high-contrast foreground & border colors for the miniplayer when tinted by the playing
 * track's artwork palette at [intensityPercent] (0–100%).
 */
internal fun miniPlayerArtworkColors(
    base: ChromeBarColors,
    palette: ArtworkColorPalette,
    enabled: Boolean,
    intensityPercent: Int,
    effect: ChromeBarEffect = ChromeBarEffect.FLUID,
): ChromeBarColors {
    val fraction = if (enabled) intensityPercent.coerceIn(0, 100) / 100f else 0f
    if (fraction <= 0f) return base
    val targetBg = lerp(palette.base, palette.primary, 0.52f)
    val tintScale = when (effect) {
        ChromeBarEffect.GLASS -> 0.72f * fraction
        ChromeBarEffect.COSMOS -> 0.84f * fraction
        ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> fraction
    }
    val blendedBg = lerp(base.container, targetBg, tintScale)
    val baseLum = 0.2126f * base.container.red + 0.7152f * base.container.green + 0.0722f * base.container.blue
    val blendedLum = 0.2126f * blendedBg.red + 0.7152f * blendedBg.green + 0.0722f * blendedBg.blue
    val effectiveLum = when (effect) {
        ChromeBarEffect.GLASS -> if (baseLum > 0.5f) {
            (blendedLum + 0.14f * fraction).coerceAtMost(1f)
        } else {
            (blendedLum + 0.04f * fraction).coerceAtMost(1f)
        }
        ChromeBarEffect.COSMOS -> (blendedLum - 0.12f * fraction).coerceAtLeast(0f)
        ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> blendedLum
    }
    val useLightText = effectiveLum < 0.44f
    val content = when {
        useLightText && baseLum < 0.44f -> lerp(base.content, Color.White, fraction)
        useLightText -> Color.White
        else -> base.content
    }
    val secondary = when {
        useLightText && baseLum < 0.44f -> lerp(base.secondaryContent, Color.White.copy(alpha = 0.78f), fraction)
        useLightText -> Color.White.copy(alpha = 0.78f)
        else -> base.secondaryContent
    }
    val borderTint = lerp(palette.primary, palette.accent, 0.5f)
    return ChromeBarColors(
        container = blendedBg,
        content = content,
        secondaryContent = secondary,
        border = borderTint.copy(alpha = 0.14f + 0.26f * fraction),
    )
}

/**
 * Computes the optional configurable outline (`widthDp to Color`) around the floating miniplayer,
 * adapting cleanly across Surface, Dynamic Theme, and Song Artwork modes.
 */
internal fun miniPlayerOutlineBorder(
    enabled: Boolean,
    intensityPercent: Int,
    tintMode: ChromeBarTintMode,
    scheme: ColorScheme,
    palette: ArtworkColorPalette,
    artworkActive: Boolean,
): Pair<Float, Color>? {
    if (!enabled || intensityPercent <= 0) return null
    val fraction = intensityPercent.coerceIn(0, 100) / 100f
    val widthDp = 1.0f + 0.75f * fraction
    val color = when {
        artworkActive -> lerp(lerp(palette.primary, palette.accent, 0.5f), Color.White, 0.48f)
            .copy(alpha = 0.18f + 0.54f * fraction)
        tintMode == ChromeBarTintMode.THEME -> scheme.primary.copy(alpha = 0.18f + 0.52f * fraction)
        else -> lerp(scheme.outlineVariant, scheme.primary, 0.35f).copy(alpha = 0.22f + 0.54f * fraction)
    }
    return widthDp to color
}

/**
 * Computes selected pill background & foreground colors for the floating bottom navigation capsule
 * when extended with the playing song's artwork tones so the active tab stays harmonious & legible.
 */
internal fun bottomBarActivePillColors(
    scheme: ColorScheme,
    baseContainer: Color,
    palette: ArtworkColorPalette,
    artworkActive: Boolean,
    intensityPercent: Int,
    effect: ChromeBarEffect = ChromeBarEffect.FLUID,
): Pair<Color, Color> {
    if (!artworkActive || intensityPercent <= 0) return scheme.primary to scheme.onPrimary
    val fraction = intensityPercent.coerceIn(0, 100) / 100f
    val targetBg = lerp(palette.base, palette.primary, 0.52f)
    val tintScale = when (effect) {
        ChromeBarEffect.GLASS -> 0.72f * fraction
        ChromeBarEffect.COSMOS -> 0.84f * fraction
        ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> fraction
    }
    val blendedBg = lerp(baseContainer, targetBg, tintScale)
    val baseLum = 0.2126f * baseContainer.red + 0.7152f * baseContainer.green + 0.0722f * baseContainer.blue
    val blendedLum = 0.2126f * blendedBg.red + 0.7152f * blendedBg.green + 0.0722f * blendedBg.blue
    val effectiveLum = when (effect) {
        ChromeBarEffect.GLASS -> if (baseLum > 0.5f) (blendedLum + 0.14f * fraction).coerceAtMost(1f) else blendedLum
        ChromeBarEffect.COSMOS -> (blendedLum - 0.12f * fraction).coerceAtLeast(0f)
        ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> blendedLum
    }
    return if (effectiveLum < 0.44f) {
        val pillTint = lerp(lerp(palette.accent, palette.primary, 0.4f), Color.White, 0.38f)
            .copy(alpha = 0.26f + 0.14f * fraction)
        pillTint to Color.White
    } else {
        scheme.primary to scheme.onPrimary
    }
}

/**
 * Compact Apple Music-style ambient mesh background tailored for floating bars (miniplayer &
 * bottom navigation pill). Blends from [baseContainer] toward the cover's extracted [palette]
 * according to [intensity] (0f..1f), animates smoothly in draw phase when [animate] is true,
 * and supports optional visual [effect] styles (Ambient, Glass, Space, Depth).
 */
@Composable
fun MiniPlayerArtworkBackground(
    palette: ArtworkColorPalette,
    baseContainer: Color,
    intensity: Float,
    animate: Boolean,
    modifier: Modifier = Modifier,
    effect: ChromeBarEffect = ChromeBarEffect.FLUID,
) {
    val clamped = intensity.coerceIn(0f, 1f)
    val base by animateColorAsState(palette.base, tween(650), label = "miniBgBase")
    val primary by animateColorAsState(palette.primary, tween(650), label = "miniBgPrimary")
    val secondary by animateColorAsState(palette.secondary, tween(650), label = "miniBgSecondary")
    val accent by animateColorAsState(palette.accent, tween(650), label = "miniBgAccent")

    // Read infinite transition states inside Canvas draw phase so motion is silky 60-120 FPS
    // without triggering Compose recomposition on every frame, sharing one transition per bar.
    val transition = if (animate && clamped > 0.001f) rememberInfiniteTransition(label = "miniBgFlow") else null
    val phaseAState = transition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "miniPhaseA",
    )
    val phaseBState = transition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "miniPhaseB",
    )
    val phaseCState = transition?.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "miniPhaseC",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val baseAlpha = when (effect) {
            ChromeBarEffect.GLASS -> 0.50f
            ChromeBarEffect.COSMOS -> 0.64f
            ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> 1f
        }
        drawRect(color = baseContainer.copy(alpha = baseAlpha))
        if (clamped <= 0.001f) return@Canvas

        val phaseA = phaseAState?.value ?: 0.55f
        val phaseB = phaseBState?.value ?: 2.15f
        val phaseC = phaseCState?.value ?: 1.25f

        val w = size.width
        val h = size.height
        val t1 = sin(phaseA) * 0.5f + 0.5f
        val t2 = cos(phaseB) * 0.5f + 0.5f
        val t3 = sin(phaseC) * 0.5f + 0.5f

        val tintScale = when (effect) {
            ChromeBarEffect.GLASS -> 0.72f * clamped
            ChromeBarEffect.COSMOS -> 0.84f * clamped
            ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> clamped
        }

        val livelyAccent = lerp(accent, Color.White, 0.16f)
        val livelyPrimary = lerp(primary, Color.White, 0.08f)
        val blob1Color = lerp(livelyPrimary, livelyAccent, t1 * 0.80f)
        val blob2Color = lerp(secondary, livelyPrimary, t2 * 0.75f)
        val blob3Color = lerp(livelyAccent, secondary, t3 * 0.70f)

        val leftTint = lerp(base, blob1Color, 0.44f).copy(alpha = tintScale)
        val midTint = lerp(base, secondary, 0.30f).copy(alpha = tintScale)
        val rightTint = lerp(base, blob2Color, 0.42f).copy(alpha = tintScale)

        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(leftTint, midTint, rightTint),
            ),
        )

        // Sweeping luminous pools sized tightly enough that drift is unmistakably visible on a bar.
        val r1 = max(w * 0.42f, h * 1.45f)
        val c1 = Offset(
            x = w * (0.50f + 0.40f * cos(phaseA)),
            y = h * (0.45f + 0.38f * sin(phaseB)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob1Color.copy(alpha = 0.90f * tintScale), blob1Color.copy(alpha = 0f)),
                center = c1,
                radius = r1,
            ),
            radius = r1,
            center = c1,
        )

        val r2 = max(w * 0.38f, h * 1.35f)
        val c2 = Offset(
            x = w * (0.50f - 0.38f * sin(phaseB)),
            y = h * (0.55f - 0.35f * cos(phaseA)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blob2Color.copy(alpha = 0.85f * tintScale), blob2Color.copy(alpha = 0f)),
                center = c2,
                radius = r2,
            ),
            radius = r2,
            center = c2,
        )

        when (effect) {
            ChromeBarEffect.FLUID -> {
                val r3 = max(w * 0.30f, h * 1.1f)
                val c3 = Offset(
                    x = w * (0.50f + 0.34f * sin(phaseC)),
                    y = h * (0.50f + 0.30f * cos(phaseC)),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(blob3Color.copy(alpha = 0.58f * tintScale), blob3Color.copy(alpha = 0f)),
                        center = c3,
                        radius = r3,
                    ),
                    radius = r3,
                    center = c3,
                )
                drawRect(color = Color.Black.copy(alpha = 0.14f * clamped))
            }
            ChromeBarEffect.GLASS -> {
                // Soft top specular glass sheen + gliding diagonal reflection highlight.
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.24f * clamped),
                        0.42f to Color.White.copy(alpha = 0.05f * clamped),
                        1f to Color.Black.copy(alpha = 0.16f * clamped),
                    ),
                )
                val sheenX = w * (0.50f + 0.48f * cos(phaseC))
                val sheenRadius = max(w * 0.34f, h * 1.3f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.22f * clamped), Color.Transparent),
                        center = Offset(sheenX, h * 0.12f),
                        radius = sheenRadius,
                    ),
                    radius = sheenRadius,
                    center = Offset(sheenX, h * 0.12f),
                )
            }
            ChromeBarEffect.COSMOS -> {
                // Deep cosmic wash + gently drifting & twinkling cover-tinted starlight particles.
                drawRect(color = Color(0xFF060410).copy(alpha = 0.26f * clamped))
                val starTint = lerp(Color.White, livelyAccent, 0.28f)
                val starCount = 18
                for (i in 0 until starCount) {
                    val seedX = ((i * 73 + 19) % 100) / 100f
                    val seedY = ((i * 41 + 13) % 86 + 7) / 100f
                    val speed = 0.08f + (i % 3) * 0.04f
                    val drift = (phaseC / (2f * PI.toFloat())) * speed
                    val x = ((seedX + drift) % 1f) * w
                    val y = seedY * h + sin(phaseB + i * 0.9f) * (h * 0.04f)
                    val twinkle = (sin(phaseA * 1.4f + i * 1.7f) * 0.5f + 0.5f)
                    val radius = (1.1f + (i % 3) * 0.65f) * density
                    val alpha = (0.18f + 0.64f * twinkle) * clamped
                    drawCircle(
                        color = starTint.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(x, y),
                    )
                }
            }
            ChromeBarEffect.DEPTH -> {
                // Counter-moving foreground parallax highlight + sculpted 3D bevel & inner shadow.
                val causticR = max(w * 0.36f, h * 1.45f)
                val causticCenter = Offset(
                    x = w * (0.50f - 0.42f * cos(phaseA)),
                    y = h * (0.20f + 0.25f * sin(phaseC)),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lerp(livelyAccent, Color.White, 0.32f).copy(alpha = 0.52f * clamped),
                            Color.Transparent,
                        ),
                        center = causticCenter,
                        radius = causticR,
                    ),
                    radius = causticR,
                    center = causticCenter,
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.20f * clamped),
                        0.18f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.12f * clamped),
                        1f to Color.Black.copy(alpha = 0.42f * clamped),
                    ),
                )
            }
        }
    }
}

private fun circularBucketDistance(a: Int, b: Int): Int {
    val diff = abs(a - b)
    return min(diff, 12 - diff)
}

private fun shiftHue(color: Color, deltaHue: Float, targetV: Float): Color {
    val argb = color.toArgb()
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val hsv = FloatArray(3)
    rgbToHsv(r, g, b, hsv)
    val newHue = ((hsv[0] + deltaHue) % 360f + 360f) % 360f
    return hsvColor(newHue, hsv[1].coerceIn(0.24f, 0.80f), targetV.coerceIn(0.16f, 0.50f))
}

private fun rgbToHsv(r: Float, g: Float, b: Float, out: FloatArray) {
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val h = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    out[0] = (h + 360f) % 360f
    out[1] = if (maxC == 0f) 0f else delta / maxC
    out[2] = maxC
}

private fun hsvColor(hue: Float, saturation: Float, value: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}
