package com.sonora.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sonora.music.core.PlayerProgressBarStyle
import com.sonora.music.playback.AudioTailKind
import com.sonora.music.playback.CrossfadeUiState
import com.sonora.music.playback.TailNoiseOverlay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val WAVEFORM_PROFILE = floatArrayOf(
    0.26f, 0.42f, 0.68f, 0.52f, 0.84f, 0.96f, 0.60f, 0.38f, 0.72f, 0.90f,
    0.76f, 0.44f, 0.32f, 0.64f, 0.88f, 0.98f, 0.74f, 0.56f, 0.40f, 0.80f,
    0.92f, 0.66f, 0.48f, 0.34f, 0.70f, 0.86f, 0.95f, 0.62f, 0.46f, 0.78f,
    0.58f, 0.36f,
)

internal fun progressTailAccentColor(kind: AudioTailKind, onDarkSurface: Boolean): Color = when (kind) {
    AudioTailKind.WHITE_NOISE -> if (onDarkSurface) Color(0xFFFFB74D) else Color(0xFFE07A00)
    AudioTailKind.SILENCE -> if (onDarkSurface) Color(0xFF90CAF9) else Color(0xFF4A78B5)
    AudioTailKind.NONE -> Color.Transparent
}

internal fun progressCrossfadeAccentColor(progress: Float, onDarkSurface: Boolean): Color {
    val p = progress.coerceIn(0f, 1f)
    val start = if (onDarkSurface) Color(0xFF5CE1E6) else Color(0xFF00897B)
    val end = if (onDarkSurface) Color(0xFFC58BFF) else Color(0xFF7E57C2)
    return lerp(start, end, p)
}

internal fun progressCrossfadeSecondaryColor(onDarkSurface: Boolean): Color =
    if (onDarkSurface) Color(0xFFC58BFF) else Color(0xFF7E57C2)

internal fun progressCrossfadePrimaryColor(onDarkSurface: Boolean): Color =
    if (onDarkSurface) Color(0xFF5CE1E6) else Color(0xFF00897B)

@Composable
internal fun rememberTransitionAwareActiveColor(
    baseColor: Color,
    tailNoise: TailNoiseOverlay,
    crossfade: CrossfadeUiState,
    onDarkSurface: Boolean,
): Color {
    val target = when {
        crossfade.active -> progressCrossfadeAccentColor(crossfade.progress, onDarkSurface)
        tailNoise.activeNow && tailNoise.kind != AudioTailKind.NONE ->
            lerp(baseColor, progressTailAccentColor(tailNoise.kind, onDarkSurface), 0.76f)
        else -> baseColor
    }
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "progressTransitionActiveColor",
    )
    return animated
}

/**
 * Convenience overload for static previews (e.g. Settings).
 */
@Composable
fun ProgressBarVisual(
    style: PlayerProgressBarStyle,
    fraction: Float,
    isPlaying: Boolean,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    ProgressBarVisual(
        style = style,
        progress = { fraction },
        isPlaying = isPlaying,
        activeColor = activeColor,
        trackColor = trackColor,
        modifier = modifier,
    )
}

