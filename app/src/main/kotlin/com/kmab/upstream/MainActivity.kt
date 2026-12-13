package com.kmab.upstream

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.ui.nav.UpstreamAppShell
import com.kmab.upstream.ui.theme.UpstreamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as UpstreamApplication).container
        setContent {
            val themeMode by container.settingsStore.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val reduceMotion by container.settingsStore.reduceMotion.collectAsState(initial = false)
            var themeOverride by remember { mutableStateOf<ThemeMode?>(null) }

            val effectiveMode = themeOverride ?: themeMode
            val dark = when (effectiveMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            UpstreamTheme(dark = dark, reduceMotionPref = reduceMotion) {
                UpstreamAppShell(
                    container = container,
                    themeOverride = themeOverride,
                    onThemeOverride = { themeOverride = it },
                )
            }
        }
    }
}
