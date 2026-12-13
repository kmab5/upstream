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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamColors
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class AmbientGradientState(
    val angleA: Float = 0.7f,
    val angleB: Float = 3.8f,
    val angleC: Float = 1.9f,
)

data class AmbientViewport(
    val originInRoot: Offset = Offset.Zero,
    val size: Size = Size.Zero,
)

val LocalAmbientGradient = compositionLocalOf { AmbientGradientState() }
val LocalAmbientViewport = compositionLocalOf { AmbientViewport() }

object RiverBackgroundColors {
    fun ambientExtreme(tokens: UpstreamColors): Color =
        tokens.current.copy(alpha = if (tokens.isDark) 0.16f else 0.12f).compositeOver(tokens.bg)
}

fun DrawScope.drawAmbientBackground(
    tokens: UpstreamColors,
    state: AmbientGradientState,
    viewportSize: Size,
    localOffset: Offset,
) {
    drawRect(color = tokens.bg)

    val w = if (viewportSize.width > 1f) viewportSize.width else size.width
    val h = if (viewportSize.height > 1f) viewportSize.height else size.height
    if (w <= 1f || h <= 1f) return

    fun drawBloom(color: Color, alpha: Float, center: Offset, radius: Float) {
        val safeRadius = radius.coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to color.copy(alpha = alpha),
                0.5f to color.copy(alpha = alpha * 0.4f),
                1.0f to Color.Transparent,
                center = center,
                radius = safeRadius,
            ),
            center = center,
            radius = safeRadius,
        )
    }

    drawBloom(
        color = tokens.current,
        alpha = if (tokens.isDark) 0.16f else 0.12f,
        center = Offset(
            x = w * (0.53f + 0.31f * cos(state.angleA)) - localOffset.x,
            y = h * (0.38f + 0.24f * sin(state.angleA)) - localOffset.y,
        ),
        radius = w * 0.95f,
    )
    drawBloom(
        color = tokens.kelp,
        alpha = if (tokens.isDark) 0.11f else 0.09f,
        center = Offset(
            x = w * (0.49f + 0.33f * cos(state.angleB)) - localOffset.x,
            y = h * (0.66f + 0.22f * sin(state.angleB)) - localOffset.y,
        ),
        radius = w * 0.90f,
    )
    drawBloom(
        color = tokens.buoy,
        alpha = if (tokens.isDark) 0.06f else 0.05f,
        center = Offset(
            x = w * (0.50f + 0.30f * cos(state.angleC)) - localOffset.x,
            y = h * (0.50f + 0.26f * sin(state.angleC)) - localOffset.y,
        ),
        radius = w * 0.80f,
    )
}

@Composable
fun RiverBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    var viewport by remember { mutableStateOf(AmbientViewport()) }

    val gradientState = if (reduced) {
        AmbientGradientState()
    } else {
        val infinite = rememberInfiniteTransition(label = "ambientGradient")
        val a by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 14_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitA",
        )
        val b by infinite.animateFloat(
            initialValue = (2.0 * PI).toFloat(),
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 19_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitB",
        )
        val c by infinite.animateFloat(
            initialValue = 1.2f,
            targetValue = 1.2f + (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 23_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitC",
        )
        AmbientGradientState(angleA = a, angleB = b, angleC = c)
    }

    CompositionLocalProvider(
        LocalAmbientGradient provides gradientState,
        LocalAmbientViewport provides viewport,
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    viewport = AmbientViewport(
                        originInRoot = coords.positionInRoot(),
                        size = coords.size.toSize(),
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawAmbientBackground(
                    tokens = t,
                    state = gradientState,
                    viewportSize = viewport.size,
                    localOffset = Offset.Zero,
                )
            }
            content()
        }
    }
}
