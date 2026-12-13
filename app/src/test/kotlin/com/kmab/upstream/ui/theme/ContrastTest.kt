package com.kmab.upstream.ui.theme

import androidx.compose.ui.graphics.Color
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.ui.components.RiverBackgroundColors
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ContrastTest {
    private fun linearize(c: Float): Double =
        if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(color: Color): Double =
        0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun assertContrast(label: String, fg: Color, bg: Color, minRatio: Double) {
        val actual = ratio(fg, bg)
        assertTrue("$label contrast ${"%.2f".format(actual)} < $minRatio", actual >= minRatio)
    }

    @Test
    fun all_pairs_pass_wcag_in_deep_and_shallow() {
        for ((schemeName, tokens) in listOf("Deep" to DeepColors, "Shallow" to ShallowColors)) {
            val neutrals = listOf(
                "bg" to tokens.bg,
                "surface" to tokens.surface,
                "surface2" to tokens.surface2,
            ) + if (tokens.isDark) {
                listOf(
                    "RiverBgTop" to RiverBackgroundColors.DeepBgTop,
                    "RiverBgBottom" to RiverBackgroundColors.DeepBgBottom,
                )
            } else {
                listOf(
                    "RiverBgTop" to RiverBackgroundColors.ShallowBgTop,
                    "RiverBgBottom" to RiverBackgroundColors.ShallowBgBottom,
                )
            }
            for ((bgName, bg) in neutrals) {
                assertContrast("$schemeName text on $bgName", tokens.text, bg, 4.5)
                assertContrast("$schemeName muted on $bgName", tokens.muted, bg, 4.5)
            }

            val meanings = listOf(
                Triple("buoy", tokens.buoy, tokens.onBuoy),
                Triple("current", tokens.current, tokens.onCurrent),
                Triple("kelp", tokens.kelp, tokens.onKelp),
                Triple("held", tokens.held, tokens.onHeld),
                Triple("missed", tokens.missed, tokens.onMissed),
            )
            for ((name, color, onColor) in meanings) {
                assertContrast("$schemeName on-$name on $name", onColor, color, 4.5)
                assertContrast("$schemeName $name on surface", color, tokens.surface, 4.5)
                assertContrast("$schemeName $name on bg", color, tokens.bg, 3.0)
            }

            for (rc in ReminderColor.entries) {
                val c = tokens.reminderColor(rc)
                assertContrast("$schemeName rc-$rc on surface", c, tokens.surface, 3.0)
                assertContrast("$schemeName rc-$rc on bg", c, tokens.bg, 3.0)
            }
        }
    }
}
