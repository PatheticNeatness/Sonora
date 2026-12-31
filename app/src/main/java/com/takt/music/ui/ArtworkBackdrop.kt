package com.takt.music.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.takt.music.core.ChromeBarEffect
import com.takt.music.core.ChromeBarTintMode
import com.takt.music.core.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

data class ArtworkColorPalette(
    val base: Color,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val mainField: ArtworkField = ArtworkField(0.5f, Offset(0.3f, 0.3f)),
    val secondField: ArtworkField = ArtworkField(0.3f, Offset(0.7f, 0.5f)),
    val accentField: ArtworkField = ArtworkField(0.2f, Offset(0.4f, 0.8f)),
    val motion: Float = 1f,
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

// Coalesce concurrent requests from the player and both bars without holding a JVM lock across IO.
private val paletteLocks = Array(16) { Mutex() }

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
        palette = paletteCache[resolved] ?: withContext(Dispatchers.IO) {
            paletteLocks[resolved.hashCode() and 15].withLock {
                paletteCache[resolved] ?: runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(resolved)
                        .size(64)
                        .allowHardware(false)
                        .build()
                    val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                        ?: return@runCatching null
                    extractPaletteFromBitmap(result.image.toBitmap()).also { paletteCache[resolved] = it }
                }.getOrNull()
            }
        } ?: ArtworkColorPalette.Default
    }
    return palette
}

private fun extractPaletteFromBitmap(bitmap: Bitmap): ArtworkColorPalette {
    val width = bitmap.width.coerceAtLeast(1)
    val height = bitmap.height.coerceAtLeast(1)
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    return extractPaletteFromArgb(pixels, width)
}

@Composable
private fun animatedField(field: ArtworkField, duration: Int): ArtworkField {
    val coverage by animateFloatAsState(field.coverage, tween(duration), label = "coverArea")
    val center by animateOffsetAsState(field.center, tween(duration), label = "coverPosition")
    return ArtworkField(coverage, center)
}

// A cover with one large color still needs visible motion. Keep the travel independent
// of accent coverage and create contrast using a lighter shade of the dominant color.
internal fun artworkTravel(motion: Float) = 0.72f + 0.28f * motion.coerceIn(0f, 1f)

internal fun artworkHighlight(primary: Color): Color {
    val lift = ((0.15f - primary.luminance()) * 1.65f).coerceIn(0f, 0.22f)
    return lerp(primary, Color.White, lift)
}

internal fun barLightCenter(phase: Float, motion: Float) =
    0.5f + 0.43f * artworkTravel(motion) * sin(phase)

// Each bar samples its own timing once. Mixing the three cycles gives smooth variations
// in speed and direction without generating random coordinates on every frame.
internal class BarFlow(random: Random = Random.Default) {
    val lightMs = random.nextInt(10_800, 13_601)
    val poolMs = random.nextInt(15_300, 19_701)
    val tiltMs = random.nextInt(22_500, 29_501)
    private val start = random.nextFloat() * 2f * PI.toFloat()
    private val offset = random.nextFloat() * 2f * PI.toFloat()

    fun light(a: Float, b: Float, c: Float) = a + start + 0.46f * sin(b + offset) + 0.24f * cos(c)
    fun pool(b: Float, c: Float) = b + offset + 0.55f * sin(c + start)
    fun tilt(c: Float) = c + start - offset
}

internal fun playerLightPosition(a: Float, b: Float, lower: Boolean): Offset =
    if (lower) Offset(0.5f + 0.45f * sin(a + 0.38f * cos(b)), 0.75f + 0.11f * sin(b))
    else Offset(0.5f + 0.47f * cos(b + 0.42f * sin(a)), 0.09f + 0.065f * cos(a))

// Keep the dominant light visible above and below the artwork regardless of the
// source image's centroid. The smaller accent fields still follow cover geometry.
private fun DrawScope.drawPlayerLight(position: Offset, radius: Float, color: Color) {
    val center = Offset(position.x * size.width, position.y * size.height)
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = 0.96f),
            0.35f to color.copy(alpha = 0.68f),
            1f to color.copy(alpha = 0f),
            center = center,
            radius = radius,
        ),
        center = center,
        radius = radius,
    )
}

