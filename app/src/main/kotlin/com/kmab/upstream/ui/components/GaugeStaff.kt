package com.kmab.upstream.ui.components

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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GaugeStaff(
    value: Double,
    thresholds: List<Double>,
    label: String,
    modifier: Modifier = Modifier,
    unit: String = "%",
    max: Double = 100.0,
    caption: String? = null,
    mini: Boolean = false,
    onThresholdChanged: ((Double) -> Unit)? = null,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val pctTarget = (value / max.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    var initialShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { initialShown = true }

    val animPct by animateFloatAsState(
        targetValue = if (initialShown || reduced) pctTarget else 0f,
        animationSpec = UpstreamMotion.level(reduced),
        label = "gaugeLevel",
    )

    val crossed = thresholds.any { value < it }
    val fillColor by animateColorAsState(
        targetValue = if (crossed) t.buoy else t.current,
        animationSpec = UpstreamMotion.standard(reduced),
        label = "gaugeColor",
    )

    val unitSpoken = if (unit.trim() == "%") " percent" else unit
    val semanticText = buildString {
        append(label)
        append(", ")
        append(formatGaugeNum(value))
        append(unitSpoken)
        if (max != 100.0) {
            append(" of ")
            append(formatGaugeNum(max))
        }
        append(".")
        if (thresholds.isNotEmpty()) {
            append(" Alert below ")
            append(thresholds.joinToString(", ") { formatGaugeNum(it) })
            append(unitSpoken)
            append(".")
        }
    }

    if (mini) {
        val sheenFrac: Float
        val thresholdAlpha: Float
        if (!reduced) {
            val inf = rememberInfiniteTransition(label = "miniGaugeIdle")
            val s by inf.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.35f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 4_200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "gmSheen",
            )
            val th by inf.animateFloat(
                initialValue = 0.55f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1_600, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "thresholdPulse",
            )
            sheenFrac = s
            thresholdAlpha = if (crossed) th else 1f
        } else {
            sheenFrac = -1f
            thresholdAlpha = 1f
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(UpstreamShape.chip)
                .background(t.surface2)
                .clearAndSetSemantics { contentDescription = semanticText },
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val fillW = size.width * animPct
                if (fillW > 0f) {
                    drawRect(color = fillColor, size = Size(fillW, size.height))
                    if (!reduced) {
                        val sheenW = (fillW * 0.45f).coerceAtLeast(18.dp.toPx())
                        val sheenCenter = sheenFrac * fillW
                        val sheenColor = if (t.isDark) Color.White.copy(alpha = 0.28f) else t.surface.copy(alpha = 0.36f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, sheenColor, Color.Transparent),
                                startX = sheenCenter - sheenW / 2f,
                                endX = sheenCenter + sheenW / 2f,
                            ),
                            size = Size(fillW, size.height),
                        )
                    }
                }
                thresholds.forEach { th ->
                    val x = (th / max.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f) * size.width
                    drawLine(
                        color = t.buoy.copy(alpha = thresholdAlpha),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
        }
        return
    }

    val phase: Float
    val shimmerAlpha: Float
    if (!reduced) {
        val infinite = rememberInfiniteTransition(label = "gaugeWave")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.driftMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "gaugeDrift",
        )
        val sh by infinite.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.34f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "surfaceShimmer",
        )
        phase = p
        shimmerAlpha = sh
    } else {
        phase = 0f
        shimmerAlpha = 0.18f
    }

    val haptics = LocalHapticFeedback.current
    var dragThreshold by remember(thresholds) {
        mutableFloatStateOf(thresholds.firstOrNull()?.toFloat() ?: 10f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = semanticText
                if (onThresholdChanged != null) {
                    setProgress { newVal ->
                        val snapped = (newVal.coerceIn(5f, 95f) / 5f).roundToInt() * 5f
                        dragThreshold = snapped
                        onThresholdChanged(snapped.toDouble())
                        true
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val dragModifier = if (onThresholdChanged != null) {
            Modifier.draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    val deltaPct = (-delta / 160f) * max.toFloat()
                    val raw = (dragThreshold + deltaPct).coerceIn(5f, 95f)
                    val snapped = (raw / 5f).roundToInt() * 5f
                    if (snapped != dragThreshold) {
                        dragThreshold = snapped
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                onDragStopped = {
                    onThresholdChanged(dragThreshold.toDouble())
                },
            )
        } else Modifier

        Box(
            modifier = Modifier
                .width(64.dp)
                .height(160.dp)
                .clip(UpstreamShape.field)
                .background(t.surface2)
                .then(dragModifier),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val waterTop = size.height * (1f - animPct)
                val waveAmp = if (reduced) 0f else 2.dp.toPx()
                val p = if (reduced) 0f else phase
                val waterPath = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(0f, waterTop)
                    val steps = 24
                    for (i in 0..steps) {
                        val frac = i / steps.toFloat()
                        val x = frac * size.width
                        val y = waterTop + sin(frac * 2.0 * PI + p).toFloat() * waveAmp
                        lineTo(x, y)
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(waterPath, color = fillColor.copy(alpha = 0.85f))

                if (!reduced) {
                    val bandTop = (waterTop - 4.dp.toPx()).coerceAtLeast(0f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = shimmerAlpha), Color.Transparent),
                            startY = bandTop,
                            endY = (waterTop + 14.dp.toPx()).coerceAtMost(size.height),
                        ),
                        topLeft = Offset(0f, bandTop),
                        size = Size(size.width, 18.dp.toPx()),
                    )
                }

                for (v in 0..100 step 5) {
                    val y = size.height * (1f - v / 100f)
                    val major = v % 10 == 0
                    val tickW = if (major) 12.dp.toPx() else 6.dp.toPx()
                    drawLine(
                        color = if (major) t.muted else t.dim,
                        start = Offset(0f, y),
                        end = Offset(tickW, y),
                        strokeWidth = if (major) 1.5.dp.toPx() else 1.dp.toPx(),
                    )
                }

                val shownThresholds = if (onThresholdChanged != null) listOf(dragThreshold.toDouble()) else thresholds
                shownThresholds.forEach { th ->
                    val y = size.height * (1f - (th / max.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f))
                    drawLine(
                        color = t.buoy,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .matchParentSize()
                    .padding(start = 16.dp, top = 2.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("100", style = UpstreamTheme.type.numberSmall, color = t.muted)
                Text("50", style = UpstreamTheme.type.numberSmall, color = t.muted)
                Text("0", style = UpstreamTheme.type.numberSmall, color = t.muted)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = UpstreamTheme.type.m3.labelMedium, color = t.muted)
            Text(
                text = "${formatGaugeNum(value)}$unit",
                style = UpstreamTheme.type.displayTime,
                color = if (crossed) t.buoy else t.text,
            )
            if (!caption.isNullOrBlank()) {
                Text(caption, style = UpstreamTheme.type.m3.labelMedium, color = t.muted)
            }
            if (thresholds.isNotEmpty()) {
                val activeTh = if (onThresholdChanged != null) dragThreshold.toDouble() else thresholds.first()
                Text(
                    text = "Alert below ${formatGaugeNum(activeTh)}$unit",
                    style = UpstreamTheme.type.m3.labelMedium,
                    color = t.buoy,
                )
            }
        }
    }
}

private fun formatGaugeNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