/**
 * Shared visual renderer for every player progress bar style. Reads [progress] and animation
 * phases inside the draw phase so playback progress glides smoothly at 60–120 FPS without
 * per-frame recompositions. Supports trailing silence/white-noise region indicators and
 * animated crossfade color/shimmer transitions.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProgressBarVisual(
    style: PlayerProgressBarStyle,
    progress: () -> Float,
    isPlaying: Boolean,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    tailNoise: TailNoiseOverlay = TailNoiseOverlay(),
    crossfade: CrossfadeUiState = CrossfadeUiState(),
    onDarkSurface: Boolean = true,
) {
    val effectiveActiveColor = rememberTransitionAwareActiveColor(
        baseColor = activeColor,
        tailNoise = tailNoise,
        crossfade = crossfade,
        onDarkSurface = onDarkSurface,
    )
    val noiseStart = tailNoise.startFraction?.takeIf { tailNoise.hasHighlight }
    val noiseEnd = tailNoise.endFraction
    val tailAccent = progressTailAccentColor(tailNoise.kind, onDarkSurface)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (style) {
            PlayerProgressBarStyle.WAVY -> {
                val waveAmplitude = animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    label = "progressWaveAmplitude",
                )
                LinearWavyProgressIndicator(
                    progress = { progress().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = effectiveActiveColor,
                    trackColor = trackColor,
                    amplitude = { waveAmplitude.value },
                )
            }
            PlayerProgressBarStyle.LINEAR -> LinearProgressIndicator(
                progress = { progress().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = effectiveActiveColor,
                trackColor = trackColor,
            )
            PlayerProgressBarStyle.BOLD -> Canvas(
                modifier = Modifier.fillMaxWidth().height(24.dp),
            ) {
                val safeFraction = progress().coerceIn(0f, 1f)
                val stroke = 9.dp.toPx()
                val thumbRadius = 8.5.dp.toPx()
                val pad = thumbRadius + 2.dp.toPx()
                val y = size.height / 2f
                val startX = pad
                val endX = size.width - pad
                val span = (endX - startX).coerceAtLeast(1f)
                val activeX = startX + span * safeFraction
                drawLine(
                    color = trackColor,
                    start = Offset(startX, y),
                    end = Offset(endX, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                if (noiseStart != null) {
                    val nx1 = startX + span * noiseStart.coerceIn(0f, 1f)
                    val nx2 = startX + span * noiseEnd.coerceIn(noiseStart, 1f)
                    drawLine(
                        color = tailAccent.copy(alpha = if (tailNoise.activeNow) 0.55f else 0.36f),
                        start = Offset(nx1, y),
                        end = Offset(nx2, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
                if (activeX > startX) {
                    drawLine(
                        color = effectiveActiveColor,
                        start = Offset(startX, y),
                        end = Offset(activeX, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color = effectiveActiveColor, radius = thumbRadius, center = Offset(activeX, y))
            }
            PlayerProgressBarStyle.SEGMENTED -> Canvas(
                modifier = Modifier.fillMaxWidth().height(24.dp),
            ) {
                val safeFraction = progress().coerceIn(0f, 1f)
                val segments = 20
                val gap = 2.5.dp.toPx()
                val segHeight = 6.dp.toPx()
                val top = (size.height - segHeight) / 2f
                val segWidth = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(1f)
                val corner = CornerRadius(segHeight / 2f, segHeight / 2f)
                val cursor = safeFraction * segments
                for (index in 0 until segments) {
                    val fill = (cursor - index).coerceIn(0f, 1f)
                    val segMidFrac = (index + 0.5f) / segments
                    val inNoise = noiseStart != null && segMidFrac >= noiseStart && segMidFrac <= noiseEnd
                    val baseTrack = if (inNoise) {
                        lerp(trackColor, tailAccent, if (tailNoise.activeNow) 0.58f else 0.42f)
                    } else trackColor
                    val segActive = if (inNoise && !crossfade.active) tailAccent else effectiveActiveColor
                    val x = index * (segWidth + gap)
                    drawRoundRect(
                        color = lerp(baseTrack, segActive, fill),
                        topLeft = Offset(x, top),
                        size = Size(segWidth, segHeight),
                        cornerRadius = corner,
                    )
                }
            }
            PlayerProgressBarStyle.DOTTED -> Canvas(
                modifier = Modifier.fillMaxWidth().height(24.dp),
            ) {
                val safeFraction = progress().coerceIn(0f, 1f)
                val dots = 22
                val smallRadius = 2.2.dp.toPx()
                val bigRadius = 3.4.dp.toPx()
                val pad = bigRadius + 1.dp.toPx()
                val y = size.height / 2f
                val spacing = (size.width - pad * 2f) / (dots - 1).coerceAtLeast(1)
                val cursor = safeFraction * dots
                for (index in 0 until dots) {
                    val fill = (cursor - index).coerceIn(0f, 1f)
                    val dotFrac = index.toFloat() / (dots - 1).coerceAtLeast(1)
                    val inNoise = noiseStart != null && dotFrac >= noiseStart && dotFrac <= noiseEnd
                    val baseTrack = if (inNoise) {
                        lerp(trackColor, tailAccent, if (tailNoise.activeNow) 0.65f else 0.48f)
                    } else trackColor
                    val dotActive = if (inNoise && !crossfade.active) tailAccent else effectiveActiveColor
                    drawCircle(
                        color = lerp(baseTrack, dotActive, fill),
                        radius = smallRadius + (bigRadius - smallRadius) * fill,
                        center = Offset(pad + spacing * index, y),
                    )
                }
            }
            PlayerProgressBarStyle.WAVEFORM -> {
                val livePulse = animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    label = "waveformLivePulse",
                )
                val phaseState = rememberPhaseState(isPlaying, durationMillis = 1400, label = "waveformPhase")
                Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                    val safeFraction = progress().coerceIn(0f, 1f)
                    val phase = phaseState.value
                    val pulse = livePulse.value
                    val count = WAVEFORM_PROFILE.size
                    val pad = 4.dp.toPx()
                    val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
                    val step = usableWidth / count
                    val barWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
                    val centerY = size.height / 2f
                    val maxHalf = size.height * 0.44f
                    val activeX = pad + usableWidth * safeFraction
                    val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

                    for (i in 0 until count) {
                        val cx = pad + step * (i + 0.5f)
                        val barFrac = (i + 0.5f) / count
                        val inNoise = noiseStart != null && barFrac >= noiseStart && barFrac <= noiseEnd
                        val barLeft = cx - barWidth / 2f
                        val barFill = ((activeX - barLeft) / barWidth).coerceIn(0f, 1f)
                        val distToHead = abs(cx - activeX) / usableWidth
                        val headBoost = if (distToHead < 0.09f) {
                            (1f - distToHead / 0.09f) * 0.16f * pulse *
                                (0.5f + 0.5f * sin(phase + i * 0.7f))
                        } else 0f
                        val baseAmp = if (inNoise) {
                            if (tailNoise.kind == AudioTailKind.WHITE_NOISE) {
                                0.22f + 0.14f * abs(sin(phase * 3.1f + i * 2.7f))
                            } else 0.18f
                        } else {
                            WAVEFORM_PROFILE[i]
                        }
                        val amp = (baseAmp + headBoost).coerceIn(0.16f, 1f)
                        val barHeight = (maxHalf * 2f * amp).coerceAtLeast(barWidth)
                        val baseTrack = if (inNoise) {
                            lerp(trackColor, tailAccent, if (tailNoise.activeNow) 0.62f else 0.45f)
                        } else trackColor
                        val barActive = if (inNoise && !crossfade.active) tailAccent else effectiveActiveColor
                        drawRoundRect(
                            color = lerp(baseTrack, barActive, barFill),
                            topLeft = Offset(barLeft, centerY - barHeight / 2f),
                            size = Size(barWidth, barHeight),
                            cornerRadius = radius,
                        )
                    }
                    // Crisp playhead needle
                    val needleWidth = 2.4.dp.toPx()
                    drawRoundRect(
                        color = effectiveActiveColor,
                        topLeft = Offset(activeX - needleWidth / 2f, size.height * 0.06f),
                        size = Size(needleWidth, size.height * 0.88f),
                        cornerRadius = CornerRadius(needleWidth / 2f, needleWidth / 2f),
                    )
                }
            }
            PlayerProgressBarStyle.CAPSULE -> {
                val trackClip = remember { Path() }
                Canvas(
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                ) {
                    val safeFraction = progress().coerceIn(0f, 1f)
                    val trackHeight = 11.dp.toPx()
                    val top = (size.height - trackHeight) / 2f
                    val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, top),
                        size = Size(size.width, trackHeight),
                        cornerRadius = corner,
                    )
                    trackClip.reset()
                    trackClip.addRoundRect(
                        RoundRect(
                            rect = Rect(0f, top, size.width, top + trackHeight),
                            cornerRadius = corner,
                        ),
                    )
                    clipPath(trackClip) {
                        if (noiseStart != null) {
                            val nx1 = size.width * noiseStart.coerceIn(0f, 1f)
                            val nx2 = size.width * noiseEnd.coerceIn(noiseStart, 1f)
                            drawRect(
                                color = tailAccent.copy(alpha = if (tailNoise.activeNow) 0.48f else 0.30f),
                                topLeft = Offset(nx1, top),
                                size = Size((nx2 - nx1).coerceAtLeast(1f), trackHeight),
                            )
                        }
                        val fillWidth = size.width * safeFraction
                        if (fillWidth > 0.5f) {
                            drawRoundRect(
                                color = effectiveActiveColor,
                                topLeft = Offset(0f, top),
                                size = Size(fillWidth.coerceAtLeast(trackHeight * 0.5f), trackHeight),
                                cornerRadius = corner,
                            )
                            // Subtle glossy sheen along top edge
                            val sheenWidth = (fillWidth - 4.dp.toPx()).coerceAtLeast(0f)
                            if (sheenWidth > 1f) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.22f),
                                    topLeft = Offset(2.dp.toPx(), top + 1.5.dp.toPx()),
                                    size = Size(sheenWidth, trackHeight * 0.32f),
                                    cornerRadius = corner,
                                )
                            }
                            // Crisp inner cap indicator near playhead
                            if (fillWidth >= trackHeight * 0.7f) {
                                val notchWidth = 2.4.dp.toPx()
                                val notchHeight = trackHeight * 0.56f
                                val notchX = (fillWidth - trackHeight * 0.45f)
                                    .coerceIn(notchWidth, size.width - notchWidth * 2f)
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.88f),
                                    topLeft = Offset(notchX, top + (trackHeight - notchHeight) / 2f),
                                    size = Size(notchWidth, notchHeight),
                                    cornerRadius = CornerRadius(notchWidth / 2f, notchWidth / 2f),
                                )
                            }
                        }
                    }
                }
            }
            PlayerProgressBarStyle.HARMONIC -> {
                val waveAmp = animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0.15f,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                    label = "harmonicWaveAmp",
                )
                val phaseState = rememberPhaseState(isPlaying, durationMillis = 1600, label = "harmonicPhase")
                val primaryPath = remember { Path() }
                val overtonePath = remember { Path() }
                Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                    val safeFraction = progress().coerceIn(0f, 1f)
                    val phase = phaseState.value
                    val amp = waveAmp.value
                    val pad = 8.dp.toPx()
                    val startX = pad
                    val endX = size.width - pad
                    val usable = (endX - startX).coerceAtLeast(1f)
                    val activeX = startX + usable * safeFraction
                    val midY = size.height / 2f
                    val primaryAmp = 5.5.dp.toPx() * amp
                    val overtoneAmp = 3.6.dp.toPx() * amp

                    // Unplayed track
                    drawLine(
                        color = trackColor,
                        start = Offset(activeX, midY),
                        end = Offset(endX, midY),
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    if (noiseStart != null) {
                        val nx1 = startX + usable * noiseStart.coerceIn(0f, 1f)
                        val nx2 = startX + usable * noiseEnd.coerceIn(noiseStart, 1f)
                        drawLine(
                            color = tailAccent.copy(alpha = if (tailNoise.activeNow) 0.72f else 0.48f),
                            start = Offset(nx1, midY),
                            end = Offset(nx2, midY),
                            strokeWidth = 4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    val activeSpan = activeX - startX
                    if (activeSpan > 1f) {
                        val steps = 72
                        val dx = activeSpan / steps
                        primaryPath.reset()
                        overtonePath.reset()
                        for (i in 0..steps) {
                            val x = startX + dx * i
                            val norm = (x - startX) / usable
                            val edgeTaper = sin(PI * (i.toFloat() / steps).coerceIn(0f, 1f)).toFloat()
                            val y1 = midY + sin(norm * 26.0 - phase).toFloat() * primaryAmp * edgeTaper
                            val y2 = midY + sin(norm * 46.0 + phase * 1.4).toFloat() * overtoneAmp * edgeTaper
                            if (i == 0) {
                                primaryPath.moveTo(x, y1)
                                overtonePath.moveTo(x, y2)
                            } else {
                                primaryPath.lineTo(x, y1)
                                overtonePath.lineTo(x, y2)
                            }
                        }
                        drawPath(
                            path = overtonePath,
                            color = effectiveActiveColor.copy(alpha = 0.36f),
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawPath(
                            path = primaryPath,
                            color = effectiveActiveColor,
                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    // Glowing playhead orb
                    drawCircle(
                        color = effectiveActiveColor.copy(alpha = 0.24f),
                        radius = 8.dp.toPx(),
                        center = Offset(activeX, midY),
                    )
                    drawCircle(
                        color = effectiveActiveColor,
                        radius = 4.6.dp.toPx(),
                        center = Offset(activeX, midY),
                    )
                }
            }
            PlayerProgressBarStyle.SPECTRUM -> {
                val activeMotion = animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label = "spectrumMotion",
                )
                val phaseState = rememberPhaseState(isPlaying, durationMillis = 1200, label = "spectrumPhase")
                Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                    val safeFraction = progress().coerceIn(0f, 1f)
                    val phase = phaseState.value
                    val motion = activeMotion.value
                    val bars = 26
                    val pad = 3.dp.toPx()
                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                    val step = usable / bars
                    val barW = (step * 0.56f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
                    val baseline = size.height - 2.dp.toPx()
                    val maxH = size.height - 4.dp.toPx()
                    val minH = 3.5.dp.toPx()
                    val cursor = safeFraction * bars
                    val corner = CornerRadius(barW / 2f, barW / 2f)

                    for (i in 0 until bars) {
                        val barFill = (cursor - i).coerceIn(0f, 1f)
                        val barFrac = (i + 0.5f) / bars
                        val inNoise = noiseStart != null && barFrac >= noiseStart && barFrac <= noiseEnd
                        val baseProfile = if (inNoise) 0.24f else 0.38f + 0.42f * abs(sin(i * 0.85 + 0.6)).toFloat()
                        val dance = 0.20f * sin(phase * 2.0 + i * 1.15).toFloat() * motion
                        val activeH = (maxH * (baseProfile + dance).coerceIn(0.20f, 1f)).coerceAtLeast(minH)
                        val idleH = minH + 2.dp.toPx() * if (i % 3 == 0) 1f else 0.4f
                        val h = idleH + (activeH - idleH) * barFill
                        val x = pad + step * (i + 0.5f) - barW / 2f
                        val baseTrack = if (inNoise) {
                            lerp(trackColor, tailAccent, if (tailNoise.activeNow) 0.62f else 0.44f)
                        } else trackColor
                        val barActive = if (inNoise && !crossfade.active) tailAccent else effectiveActiveColor
                        drawRoundRect(
                            color = lerp(baseTrack, barActive, barFill),
                            topLeft = Offset(x, baseline - h),
                            size = Size(barW, h),
                            cornerRadius = corner,
                        )
                    }
                }
            }
            PlayerProgressBarStyle.SLIDER -> Unit
        }

        if (tailNoise.hasHighlight || crossfade.active) {
            val horizontalInset = when (style) {
                PlayerProgressBarStyle.SLIDER -> 10.dp
                PlayerProgressBarStyle.BOLD -> 10.5.dp
                PlayerProgressBarStyle.HARMONIC -> 8.dp
                PlayerProgressBarStyle.WAVEFORM -> 4.dp
                PlayerProgressBarStyle.DOTTED -> 4.4.dp
                PlayerProgressBarStyle.SPECTRUM -> 3.dp
                else -> 0.dp
            }
            ProgressEffectsOverlay(
                tailNoise = tailNoise,
                crossfade = crossfade,
                isPlaying = isPlaying,
                onDarkSurface = onDarkSurface,
                horizontalInset = horizontalInset,
                modifier = Modifier.fillMaxWidth().height(28.dp),
            )
        }
    }
}

/**
 * Draws the trailing white-noise static grain / silence zone marker and the iridescent
 * crossfade glow wave over any progress bar style (including Material 3 Slider).
 */
