package com.kmab.upstream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamTheme

@Composable
fun ReminderIcon(
    iconName: String,
    color: ReminderColor,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    breathing: Boolean = false,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val resolved by animateColorAsState(
        targetValue = t.reminderColor(color),
        animationSpec = UpstreamMotion.quick(reduced),
        label = "reminderIconColor",
    )

    val scale: Float
    val haloAlpha: Float
    if (breathing && !reduced) {
        val inf = rememberInfiniteTransition(label = "reminderIconBreath")
        val s by inf.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "iconScale",
        )
        val a by inf.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "iconHalo",
        )
        scale = s
        haloAlpha = a
    } else {
        scale = 1f
        haloAlpha = 0f
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (breathing && !reduced) {
                    Modifier.border(width = 2.dp, color = resolved.copy(alpha = haloAlpha), shape = CircleShape)
                } else Modifier
            )
            .clip(CircleShape)
            .background(resolved.copy(alpha = t.reminderDiscAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = UpstreamIcons.byName(iconName),
            contentDescription = null,
            tint = resolved,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}
