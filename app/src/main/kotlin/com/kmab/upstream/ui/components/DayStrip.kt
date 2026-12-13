package com.kmab.upstream.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme

data class DayCellData(
    val label: String,
    val status: OccurrenceStatus? = null,
    val value: Double? = null,
    val isToday: Boolean = false,
)

@Composable
fun DayStrip(
    days: List<DayCellData>,
    modifier: Modifier = Modifier,
    target: Double? = null,
    onDayClick: ((Int) -> Unit)? = null,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current

    if (target != null && target > 0.0) {
        val maxVal = (target * 1.25).coerceAtLeast(1.0)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(72.dp),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val y = size.height * (1f - (target / maxVal).toFloat().coerceIn(0f, 1f))
                drawLine(
                    color = t.muted,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                )
            }
            Row(
                modifier = Modifier.matchParentSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                days.forEachIndexed { idx, cell ->
                    val v = cell.value ?: 0.0
                    val frac = (v / maxVal).toFloat().coerceIn(0.05f, 1f)
                    val barColor by animateColorAsState(
                        targetValue = if (v >= target) t.kelp else t.current,
                        animationSpec = UpstreamMotion.standard(reduced),
                        label = "barColor",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(frac)
                            .clip(UpstreamShape.chip)
                            .background(barColor)
                            .then(
                                if (cell.isToday) Modifier.border(1.5.dp, t.text, UpstreamShape.chip)
                                else Modifier
                            )
                            .then(
                                if (onDayClick != null) Modifier.clickable { onDayClick(idx) } else Modifier
                            )
                            .semantics { contentDescription = cell.label },
                    )
                }
            }
        }
        return
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        days.forEachIndexed { idx, cell ->
            val cellColorTarget = if (cell.status != null) statusMeta(cell.status).color else t.surface2
            val cellColor by animateColorAsState(cellColorTarget, UpstreamMotion.standard(reduced), label = "dayCell")
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .clip(UpstreamShape.chip)
                    .background(cellColor)
                    .then(
                        if (cell.isToday) Modifier.border(2.dp, t.current, UpstreamShape.chip)
                        else Modifier
                    )
                    .then(
                        if (onDayClick != null) Modifier.clickable { onDayClick(idx) } else Modifier
                    )
                    .semantics { contentDescription = cell.label },
            )
        }
    }
}
