package com.kmab.upstream.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.kmab.upstream.engine.model.ReminderColor

@Immutable
data class UpstreamColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val line2: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    val buoy: Color,
    val onBuoy: Color,
    val current: Color,
    val onCurrent: Color,
    val kelp: Color,
    val onKelp: Color,
    val held: Color,
    val onHeld: Color,
    val missed: Color,
    val onMissed: Color,
    val tintAlpha: Float,
    val reminderDiscAlpha: Float,
    val rcRose: Color,
    val rcSand: Color,
    val rcSun: Color,
    val rcLime: Color,
    val rcMint: Color,
    val rcTeal: Color,
    val rcSky: Color,
    val rcIndigo: Color,
    val rcIris: Color,
    val rcOrchid: Color,
) {
    fun reminderColor(color: ReminderColor): Color = when (color) {
        ReminderColor.ROSE -> rcRose
        ReminderColor.SAND -> rcSand
        ReminderColor.SUN -> rcSun
        ReminderColor.LIME -> rcLime
        ReminderColor.MINT -> rcMint
        ReminderColor.TEAL -> rcTeal
        ReminderColor.SKY -> rcSky
        ReminderColor.INDIGO -> rcIndigo
        ReminderColor.IRIS -> rcIris
        ReminderColor.ORCHID -> rcOrchid
    }
}

val DeepColors = UpstreamColors(
    isDark = true,
    bg = Color(0xFF0D2227),
    surface = Color(0xFF12303A),
    surface2 = Color(0xFF19404A),
    line = Color(0xFF24505B),
    line2 = Color(0xFF3A6B75),
    text = Color(0xFFE6F0EE),
    muted = Color(0xFF9DBAB6),
    dim = Color(0xFF6B8E8A),
    buoy = Color(0xFFFF6A2B),
    onBuoy = Color(0xFF1C0900),
    current = Color(0xFF63CFE3),
    onCurrent = Color(0xFF04232B),
    kelp = Color(0xFF6FD49B),
    onKelp = Color(0xFF03200F),
    held = Color(0xFFB4A9F5),
    onHeld = Color(0xFF140F38),
    missed = Color(0xFFF28B82),
    onMissed = Color(0xFF2B0705),
    tintAlpha = 0.12f,
    reminderDiscAlpha = 0.22f,
    rcRose = Color(0xFFF49AB8),
    rcSand = Color(0xFFE3C38F),
    rcSun = Color(0xFFEBD35E),
    rcLime = Color(0xFFB5DB6A),
    rcMint = Color(0xFF73DDB4),
    rcTeal = Color(0xFF5CD3CC),
    rcSky = Color(0xFF7EC3F7),
    rcIndigo = Color(0xFF9DA8F8),
    rcIris = Color(0xFFC3A0F5),
    rcOrchid = Color(0xFFEE9BE3),
)

val ShallowColors = UpstreamColors(
    isDark = false,
    bg = Color(0xFFF3F7F6),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFE7F0EE),
    line = Color(0xFFD2E1DE),
    line2 = Color(0xFFA7BFBA),
    text = Color(0xFF0D2328),
    muted = Color(0xFF3E5E5A),
    dim = Color(0xFF6C8A86),
    buoy = Color(0xFFC84610),
    onBuoy = Color(0xFFFFFFFF),
    current = Color(0xFF0A6E86),
    onCurrent = Color(0xFFFFFFFF),
    kelp = Color(0xFF1A7A4C),
    onKelp = Color(0xFFFFFFFF),
    held = Color(0xFF564BC2),
    onHeld = Color(0xFFFFFFFF),
    missed = Color(0xFFB33934),
    onMissed = Color(0xFFFFFFFF),
    tintAlpha = 0.045f,
    reminderDiscAlpha = 0.13f,
    rcRose = Color(0xFFB3325F),
    rcSand = Color(0xFF8A6421),
    rcSun = Color(0xFF7A6600),
    rcLime = Color(0xFF4F7A10),
    rcMint = Color(0xFF19795A),
    rcTeal = Color(0xFF0F7671),
    rcSky = Color(0xFF1F6BAD),
    rcIndigo = Color(0xFF4652C2),
    rcIris = Color(0xFF7442C0),
    rcOrchid = Color(0xFF9C3592),
)