private fun DrawScope.drawArtworkField(
    field: ArtworkField,
    color: Color,
    radius: Float,
    opacity: Float,
    drift: Offset,
    home: Offset = Offset(0.5f, 0.5f),
) {
    if (field.coverage <= 0f || opacity <= 0f) return
    val position = home * 0.55f + field.center * 0.45f + drift
    val center = Offset(position.x * size.width, position.y * size.height)
    val r = radius * field.radiusScale
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = opacity * field.influence), color.copy(alpha = 0f)),
            center = center,
            radius = r,
        ),
        radius = r,
        center = center,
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
    val first = animatedField(palette.mainField, 900)
    val second = animatedField(palette.secondField, 900)
    val third = animatedField(palette.accentField, 900)
    val motion by animateFloatAsState(palette.motion, tween(900), label = "npBgMotion")

    val highlight = remember(primary) { artworkHighlight(primary) }
    val transition = if (animate) rememberInfiniteTransition(label = "npBgFlow") else null
    val phaseAState = transition?.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(11_600, easing = LinearEasing)), label = "phaseA",
    )
    val phaseBState = transition?.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(15_700, easing = LinearEasing)), label = "phaseB",
    )
    val phaseCState = transition?.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(23_300, easing = LinearEasing)), label = "phaseC",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val phaseA = phaseAState?.value ?: 0.4f
        val phaseB = phaseBState?.value ?: 1.9f
        val phaseC = phaseCState?.value ?: 3.6f
        val w = size.width
        val h = size.height
        val radius = max(w, h) * 0.85f

        val t1 = (sin(phaseA) * 0.5f + 0.5f)
        val t2 = (sin(phaseB) * 0.5f + 0.5f)
        val t3 = (cos(phaseC) * 0.5f + 0.5f)

        // Compose lerp interpolates in OKLab. Keep the two broad washes tied to the dominant hue.
        val travel = if (animate) artworkTravel(motion) else motion
        val blob1Color = if (animate) lerp(highlight, primary, t1 * 0.6f) else lerp(primary, base, t1 * 0.26f)
        val blob2Color = lerp(secondary, primary, t2 * 0.35f)
        val blob3Color = lerp(accent, primary, t3 * 0.30f)
        val topTint = lerp(base, blob1Color, 0.35f)
        val bottomTint = lerp(base, primary, 0.22f)

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topTint, base, bottomTint),
            ),
        )

        drawArtworkField(first, blob1Color, radius, 0.88f,
            Offset(0.24f * cos(phaseA), 0.14f * sin(phaseB)) * travel, Offset(0.22f, 0.18f))
        drawArtworkField(second, blob2Color, radius, 0.82f,
            Offset(0.20f * sin(phaseB), 0.18f * cos(phaseC)) * travel, Offset(0.78f, 0.42f))
        drawArtworkField(third, blob3Color, radius, 0.72f,
            Offset(0.30f * sin(phaseC), 0.14f * cos(phaseA)) * travel, Offset(0.35f, 0.76f))

        if (animate) {
            val spread = minOf(w, h) * 0.48f
            drawPlayerLight(playerLightPosition(phaseA, phaseB, lower = false),
                spread * (0.86f + 0.24f * t3), highlight)
            drawPlayerLight(playerLightPosition(phaseA, phaseC, lower = true),
                spread * (1.22f - 0.28f * t2), highlight)
        }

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
    val borderTint = lerp(palette.primary, palette.accent, 0.5f * palette.accentField.influence)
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
        artworkActive -> lerp(lerp(palette.primary, palette.accent, 0.5f * palette.accentField.influence), Color.White, 0.48f)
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
        val pillTint = lerp(lerp(palette.primary, palette.accent, 0.6f * palette.accentField.influence), Color.White, 0.38f)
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
    val first = animatedField(palette.mainField, 650)
    val second = animatedField(palette.secondField, 650)
    val third = animatedField(palette.accentField, 650)
    val motion by animateFloatAsState(palette.motion, tween(650), label = "miniBgMotion")

    val highlight = remember(primary) { artworkHighlight(primary) }

    // Read infinite transition states inside Canvas draw phase so motion is silky 60-120 FPS
    // without triggering Compose recomposition on every frame, sharing one transition per bar.
    val transition = if (animate && clamped > 0.001f) rememberInfiniteTransition(label = "miniBgFlow") else null
    val flow = remember { BarFlow() }
    val phaseAState = transition?.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(flow.lightMs, easing = LinearEasing)), label = "miniPhaseA",
    )
    val phaseBState = transition?.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(flow.poolMs, easing = LinearEasing)), label = "miniPhaseB",
    )
    val phaseCState = transition?.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(flow.tiltMs, easing = LinearEasing)), label = "miniPhaseC",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val baseAlpha = when (effect) {
            ChromeBarEffect.GLASS -> 0.50f
            ChromeBarEffect.COSMOS -> 0.64f
            ChromeBarEffect.FLUID, ChromeBarEffect.DEPTH -> 1f
        }
        drawRect(color = baseContainer.copy(alpha = baseAlpha))
        if (clamped <= 0.001f) return@Canvas

        val a = phaseAState?.value ?: 0f
        val b = phaseBState?.value ?: 0f
        val c = phaseCState?.value ?: 0f
        val phaseA = if (animate) flow.light(a, b, c) else 0.55f
        val phaseB = if (animate) flow.pool(b, c) else 2.15f
        val phaseC = if (animate) flow.tilt(c) else 1.25f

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
        val travel = if (animate) artworkTravel(motion) else motion
        val blob1Color = if (animate) lerp(highlight, primary, t2 * 0.45f)
            else lerp(livelyPrimary, base, t1 * 0.32f)
        val blob2Color = lerp(secondary, livelyPrimary, t2 * 0.75f)
        val blob3Color = lerp(livelyAccent, livelyPrimary, t3 * 0.35f)

        if (animate) {
            // A broad light band traverses the full height of narrow bars, even for
            // monochrome covers. The tint slider still controls the entire wash.
            val center = Offset(w * barLightCenter(phaseA, motion), h * 0.5f)
            val span = w * (0.28f + 0.14f * t3)
            val axis = Offset(span, span * 0.65f * cos(phaseC))
            val shade = lerp(base, primary, 0.16f).copy(alpha = tintScale)
            val shoulder = lerp(base, primary, 0.55f).copy(alpha = tintScale)
            drawRect(brush = Brush.linearGradient(
                0f to shade,
                0.24f to shoulder,
                0.5f to blob1Color.copy(alpha = tintScale),
                (0.68f + 0.16f * t2) to shoulder,
                1f to shade,
                start = center - axis,
                end = center + axis,
            ))
        } else {
            val leftTint = lerp(base, blob1Color, 0.44f).copy(alpha = tintScale)
            val midTint = lerp(base, primary, 0.30f).copy(alpha = tintScale)
            val rightTint = lerp(base, livelyPrimary, 0.42f).copy(alpha = tintScale)

            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(leftTint, midTint, rightTint),
                ),
            )
        }

        // A second, slower moving pool keeps the background alive at the turnarounds.
        val drift = if (animate) Offset(0.39f * cos(phaseB), 0.32f * sin(phaseC))
            else Offset(0.40f * cos(phaseA), 0.38f * sin(phaseB))
        drawArtworkField(first, blob1Color, max(w * 0.42f, h * 1.45f), 0.90f * tintScale, drift * travel)
        drawArtworkField(second, blob2Color, max(w * 0.38f, h * 1.35f), 0.85f * tintScale,
            Offset(-0.38f * sin(phaseB), -0.35f * cos(phaseA)) * motion)
        drawArtworkField(third, blob3Color, max(w * 0.30f, h * 1.1f), 0.58f * tintScale,
            Offset(0.34f * sin(phaseC), 0.30f * cos(phaseC)) * motion)

        when (effect) {
            ChromeBarEffect.FLUID -> {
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
                val sheenX = w * (0.50f + 0.48f * travel * cos(phaseC))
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
                    val speed = motion * (0.08f + (i % 3) * 0.04f)
                    val drift = sin(phaseC + i) * speed
                    val x = ((seedX + drift + 1f) % 1f) * w
                    val y = seedY * h + sin(phaseB + i * 0.9f) * (h * 0.04f)
                    val twinkle = (sin(phaseA + i * 1.7f) * 0.5f + 0.5f)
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
                    x = w * (0.50f - 0.42f * travel * cos(phaseA)),
                    y = h * (0.20f + 0.25f * motion * sin(phaseC)),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lerp(livelyPrimary, Color.White, 0.32f).copy(alpha = 0.38f * clamped),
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
