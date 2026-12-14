package com.kmab.upstream.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LocalUpstreamColors = compositionLocalOf { DeepColors }
private val LocalUpstreamType = compositionLocalOf { DefaultUpstreamTypography }

object UpstreamTheme {
    val tokens: UpstreamColors
        @Composable
        @ReadOnlyComposable
        get() = LocalUpstreamColors.current

    val type: UpstreamTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalUpstreamType.current

    /** Switch colours overridden to `current` — never `buoy` (visual §2 HANDOFF). */
    @Composable
    fun switchColors(): SwitchColors {
        val t = tokens
        return SwitchDefaults.colors(
            checkedThumbColor = t.onCurrent,
            checkedTrackColor = t.current,
            checkedBorderColor = t.current,
            uncheckedThumbColor = t.line2,
            uncheckedTrackColor = t.surface2,
            uncheckedBorderColor = t.line2,
        )
    }

    /** FilterChip colours overridden to `current` — never `buoy` (visual §2 HANDOFF). */
    @Composable
    fun filterChipColors(): SelectableChipColors {
        val t = tokens
        return FilterChipDefaults.filterChipColors(
            containerColor = t.surface,
            labelColor = t.text,
            iconColor = t.muted,
            selectedContainerColor = t.current.copy(alpha = if (t.isDark) 0.22f else 0.14f),
            selectedLabelColor = t.current,
            selectedLeadingIconColor = t.current,
        )
    }
}

@Composable
fun UpstreamTheme(
    dark: Boolean = isSystemInDarkTheme(),
    reduceMotionPref: Boolean = false,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val systemAnimOff = runCatching {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    val reduced = reduceMotionPref || systemAnimOff

    val target = if (dark) DeepColors else ShallowColors
    val animSpec = UpstreamMotion.standard<Color>(reduced)

    val bg by animateColorAsState(target.bg, animSpec, label = "bg")
    val surface by animateColorAsState(target.surface, animSpec, label = "surface")
    val surface2 by animateColorAsState(target.surface2, animSpec, label = "surface2")
    val line by animateColorAsState(target.line, animSpec, label = "line")
    val line2 by animateColorAsState(target.line2, animSpec, label = "line2")
    val text by animateColorAsState(target.text, animSpec, label = "text")
    val muted by animateColorAsState(target.muted, animSpec, label = "muted")
    val dim by animateColorAsState(target.dim, animSpec, label = "dim")
    val buoy by animateColorAsState(target.buoy, animSpec, label = "buoy")
    val onBuoy by animateColorAsState(target.onBuoy, animSpec, label = "onBuoy")
    val current by animateColorAsState(target.current, animSpec, label = "current")
    val onCurrent by animateColorAsState(target.onCurrent, animSpec, label = "onCurrent")
    val kelp by animateColorAsState(target.kelp, animSpec, label = "kelp")
    val onKelp by animateColorAsState(target.onKelp, animSpec, label = "onKelp")
    val held by animateColorAsState(target.held, animSpec, label = "held")
    val onHeld by animateColorAsState(target.onHeld, animSpec, label = "onHeld")
    val missed by animateColorAsState(target.missed, animSpec, label = "missed")
    val onMissed by animateColorAsState(target.onMissed, animSpec, label = "onMissed")

    val animatedTokens = target.copy(
        bg = bg,
        surface = surface,
        surface2 = surface2,
        line = line,
        line2 = line2,
        text = text,
        muted = muted,
        dim = dim,
        buoy = buoy,
        onBuoy = onBuoy,
        current = current,
        onCurrent = onCurrent,
        kelp = kelp,
        onKelp = onKelp,
        held = held,
        onHeld = onHeld,
        missed = missed,
        onMissed = onMissed,
    )

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = buoy,
            onPrimary = onBuoy,
            secondary = current,
            onSecondary = onCurrent,
            tertiary = kelp,
            onTertiary = onKelp,
            background = bg,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surface2,
            onSurfaceVariant = muted,
            surfaceContainer = surface,
            surfaceContainerHigh = surface2,
            outline = line2,
            outlineVariant = line,
            error = missed,
            onError = onMissed,
        )
    } else {
        lightColorScheme(
            primary = buoy,
            onPrimary = onBuoy,
            secondary = current,
            onSecondary = onCurrent,
            tertiary = kelp,
            onTertiary = onKelp,
            background = bg,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surface2,
            onSurfaceVariant = muted,
            surfaceContainer = surface,
            surfaceContainerHigh = surface2,
            outline = line2,
            outlineVariant = line,
            error = missed,
            onError = onMissed,
        )
    }

    CompositionLocalProvider(
        LocalUpstreamColors provides animatedTokens,
        LocalUpstreamType provides DefaultUpstreamTypography,
        LocalReducedMotion provides reduced,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DefaultUpstreamTypography.m3,
            shapes = UpstreamShape.m3,
            content = content,
        )
    }
}
