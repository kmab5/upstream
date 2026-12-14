package com.kmab.upstream.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kmab.upstream.BuildConfig
import com.kmab.upstream.data.prefs.LastWakeInfo
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.runtime.ReliabilityInspector
import com.kmab.upstream.runtime.ReliabilityStatus
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    reliability: ReliabilityStatus,
    lastWake: LastWakeInfo?,
    onBack: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onOpenReliability: () -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val context = LocalContext.current
    val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    val reliabilitySummary = if (reliability.allEssentialReady) {
        if (lastWake != null) {
            val wakeTime = fmt.format(Instant.ofEpochMilli(lastWake.atEpochMs).atZone(ZoneId.systemDefault()))
            val delaySec = lastWake.expectedAtEpochMs?.let { (lastWake.atEpochMs - it) / 1_000L } ?: 0L
            val timing = if (delaySec <= 60L) "on time" else "${delaySec / 60} min late"
            "All set · last wake $wakeTime, $timing"
        } else {
            "All set · ready for scheduled wakes"
        }
    } else {
        "Needs attention · tap to review permissions"
    }

    RiverBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Settings", style = UpstreamTheme.type.m3.headlineMedium, color = t.text) },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = UpstreamIcons.byName("arrow_back"),
                                contentDescription = "Back",
                                tint = t.text,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = t.text,
                    ),
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = UpstreamSpace.gutter, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance", style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                    val options = listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.LIGHT to "Shallow",
                        ThemeMode.DARK to "Deep",
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { idx, (mode, label) ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = t.current.copy(alpha = if (t.isDark) 0.22f else 0.14f),
                                    activeContentColor = t.current,
                                    activeBorderColor = t.current,
                                    inactiveContainerColor = t.surface,
                                    inactiveContentColor = t.text,
                                    inactiveBorderColor = t.line,
                                ),
                            ) {
                                Text(label, style = UpstreamTheme.type.m3.labelLarge)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reminders arrive on time", style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                    SettingsRow(
                        icon = "verified",
                        title = "Reliability",
                        subtitle = reliabilitySummary,
                        onClick = onOpenReliability,
                    )
                    SettingsRow(
                        icon = "notifications",
                        title = "Notification sounds and channels",
                        subtitle = "Opens Android channel settings",
                        onClick = { context.startActivity(ReliabilityInspector.notificationSettingsIntent(context)) },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("About", style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                    SettingsRow(
                        icon = "info",
                        title = "upstream ${BuildConfig.VERSION_NAME}",
                        subtitle = "by kmab · M2 Firing",
                        showChevron = false,
                        onClick = null,
                    )
                    SettingsRow(
                        icon = "replay",
                        title = "Replay onboarding",
                        subtitle = "Review waterline intro and permission steps",
                        onClick = onReplayOnboarding,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: String,
    title: String,
    subtitle: String,
    showChevron: Boolean = true,
    onClick: (() -> Unit)?,
) {
    val t = UpstreamTheme.tokens
    Surface(
        color = t.surface,
        shape = UpstreamShape.card,
        border = BorderStroke(1.dp, t.line),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = UpstreamIcons.byName(icon),
                contentDescription = null,
                tint = t.muted,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = UpstreamTheme.type.m3.bodyLarge, color = t.text)
                Text(subtitle, style = UpstreamTheme.type.m3.bodyMedium, color = t.muted)
            }
            if (showChevron) {
                Icon(
                    imageVector = UpstreamIcons.byName("chevron_right"),
                    contentDescription = null,
                    tint = t.muted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