@Composable
internal fun ProgressEffectsOverlay(
    tailNoise: TailNoiseOverlay,
    crossfade: CrossfadeUiState,
    isPlaying: Boolean,
    onDarkSurface: Boolean,
    horizontalInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val animateStatic = tailNoise.hasHighlight && tailNoise.kind == AudioTailKind.WHITE_NOISE && isPlaying
    val staticPhase = rememberPhaseState(animateStatic, durationMillis = 900, label = "noiseStaticPhase")
    val sweepPhase = rememberPhaseState(crossfade.active, durationMillis = 1350, label = "crossfadeSweepPhase")
    val crossfadeAlpha by animateFloatAsState(
        targetValue = if (crossfade.active) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "crossfadeGlowAlpha",
    )

    Canvas(modifier = modifier) {
        val insetPx = horizontalInset.toPx()
        val startX = insetPx
        val endX = (size.width - insetPx).coerceAtLeast(startX + 1f)
        val span = (endX - startX).coerceAtLeast(1f)
        val midY = size.height / 2f

        val noiseStart = tailNoise.startFraction?.takeIf { tailNoise.hasHighlight }
        if (noiseStart != null) {
            val nx1 = startX + span * noiseStart.coerceIn(0f, 1f)
            val nx2 = startX + span * tailNoise.endFraction.coerceIn(noiseStart, 1f)
            val noiseWidth = (nx2 - nx1).coerceAtLeast(2f)
            val accent = progressTailAccentColor(tailNoise.kind, onDarkSurface)
            val bandHeight = if (tailNoise.activeNow) 9.dp.toPx() else 7.dp.toPx()

            // Soft highlighted zone backing
            drawRoundRect(
                color = accent.copy(alpha = if (tailNoise.activeNow) 0.26f else 0.16f),
                topLeft = Offset(nx1, midY - bandHeight / 2f),
                size = Size(noiseWidth, bandHeight),
                cornerRadius = CornerRadius(bandHeight / 2f, bandHeight / 2f),
            )

            if (tailNoise.kind == AudioTailKind.WHITE_NOISE) {
                // Delicate animated analog-static ticks across the white-noise tail
                val phase = staticPhase.value
                val tickSpacing = 3.2.dp.toPx()
                val tickCount = (noiseWidth / tickSpacing).toInt().coerceIn(2, 64)
                val maxHalfTick = if (tailNoise.activeNow) 6.5.dp.toPx() else 4.8.dp.toPx()
                val tickStroke = 1.3.dp.toPx()
                for (i in 0 until tickCount) {
                    val x = nx1 + (i + 0.5f) * (noiseWidth / tickCount)
                    val grain = abs(sin(i * 17.3 + phase * 3.0) * cos(i * 9.1 - phase * 2.0)).toFloat()
                    val halfH = (1.6.dp.toPx() + maxHalfTick * grain)
                    val alpha = (if (tailNoise.activeNow) 0.50f else 0.35f) + 0.38f * grain
                    drawLine(
                        color = accent.copy(alpha = alpha.coerceIn(0f, 0.92f)),
                        start = Offset(x, midY - halfH),
                        end = Offset(x, midY + halfH),
                        strokeWidth = tickStroke,
                        cap = StrokeCap.Round,
                    )
                }
            } else {
                // Clean quiet dashes for trailing silence
                val dashStep = 6.dp.toPx()
                val dashLen = 2.6.dp.toPx()
                var x = nx1 + 2.dp.toPx()
                while (x + dashLen < nx2) {
                    drawLine(
                        color = accent.copy(alpha = if (tailNoise.activeNow) 0.72f else 0.48f),
                        start = Offset(x, midY),
                        end = Offset(x + dashLen, midY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    x += dashStep
                }
            }

            // Crisp vertical cut-point marker where the trailing noise/silence begins
            val markerHalf = 7.dp.toPx()
            drawLine(
                color = accent.copy(alpha = 0.28f),
                start = Offset(nx1, midY - markerHalf - 1.5.dp.toPx()),
                end = Offset(nx1, midY + markerHalf + 1.5.dp.toPx()),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = accent.copy(alpha = 0.95f),
                start = Offset(nx1, midY - markerHalf),
                end = Offset(nx1, midY + markerHalf),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        if (crossfadeAlpha > 0.01f) {
            val primary = progressCrossfadePrimaryColor(onDarkSurface)
            val secondary = progressCrossfadeSecondaryColor(onDarkSurface)
            val sweepNorm = (sweepPhase.value / (2.0 * PI)).toFloat().coerceIn(0f, 1f)
            val waveWidth = span * 0.42f
            val waveCenter = startX - waveWidth * 0.35f + (span + waveWidth * 0.7f) * sweepNorm
            val glowHeight = 10.dp.toPx()
            val pulse = 0.65f + 0.35f * sin(PI * crossfade.progress.coerceIn(0f, 1f)).toFloat()
            val glowBrush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    0.35f to primary.copy(alpha = 0.42f * crossfadeAlpha * pulse),
                    0.65f to secondary.copy(alpha = 0.48f * crossfadeAlpha * pulse),
                    1f to Color.Transparent,
                ),
                startX = waveCenter - waveWidth / 2f,
                endX = waveCenter + waveWidth / 2f,
            )
            drawRoundRect(
                brush = glowBrush,
                topLeft = Offset(startX, midY - glowHeight / 2f),
                size = Size(span, glowHeight),
                cornerRadius = CornerRadius(glowHeight / 2f, glowHeight / 2f),
            )
        }
    }
}

@Composable
private fun rememberPhaseState(
    isPlaying: Boolean,
    durationMillis: Int,
    label: String,
): State<Float> {
    if (!isPlaying) return remember { mutableFloatStateOf(0f) }
    val transition = rememberInfiniteTransition(label = label)
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "${label}Val",
    )
}
