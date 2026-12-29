package com.sonora.music.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.sonora.music.core.PlayerProgressBarStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val WAVEFORM_PROFILE = floatArrayOf(
    0.26f, 0.42f, 0.68f, 0.52f, 0.84f, 0.96f, 0.60f, 0.38f, 0.72f, 0.90f,
    0.76f, 0.44f, 0.32f, 0.64f, 0.88f, 0.98f, 0.74f, 0.56f, 0.40f, 0.80f,
    0.92f, 0.66f, 0.48f, 0.34f, 0.70f, 0.86f, 0.95f, 0.62f, 0.46f, 0.78f,
    0.58f, 0.36f,
)

/**
 * Shared visual renderer for every player progress bar style. Used by the fullscreen player
 * (under its touch slider for non-slider styles) and by the Settings live previews.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProgressBarVisual(
    style: PlayerProgressBarStyle,
    fraction: Float,
    isPlaying: Boolean,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val safeFraction = fraction.coerceIn(0f, 1f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (style) {
            PlayerProgressBarStyle.WAVY -> {
                val waveAmplitude by animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    label = "progressWaveAmplitude",
                )
                LinearWavyProgressIndicator(
                    progress = { safeFraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = activeColor,
                    trackColor = trackColor,
                    amplitude = { waveAmplitude },
                )
            }
            PlayerProgressBarStyle.LINEAR -> LinearProgressIndicator(
                progress = { safeFraction },
                modifier = Modifier.fillMaxWidth(),
                color = activeColor,
                trackColor = trackColor,
            )
            PlayerProgressBarStyle.BOLD -> Canvas(
                modifier = Modifier.fillMaxWidth().height(24.dp),
            ) {
                val stroke = 9.dp.toPx()
                val thumbRadius = 8.5.dp.toPx()
                val pad = thumbRadius + 2.dp.toPx()
                val y = size.height / 2f
                val startX = pad
                val endX = size.width - pad
                val activeX = startX + (endX - startX) * safeFraction
                drawLine(
                    color = trackColor,
                    start = Offset(startX, y),
                    end = Offset(endX, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                if (activeX > startX) {
                    drawLine(
                        color = activeColor,
                        start = Offset(startX, y),
                        end = Offset(activeX, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color = activeColor, radius = thumbRadius, center = Offset(activeX, y))
            }
            PlayerProgressBarStyle.SEGMENTED -> Row(
                modifier = Modifier.fillMaxWidth().height(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val segments = 20
                val activeCount = (safeFraction * segments).roundToInt().coerceIn(0, segments)
                repeat(segments) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (index < activeCount) activeColor else trackColor),
                    )
                }
            }
            PlayerProgressBarStyle.DOTTED -> Canvas(
                modifier = Modifier.fillMaxWidth().height(24.dp),
            ) {
                val dots = 22
                val smallRadius = 2.2.dp.toPx()
                val bigRadius = 3.4.dp.toPx()
                val pad = bigRadius + 1.dp.toPx()
                val y = size.height / 2f
                val spacing = (size.width - pad * 2f) / (dots - 1).coerceAtLeast(1)
                val activeCount = (safeFraction * dots).roundToInt().coerceIn(0, dots)
                for (index in 0 until dots) {
                    val active = index < activeCount
                    drawCircle(
                        color = if (active) activeColor else trackColor,
                        radius = if (active) bigRadius else smallRadius,
                        center = Offset(pad + spacing * index, y),
                    )
                }
            }
            PlayerProgressBarStyle.WAVEFORM -> {
                val livePulse by animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    label = "waveformLivePulse",
                )
                val phase = if (isPlaying) {
                    val transition = rememberInfiniteTransition(label = "waveformPhase")
                    val p by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = (2.0 * PI).toFloat(),
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1400, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "waveformPhaseVal",
                    )
                    p
                } else 0f
                Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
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
                        val played = cx <= activeX
                        val distToHead = abs(cx - activeX) / usableWidth
                        val headBoost = if (distToHead < 0.09f) {
                            (1f - distToHead / 0.09f) * 0.18f * livePulse *
                                (0.5f + 0.5f * sin(phase + i * 0.7f))
                        } else 0f
                        val amp = (WAVEFORM_PROFILE[i] + headBoost).coerceIn(0.18f, 1f)
                        val barHeight = (maxHalf * 2f * amp).coerceAtLeast(barWidth)
                        drawRoundRect(
                            color = if (played) activeColor else trackColor,
                            topLeft = Offset(cx - barWidth / 2f, centerY - barHeight / 2f),
                            size = Size(barWidth, barHeight),
                            cornerRadius = radius,
                        )
                    }
                    // Crisp playhead needle
                    val needleWidth = 2.4.dp.toPx()
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(activeX - needleWidth / 2f, size.height * 0.06f),
                        size = Size(needleWidth, size.height * 0.88f),
                        cornerRadius = CornerRadius(needleWidth / 2f, needleWidth / 2f),
                    )
                }
            }
            PlayerProgressBarStyle.CAPSULE -> Canvas(
                modifier = Modifier.fillMaxWidth().height(24.dp),
            ) {
                val trackHeight = 11.dp.toPx()
                val top = (size.height - trackHeight) / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, top),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner,
                )
                val fillWidth = (size.width * safeFraction).coerceIn(trackHeight, size.width)
                if (safeFraction > 0.002f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(0f, top),
                        size = Size(fillWidth, trackHeight),
                        cornerRadius = corner,
                    )
                    // Subtle glossy sheen along top edge
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(2.dp.toPx(), top + 1.5.dp.toPx()),
                        size = Size((fillWidth - 4.dp.toPx()).coerceAtLeast(0f), trackHeight * 0.32f),
                        cornerRadius = corner,
                    )
                    // Crisp inner cap indicator near playhead
                    val notchWidth = 2.4.dp.toPx()
                    val notchHeight = trackHeight * 0.56f
                    val notchX = (fillWidth - trackHeight * 0.45f).coerceIn(notchWidth, size.width - notchWidth * 2f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.88f),
                        topLeft = Offset(notchX, top + (trackHeight - notchHeight) / 2f),
                        size = Size(notchWidth, notchHeight),
                        cornerRadius = CornerRadius(notchWidth / 2f, notchWidth / 2f),
                    )
                }
            }
            PlayerProgressBarStyle.HARMONIC -> {
                val waveAmp by animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0.15f,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                    label = "harmonicWaveAmp",
                )
                val phase = if (isPlaying) {
                    val transition = rememberInfiniteTransition(label = "harmonicPhase")
                    val p by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = (2.0 * PI).toFloat(),
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1600, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "harmonicPhaseVal",
                    )
                    p
                } else 0f
                Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                    val pad = 8.dp.toPx()
                    val startX = pad
                    val endX = size.width - pad
                    val usable = (endX - startX).coerceAtLeast(1f)
                    val activeX = startX + usable * safeFraction
                    val midY = size.height / 2f
                    val primaryAmp = 5.5.dp.toPx() * waveAmp
                    val overtoneAmp = 3.8.dp.toPx() * waveAmp

                    // Unplayed track
                    drawLine(
                        color = trackColor,
                        start = Offset(activeX, midY),
                        end = Offset(endX, midY),
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )

                    if (activeX > startX + 1f) {
                        val steps = 48
                        val dx = (activeX - startX) / steps
                        val overtonePath = Path()
                        val primaryPath = Path()
                        for (i in 0..steps) {
                            val x = startX + dx * i
                            val norm = (x - startX) / usable
                            val taper = sin(PI * (i.toFloat() / steps).coerceIn(0f, 1f)).toFloat()
                                .coerceAtLeast(0.25f)
                            val y1 = midY + sin(norm * 26.0 - phase).toFloat() * primaryAmp * taper
                            val y2 = midY + sin(norm * 46.0 + phase * 1.4).toFloat() * overtoneAmp * taper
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
                            color = activeColor.copy(alpha = 0.36f),
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawPath(
                            path = primaryPath,
                            color = activeColor,
                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                    // Glowing playhead orb
                    drawCircle(
                        color = activeColor.copy(alpha = 0.24f),
                        radius = 8.dp.toPx(),
                        center = Offset(activeX, midY),
                    )
                    drawCircle(
                        color = activeColor,
                        radius = 4.6.dp.toPx(),
                        center = Offset(activeX, midY),
                    )
                }
            }
            PlayerProgressBarStyle.SPECTRUM -> {
                val activeMotion by animateFloatAsState(
                    targetValue = if (isPlaying) 1f else 0f,
                    animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    label = "spectrumMotion",
                )
                val phase = if (isPlaying) {
                    val transition = rememberInfiniteTransition(label = "spectrumPhase")
                    val p by transition.animateFloat(
                        initialValue = 0f,
                        targetValue = (2.0 * PI).toFloat(),
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                        label = "spectrumPhaseVal",
                    )
                    p
                } else 0f
                Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                    val bars = 26
                    val pad = 3.dp.toPx()
                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                    val step = usable / bars
                    val barW = (step * 0.56f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
                    val baseline = size.height - 2.dp.toPx()
                    val maxH = size.height - 4.dp.toPx()
                    val minH = 3.5.dp.toPx()
                    val activeCount = (safeFraction * bars).roundToInt().coerceIn(0, bars)
                    val corner = CornerRadius(barW / 2f, barW / 2f)

                    for (i in 0 until bars) {
                        val played = i < activeCount
                        val baseProfile = 0.38f + 0.42f * abs(sin(i * 0.85 + 0.6)).toFloat()
                        val dance = 0.20f * sin(phase * 2.0 + i * 1.15).toFloat() * activeMotion
                        val h = if (played) {
                            (maxH * (baseProfile + dance).coerceIn(0.24f, 1f)).coerceAtLeast(minH)
                        } else {
                            (minH + 2.dp.toPx() * (i % 3 == 0).let { if (it) 1f else 0.4f })
                        }
                        val x = pad + step * (i + 0.5f) - barW / 2f
                        drawRoundRect(
                            color = if (played) activeColor else trackColor,
                            topLeft = Offset(x, baseline - h),
                            size = Size(barW, h),
                            cornerRadius = corner,
                        )
                    }
                }
            }
            PlayerProgressBarStyle.SLIDER -> Unit
        }
    }
}
