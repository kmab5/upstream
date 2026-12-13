package com.kmab.upstream.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf

object UpstreamMotion {
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val emphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val quickMs = 120
    const val standardMs = 240
    const val settleMs = 420
    const val levelMs = 600

    const val driftMs = 9_000
    const val breathMs = 3_600
    const val flowMs = 7_000
    const val bobMs = 5_500

    fun <T> quick(reduced: Boolean): TweenSpec<T> =
        tween(durationMillis = if (reduced) 0 else quickMs, easing = emphasized)

    fun <T> standard(reduced: Boolean): TweenSpec<T> =
        tween(durationMillis = if (reduced) 0 else standardMs, easing = emphasized)

    fun <T> settle(reduced: Boolean): TweenSpec<T> =
        tween(durationMillis = if (reduced) 0 else settleMs, easing = emphasized)

    fun <T> level(reduced: Boolean): SpringSpec<T> =
        spring(dampingRatio = 0.85f, stiffness = if (reduced) 10_000f else 200f)

    fun <T> gestureSpring(reduced: Boolean): SpringSpec<T> =
        spring(dampingRatio = 0.7f, stiffness = if (reduced) 10_000f else 400f)
}

val LocalReducedMotion = staticCompositionLocalOf { false }
