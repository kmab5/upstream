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
import androidx.compose.ui.graphics.compositeOver
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamColors
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object RiverBackgroundColors {
    fun ambientExtreme(tokens: UpstreamColors): Color =
        tokens.current.copy(alpha = if (tokens.isDark) 0.065f else 0.055f).compositeOver(tokens.bg)
}

@Composable
fun RiverBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current

    val angleA: Float
    val angleB: Float
    if (reduced) {
        angleA = 0.7f
        angleB = 3.8f
    } else {
        val infinite = rememberInfiniteTransition(label = "ambientGradient")
        val a by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 32_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitA",
        )
        val b by infinite.animateFloat(
            initialValue = (2.0 * PI).toFloat(),
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 44_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitB",
        )
        angleA = a
        angleB = b
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(color = t.bg)

            val radius = size.maxDimension * 0.95f

            val centerA = Offset(
                x = size.width * (0.68f + 0.14f * cos(angleA)),
                y = size.height * (0.28f + 0.12f * sin(angleA)),
            )
            val tintA = if (t.isDark) t.current.copy(alpha = 0.065f) else t.current.copy(alpha = 0.055f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tintA, Color.Transparent),
                    center = centerA,
                    radius = radius,
                ),
                center = centerA,
                radius = radius,
            )

            val centerB = Offset(
                x = size.width * (0.30f + 0.14f * cos(angleB)),
                y = size.height * (0.72f + 0.12f * sin(angleB)),
            )
            val tintB = if (t.isDark) t.surface2.copy(alpha = 0.18f) else t.surface.copy(alpha = 0.28f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(tintB, Color.Transparent),
                    center = centerB,
                    radius = radius,
                ),
                center = centerB,
                radius = radius,
            )
        }
        content()
    }
}
