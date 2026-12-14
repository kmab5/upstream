package com.kmab.upstream.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun Waterline(
    nowText: String,
    tally: String,
    modifier: Modifier = Modifier,
    condensed: Boolean = false,
    stir: Float = 0f,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val currentStir by rememberUpdatedState(stir.coerceIn(0f, 1f))
    val ambientState = LocalAmbientGradient.current
    val ambientViewport = LocalAmbientViewport.current
    var myOrigin by remember { mutableStateOf(Offset.Zero) }

    var phase by remember(reduced) { mutableFloatStateOf(0f) }
    LaunchedEffect(reduced) {
        if (reduced) {
            phase = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        val twoPi = (2.0 * PI).toFloat()
        while (true) {
            withFrameNanos { nowNanos ->
                if (lastNanos != 0L) {
                    val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    val speed = ((2.0 * PI / 11.0) + currentStir * (2.0 * PI * 0.28)).toFloat()
                    phase = (phase + dt * speed) % twoPi
                }
                lastNanos = nowNanos
            }
        }
    }

    val breath = if (reduced) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "waterline")
        val b by infinite.animateFloat(
            initialValue = 0.85f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breath",
        )
        b
    }

    val activeStir by animateFloatAsState(
        targetValue = if (reduced) 0f else stir.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (reduced) 0 else 240),
        label = "waterlineStir",
    )

    val condenseProgress by animateFloatAsState(
        targetValue = if (condensed) 1f else 0f,
        animationSpec = UpstreamMotion.standard(reduced),
        label = "condense",
    )

    val dotScale = if (reduced) 1f else breath
    val waveAmpDp = if (reduced) 1.2f else 1.2f + 1.8f * activeStir
    val fontSizeSp = 44f - 14f * condenseProgress
    val lineHeightSp = 48f - 14f * condenseProgress
    val timeStyle: TextStyle = with(density) {
        UpstreamTheme.type.displayTime.copy(
            fontSize = TextUnit(fontSizeSp, TextUnitType.Sp),
            lineHeight = TextUnit(lineHeightSp, TextUnitType.Sp),
        )
    }

    val semanticText = buildString {
        append("Now, ")
        append(nowText)
        append(".")
        if (tally.isNotBlank()) {
            append(" ")
            append(tally)
            append(".")
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { myOrigin = it.positionInRoot() }
            .clearAndSetSemantics {
                contentDescription = semanticText
            },
    ) {
        if (condensed) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .clipToBounds(),
            ) {
                drawAmbientBackground(
                    tokens = t,
                    state = ambientState,
                    viewportSize = ambientViewport.size,
                    localOffset = myOrigin - ambientViewport.originInRoot,
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = UpstreamSpace.gutter,
                        end = UpstreamSpace.gutter,
                        top = if (condensed) 8.dp else 10.dp,
                        bottom = 14.dp,
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = nowText,
                        style = timeStyle,
                        color = t.buoy,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    if (tally.isNotBlank()) {
                        Text(
                            text = tally,
                            style = UpstreamTheme.type.m3.labelMedium,
                            color = t.muted,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(bottom = 4.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                ) {
                    val midY = size.height / 2f
                    val dotRadius = 5.dp.toPx() * dotScale
                    val startX = dotRadius + 4.dp.toPx()
                    val amp = waveAmpDp.dp.toPx()
                    val strokeW = 2.dp.toPx()
                    val wavelengths = 6f
                    val steps = 72

                    val path = Path()
                    for (i in 0..steps) {
                        val frac = i / steps.toFloat()
                        val x = startX + frac * (size.width - startX)
                        val y = midY + sin(frac * wavelengths * 2.0 * PI + phase).toFloat() * amp
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }

                    drawPath(
                        path = path,
                        color = t.buoy,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )

                    val startY = midY + sin(phase.toDouble()).toFloat() * amp
                    val dotCenter = Offset(startX, startY)
                    if (!reduced) {
                        drawCircle(
                            color = t.buoy.copy(alpha = 0.22f),
                            radius = dotRadius + 3.dp.toPx() * dotScale,
                            center = dotCenter,
                        )
                    }
                    drawCircle(
                        color = t.buoy,
                        radius = dotRadius,
                        center = dotCenter,
                    )
                }
            }
            if (condensed) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = t.line.copy(alpha = 0.35f),
                )
            }
        }
    }
}
