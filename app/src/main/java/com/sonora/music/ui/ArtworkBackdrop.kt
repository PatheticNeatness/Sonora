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
