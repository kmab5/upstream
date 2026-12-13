package com.kmab.upstream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme

object StreamRowDefaults {
    @Composable
    fun timeColumnWidth(use24Hour: Boolean): Dp {
        val base = if (use24Hour) 68.dp else 96.dp
        return base * LocalDensity.current.fontScale.coerceAtLeast(1f)
    }
}

@Composable
fun StreamRow(
    timeText: String,
    title: String,
    summary: String,
    reminderColor: ReminderColor,
    modifier: Modifier = Modifier,
    status: OccurrenceStatus? = null,
    fromSource: Boolean = false,
    tailLabel: String? = null,
    timeColWidth: Dp = StreamRowDefaults.timeColumnWidth(use24Hour = true),
    stir: Float = 0f,
    onClick: (() -> Unit)? = null,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val isUpcoming = status == null
    val currentStir by rememberUpdatedState(stir.coerceIn(0f, 1f))

    val nodeColorTarget = if (isUpcoming) t.reminderColor(reminderColor) else statusMeta(status!!).color
    val nodeColor by animateColorAsState(nodeColorTarget, UpstreamMotion.quick(reduced), label = "nodeColor")

    var flowOffset by remember(isUpcoming, reduced) { mutableFloatStateOf(0f) }
    LaunchedEffect(isUpcoming, reduced) {
        if (!isUpcoming || reduced) {
            flowOffset = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        val baseRate = 24f / (UpstreamMotion.flowMs / 1000f)
        while (true) {
            withFrameNanos { nowNanos ->
                if (lastNanos != 0L) {
                    val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    flowOffset = (flowOffset + dt * baseRate * (1f + 5f * currentStir)) % 24f
                }
                lastNanos = nowNanos
            }
        }
    }

    val haloAlpha: Float
    val waveShiftPx: Float
    if ((isUpcoming || fromSource) && !reduced) {
        val inf = rememberInfiniteTransition(label = "streamRowIdle")
        val h by inf.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "nodeHalo",
        )
        val w by inf.animateFloat(
            initialValue = -1.5f,
            targetValue = 1.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "sourceWaveBob",
        )
        haloAlpha = h
        waveShiftPx = with(density) { w.dp.toPx() }
    } else {
        haloAlpha = 0f
        waveShiftPx = 0f
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = UpstreamSpace.rowMin)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = UpstreamSpace.gutter, vertical = 6.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (fromSource) "~$timeText" else timeText,
            style = UpstreamTheme.type.timeRow,
            color = if (isUpcoming) t.muted else t.text,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .width(timeColWidth)
                .padding(end = 8.dp),
        )

        Canvas(
            modifier = Modifier
                .width(20.dp)
                .height(48.dp)
                .fillMaxHeight(),
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val strokeW = 2.dp.toPx()
            val dashEffect = if (isUpcoming && !reduced) {
                PathEffect.dashPathEffect(floatArrayOf(12f, 12f), flowOffset)
            } else null

            drawLine(
                color = t.line,
                start = Offset(cx, 0f),
                end = Offset(cx, size.height),
                strokeWidth = strokeW,
                pathEffect = dashEffect,
            )

            val radius = 5.dp.toPx()
            if (isUpcoming) {
                if (!reduced) {
                    drawCircle(
                        color = nodeColor.copy(alpha = haloAlpha),
                        radius = radius + 3.5.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                }
                drawCircle(color = t.bg, radius = radius, center = Offset(cx, cy))
                drawCircle(
                    color = nodeColor,
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
            } else {
                drawCircle(color = nodeColor, radius = radius, center = Offset(cx, cy))
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = UpstreamTheme.type.m3.titleMedium,
                color = t.text,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (fromSource) {
                    Icon(
                        imageVector = UpstreamIcons.byName("water"),
                        contentDescription = null,
                        tint = t.muted,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { translationX = waveShiftPx },
                    )
                }
                Text(
                    text = summary,
                    style = UpstreamTheme.type.m3.bodyMedium,
                    color = t.muted,
                )
            }
        }

        if (status != null) {
            Spacer(modifier = Modifier.width(8.dp))
            StatusChip(status = status, labelOverride = tailLabel)
        }
    }
}
