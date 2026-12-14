package com.kmab.upstream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme

data class StatusMeta(
    val label: String,
    val iconName: String,
    val color: Color,
)

@Composable
fun statusMeta(status: OccurrenceStatus): StatusMeta {
    val t = UpstreamTheme.tokens
    return when (status) {
        OccurrenceStatus.PENDING -> StatusMeta("Waiting for you", "notifications_active", t.buoy)
        OccurrenceStatus.ACTIVE -> StatusMeta("In progress", "timelapse", t.current)
        OccurrenceStatus.DEFERRED -> StatusMeta("Held", "pause_circle", t.held)
        OccurrenceStatus.ANSWERED -> StatusMeta("Done", "check_circle", t.kelp)
        OccurrenceStatus.SKIPPED -> StatusMeta("Skipped", "skip_next", t.muted)
        OccurrenceStatus.MISSED -> StatusMeta("Missed", "cancel", t.missed)
        OccurrenceStatus.INFO -> StatusMeta("Sent", "send", t.muted)
        OccurrenceStatus.SUPPRESSED -> StatusMeta("Not sent", "block", t.muted)
    }
}

@Composable
fun StatusChip(
    status: OccurrenceStatus,
    modifier: Modifier = Modifier,
    labelOverride: String? = null,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val meta = statusMeta(status)
    val label = labelOverride ?: meta.label
    val fg by animateColorAsState(meta.color, UpstreamMotion.quick(reduced), label = "chipFg")
    val bgAlpha = if (t.isDark) 0.16f else 0.12f

    val iconAngle: Float
    val iconAlpha: Float
    when {
        status == OccurrenceStatus.PENDING && !reduced -> {
            val infinite = rememberInfiniteTransition(label = "bob")
            val angle by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = UpstreamMotion.bobMs
                        0f at 0 using FastOutSlowInEasing
                        -10f at 160
                        10f at 340
                        -6f at 520
                        0f at 720
                        0f at UpstreamMotion.bobMs
                    },
                    repeatMode = RepeatMode.Restart,
                ),
                label = "bobAngle",
            )
            iconAngle = angle
            iconAlpha = 1f
        }
        status == OccurrenceStatus.ACTIVE && !reduced -> {
            val infinite = rememberInfiniteTransition(label = "activeSpin")
            val angle by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 10_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "spinSlow",
            )
            iconAngle = angle
            iconAlpha = 1f
        }
        status == OccurrenceStatus.DEFERRED && !reduced -> {
            val infinite = rememberInfiniteTransition(label = "deferredPulse")
            val alpha by infinite.animateFloat(
                initialValue = 0.72f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "heldAlpha",
            )
            iconAngle = 0f
            iconAlpha = alpha
        }
        else -> {
            iconAngle = 0f
            iconAlpha = 1f
        }
    }

    Row(
        modifier = modifier
            .clip(UpstreamShape.chip)
            .background(fg.copy(alpha = bgAlpha))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = label
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = UpstreamIcons.byName(meta.iconName),
            contentDescription = null,
            tint = fg,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer {
                    rotationZ = iconAngle
                    alpha = iconAlpha
                },
        )
        Text(
            text = label,
            style = UpstreamTheme.type.m3.labelMedium,
            color = fg,
        )
    }
}
