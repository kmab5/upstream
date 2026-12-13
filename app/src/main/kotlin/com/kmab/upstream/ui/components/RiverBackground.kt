package com.kmab.upstream.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.PI
import kotlin.math.sin

object RiverBackgroundColors {
    val DeepBgTop = Color(0xFF112D35)
    val DeepBgBottom = Color(0xFF08181C)
    val ShallowBgTop = Color(0xFFF2F7F5)
    val ShallowBgBottom = Color(0xFFDFEAE6)
}

@Composable
fun RiverBackground(
    modifier: Modifier = Modifier,
    scrollOffsetPx: Float = 0f,
    stir: Float = 0f,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val clampedStir = stir.coerceIn(0f, 1f)

    val phaseSlow: Float
    val phaseCounter: Float
    if (reduced) {
        phaseSlow = 0f
        phaseCounter = 0f
    } else {
        val infinite = rememberInfiniteTransition(label = "riverBg")
        val p1 by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 20_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "riverContour1",
        )
        val p2 by infinite.animateFloat(
            initialValue = (2.0 * PI).toFloat(),
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "riverContour2",
        )
        phaseSlow = p1
        phaseCounter = p2
    }

    val topColor = if (t.isDark) RiverBackgroundColors.DeepBgTop else RiverBackgroundColors.ShallowBgTop
    val bottomColor = if (t.isDark) RiverBackgroundColors.DeepBgBottom else RiverBackgroundColors.ShallowBgBottom

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, t.bg, bottomColor),
                ),
            )

            // Soft atmospheric water-light washes
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        t.current.copy(alpha = if (t.isDark) 0.11f else 0.09f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.16f),
                    radius = size.maxDimension * 0.58f,
                ),
                center = Offset(size.width * 0.84f, size.height * 0.16f),
                radius = size.maxDimension * 0.58f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        t.current.copy(alpha = 0.05f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.78f),
                    radius = size.maxDimension * 0.52f,
                ),
                center = Offset(size.width * 0.14f, size.height * 0.78f),
                radius = size.maxDimension * 0.52f,
            )

            // Soft translucent river ribbon wash
            val ribbonBaseY = size.height * 0.42f - ((scrollOffsetPx * 0.12f) % (size.height * 0.35f))
            val ribbonHalf = 34.dp.toPx()
            val ribbonPath = Path().apply {
                val steps = 36
                for (i in 0..steps) {
                    val frac = i / steps.toFloat()
                    val x = frac * size.width
                    val wave = sin(frac * 2.2 * PI + phaseSlow).toFloat() * (14.dp.toPx() + 6.dp.toPx() * clampedStir)
                    val y = ribbonBaseY - ribbonHalf + wave
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                for (i in steps downTo 0) {
                    val frac = i / steps.toFloat()
                    val x = frac * size.width
                    val wave = sin(frac * 2.2 * PI + phaseSlow + 0.6).toFloat() * (14.dp.toPx() + 6.dp.toPx() * clampedStir)
                    val y = ribbonBaseY + ribbonHalf + wave
                    lineTo(x, y)
                }
                close()
            }
            drawPath(
                path = ribbonPath,
                color = t.current.copy(alpha = 0.035f),
            )

            // Five organic river-current contour waves
            val contours = 5
            val baseAlphas = if (t.isDark) {
                floatArrayOf(0.07f, 0.09f, 0.11f, 0.085f, 0.07f)
            } else {
                floatArrayOf(0.06f, 0.08f, 0.10f, 0.075f, 0.06f)
            }
            val yFracs = floatArrayOf(0.18f, 0.34f, 0.52f, 0.68f, 0.84f)
            val parallax = scrollOffsetPx * 0.12f
            val cycleH = size.height * 0.25f

            for (idx in 0 until contours) {
                val isEven = idx % 2 == 0
                val p = if (isEven) phaseSlow + idx * 0.85f else phaseCounter + idx * 1.1f
                val cycles = 1.6f + (idx % 3) * 0.55f
                val amp = (9f + (idx % 3) * 4f).dp.toPx() * (1f + 0.45f * clampedStir)
                val yShift = ((parallax * (0.7f + idx * 0.12f)) % cycleH)
                val baseY = (size.height * yFracs[idx] - yShift + size.height) % size.height
                val path = Path()
                val steps = 40
                for (s in 0..steps) {
                    val frac = s / steps.toFloat()
                    val x = frac * size.width
                    val y = baseY + sin(frac * cycles * 2.0 * PI + p).toFloat() * amp
                    if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = t.current.copy(alpha = baseAlphas[idx]),
                    style = Stroke(
                        width = if (idx == 2) 2.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    ),
                )
            }
        }
        content()
    }
}
