package com.sonora.music.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.sonora.music.core.PlayerProgressBarStyle
import kotlin.math.roundToInt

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
            PlayerProgressBarStyle.SLIDER -> Unit
        }
    }
}
