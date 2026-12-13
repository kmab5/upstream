package com.kmab.upstream.ui.components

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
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

    val infinite = rememberInfiniteTransition(label = "waterline")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = UpstreamMotion.driftMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "drift",
    )
    val breath by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )

    val condenseProgress by animateFloatAsState(
        targetValue = if (condensed) 1f else 0f,
        animationSpec = UpstreamMotion.standard(reduced),
        label = "condense",
    )

    val phase = if (reduced) 0f else drift
    val dotScale = if (reduced) 1f else breath
    val waveAmpDp = 1f + 3f * stir.coerceIn(0f, 1f)
    val fontSizeSp = 44f - 14f * condenseProgress
    val lineHeightSp = 48f - 14f * condenseProgress
    val timeStyle: TextStyle = with(density) {
        UpstreamTheme.type.displayTime.copy(
            fontSize = fontSizeSp.toDouble().let { androidx.compose.ui.unit.TextUnit(it.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp) },
            lineHeight = lineHeightSp.toDouble().let { androidx.compose.ui.unit.TextUnit(it.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp) },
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

    Surface(
        color = t.bg,
        modifier = modifier
            .fillMaxWidth()
            .then(if (condensed) Modifier.shadow(4.dp) else Modifier)
            .background(t.bg)
            .padding(horizontal = UpstreamSpace.gutter, vertical = if (condensed) 6.dp else 10.dp)
            .clearAndSetSemantics {
                contentDescription = semanticText
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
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
                    .height(14.dp),
            ) {
                val midY = size.height / 2f
                val dotRadius = 5.dp.toPx() * dotScale
                val startX = dotRadius + 2.dp.toPx()
                val amp = waveAmpDp.dp.toPx()
                val strokeW = 2.dp.toPx()
                val wavelengths = 6f

                val path = Path()
                val steps = 72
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
                drawCircle(
                    color = t.buoy,
                    radius = dotRadius,
                    center = Offset(startX, midY),
                )
            }
        }
    }
}
