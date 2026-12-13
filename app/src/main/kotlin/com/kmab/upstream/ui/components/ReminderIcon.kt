package com.kmab.upstream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val resolved by animateColorAsState(
        targetValue = t.reminderColor(color),
        animationSpec = UpstreamMotion.quick(reduced),
        label = "reminderIconColor",
    )

    Box(
        modifier = modifier
            .size(size)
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
