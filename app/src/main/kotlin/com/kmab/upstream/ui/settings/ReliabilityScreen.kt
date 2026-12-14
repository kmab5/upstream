package com.kmab.upstream.ui.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kmab.upstream.data.prefs.LastWakeInfo
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.runtime.ReliabilityInspector
import com.kmab.upstream.runtime.ReliabilityStatus
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.components.StatusChip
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
fun ReliabilityScreen(
    reliability: ReliabilityStatus,
    lastWake: LastWakeInfo?,
    onBack: () -> Unit,
    onRefreshStatus: () -> Unit,
    onRunCheckNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    RiverBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text("Reliability", style = UpstreamTheme.type.m3.headlineMedium, color = t.text) },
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Open this when a reminder didn't arrive. Each item affects whether upstream can wake on time.",
                    style = UpstreamTheme.type.m3.bodyMedium,
                    color = t.muted,
                )

                Surface(
                    color = t.surface,
                    shape = UpstreamShape.card,
                    border = BorderStroke(1.dp, t.line),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Last wake", style = UpstreamTheme.type.m3.labelMedium, color = t.muted)
                        if (lastWake != null) {
                            val zone = ZoneId.systemDefault()
                            val wakeTime = fmt.format(Instant.ofEpochMilli(lastWake.atEpochMs).atZone(zone))
                            val delaySec = lastWake.expectedAtEpochMs?.let { (lastWake.atEpochMs - it) / 1_000L } ?: 0L
                            val onTime = delaySec <= 60L
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(wakeTime, style = UpstreamTheme.type.displayTime, color = t.text)
                                StatusChip(
                                    status = if (onTime) OccurrenceStatus.ANSWERED else OccurrenceStatus.PENDING,
                                    labelOverride = if (onTime) "On time" else "Delayed ${delaySec / 60} min",
                                )
                            }
                            val nextText = lastWake.nextWakeEpochMs?.let {
                                "Next scheduled wake: ${fmt.format(Instant.ofEpochMilli(it).atZone(zone))}"
                            } ?: "No future wake scheduled"
                            Text(
                                text = "$nextText · ${lastWake.reason.lowercase().replace('_', ' ')}",
                                style = UpstreamTheme.type.m3.bodyMedium,
                                color = t.muted,
                            )
                        } else {
                            Text("Not woken yet", style = UpstreamTheme.type.m3.titleLarge, color = t.text)
                        }
                        FilledTonalButton(
                            onClick = onRunCheckNow,
                            shape = UpstreamShape.button,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = t.current.copy(alpha = if (t.isDark) 0.22f else 0.14f),
                                contentColor = t.current,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Run check now", style = UpstreamTheme.type.m3.labelLarge)
                        }
                    }
                }

                ReliabilityItem(
                    ok = reliability.notificationsAllowed,
                    title = if (reliability.notificationsAllowed) "Notifications allowed" else "Notifications are off",
                    why = "Without this, nothing reaches you.",
                    fixLabel = "Fix",
                    onFix = { context.startActivity(ReliabilityInspector.notificationSettingsIntent(context)) },
                )
                ReliabilityItem(
                    ok = reliability.exactAlarmsAllowed,
                    title = if (reliability.exactAlarmsAllowed) "Exact alarms allowed" else "Exact alarms disabled",
                    why = "Lets reminders fire on the minute.",
                    fixLabel = "Fix",
                    onFix = { context.startActivity(ReliabilityInspector.exactAlarmSettingsIntent(context)) },
                )
                ReliabilityItem(
                    ok = reliability.batteryUnrestricted,
                    title = if (reliability.batteryUnrestricted) "Battery optimisation is off" else "Battery optimisation is on",
                    why = "Some phones delay apps in the background. Turning it off for upstream helps.",
                    fixLabel = "Turn off",
                    onFix = {
                        runCatching { context.startActivity(ReliabilityInspector.batteryOptimizationIntent(context)) }
                    },
                )
                ReliabilityItem(
                    ok = reliability.bootRescheduleReady,
                    title = "Restarts after reboot",
                    why = "Reminders reschedule when the phone starts.",
                    fixLabel = null,
                    onFix = null,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ReliabilityItem(
                        ok = reliability.fullScreenIntentAllowed,
                        title = if (reliability.fullScreenIntentAllowed) "Full-screen alarms allowed" else "Full-screen alarms disabled",
                        why = "Needed only for alarm-style reminders.",
                        fixLabel = "Allow",
                        onFix = { context.startActivity(ReliabilityInspector.fullScreenIntentSettingsIntent(context)) },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReliabilityItem(
    ok: Boolean,
    title: String,
    why: String,
    fixLabel: String?,
    onFix: (() -> Unit)?,
) {
    val t = UpstreamTheme.tokens
    Surface(
        color = t.surface,
        shape = UpstreamShape.card,
        border = BorderStroke(1.dp, if (ok) t.line else t.buoy.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = UpstreamIcons.byName(if (ok) "check_circle" else "error"),
                contentDescription = null,
                tint = if (ok) t.kelp else t.buoy,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = UpstreamTheme.type.m3.bodyLarge, color = t.text)
                Text(why, style = UpstreamTheme.type.m3.bodyMedium, color = t.muted)
            }
            if (!ok && fixLabel != null && onFix != null) {
                FilledTonalButton(
                    onClick = onFix,
                    shape = UpstreamShape.button,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = t.surface2,
                        contentColor = t.text,
                    ),
                    border = BorderStroke(1.dp, t.line),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(fixLabel, style = UpstreamTheme.type.m3.labelLarge)
                }
            }
        }
    }
}
