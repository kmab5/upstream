package com.kmab.upstream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme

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
    onClick: (() -> Unit)? = null,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val isUpcoming = status == null

    val nodeColorTarget = if (isUpcoming) t.reminderColor(reminderColor) else statusMeta(status!!).color
    val nodeColor by animateColorAsState(nodeColorTarget, UpstreamMotion.quick(reduced), label = "nodeColor")

    val flowOffset = if (isUpcoming && !reduced) {
        val inf = rememberInfiniteTransition(label = "streamFlow")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = 24f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.flowMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flowOffset",
        )
        p
    } else 0f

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
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .widthIn(min = UpstreamSpace.timeCol)
                .padding(end = 6.dp),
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
                        modifier = Modifier.size(16.dp),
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
