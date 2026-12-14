package com.kmab.upstream.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.runtime.ReliabilityInspector
import com.kmab.upstream.ui.components.QuickTemplateSheet
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme

@Composable
fun OnboardingScreen(
    onPickReminder: (Reminder, Long?) -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var page by remember { mutableIntStateOf(0) }
    var permIndex by remember { mutableIntStateOf(0) }
    var templateSheetOpen by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(ReliabilityInspector.inspect(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = ReliabilityInspector.inspect(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        status = ReliabilityInspector.inspect(context)
        permIndex = (permIndex + 1).coerceAtMost(3)
    }

    RiverBackground(modifier = modifier.fillMaxSize()) {
        when (page) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 32.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "upstream",
                        style = UpstreamTheme.type.m3.headlineMedium,
                        color = t.text,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    WaterlineIllustration(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "Everything that needs you, at the waterline",
                        style = UpstreamTheme.type.m3.headlineMedium,
                        color = t.text,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "upstream holds every reminder in one stream: meds, workouts, water, and live sources. What's next waits upstream. What's done drifts downstream.",
                        style = UpstreamTheme.type.m3.bodyLarge,
                        color = t.muted,
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                    Button(
                        onClick = {
                            status = ReliabilityInspector.inspect(context)
                            page = 1
                        },
                        shape = UpstreamShape.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = t.buoy,
                            contentColor = t.onBuoy,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                    ) {
                        Text("Set up reminders", style = UpstreamTheme.type.m3.labelLarge)
                    }
                }
            }
            else -> {
                val steps = listOf(
                    PermissionStepData(
                        icon = "notifications",
                        title = "Notifications",
                        reason = "So reminders can reach you.",
                        granted = status.notificationsAllowed,
                        onAllow = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                context.startActivity(ReliabilityInspector.notificationSettingsIntent(context))
                            }
                        },
                    ),
                    PermissionStepData(
                        icon = "alarm",
                        title = "Exact alarms",
                        reason = "So reminders arrive on the minute, not 15 minutes late.",
                        granted = status.exactAlarmsAllowed,
                        onAllow = {
                            context.startActivity(ReliabilityInspector.exactAlarmSettingsIntent(context))
                        },
                    ),
                    PermissionStepData(
                        icon = "battery_saver",
                        title = "Battery",
                        reason = "Some phones pause apps in the background. Optional.",
                        granted = status.batteryUnrestricted,
                        onAllow = {
                            runCatching {
                                context.startActivity(ReliabilityInspector.batteryOptimizationIntent(context))
                            }
                        },
                    ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 32.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Let upstream reach you",
                        style = UpstreamTheme.type.m3.headlineMedium,
                        color = t.text,
                    )
                    Text(
                        text = "Three permissions. You can change them anytime in Settings -> Reliability.",
                        style = UpstreamTheme.type.m3.bodyLarge,
                        color = t.muted,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    steps.forEachIndexed { idx, step ->
                        val isCurrent = idx == permIndex
                        val done = idx < permIndex || step.granted
                        Surface(
                            color = t.surface,
                            shape = UpstreamShape.card,
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent && !done) t.current else t.line,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (done) t.kelp.copy(alpha = 0.16f) else t.surface2,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = UpstreamIcons.byName(if (done) "check" else step.icon),
                                            contentDescription = null,
                                            tint = if (done) t.kelp else t.text,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = step.title,
                                            style = UpstreamTheme.type.m3.titleMedium,
                                            color = t.text,
                                        )
                                        Text(
                                            text = if (step.granted) "Allowed" else step.reason,
                                            style = UpstreamTheme.type.m3.bodyMedium,
                                            color = if (step.granted) t.kelp else t.muted,
                                        )
                                    }
                                }
                                if (isCurrent) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (step.granted) {
                                            Button(
                                                onClick = { permIndex = (permIndex + 1).coerceAtMost(3) },
                                                shape = UpstreamShape.button,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = t.buoy,
                                                    contentColor = t.onBuoy,
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text("Continue", style = UpstreamTheme.type.m3.labelLarge)
                                            }
                                        } else {
                                            Button(
                                                onClick = step.onAllow,
                                                shape = UpstreamShape.button,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = t.buoy,
                                                    contentColor = t.onBuoy,
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text("Allow", style = UpstreamTheme.type.m3.labelLarge)
                                            }
                                            TextButton(
                                                onClick = { permIndex = (permIndex + 1).coerceAtMost(3) },
                                                shape = UpstreamShape.button,
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text("Not now", color = t.muted, style = UpstreamTheme.type.m3.labelLarge)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { templateSheetOpen = true },
                        shape = UpstreamShape.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = t.buoy,
                            contentColor = t.onBuoy,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                    ) {
                        Text("Pick a first reminder", style = UpstreamTheme.type.m3.labelLarge)
                    }
                    TextButton(
                        onClick = onComplete,
                        shape = UpstreamShape.button,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Skip for now", color = t.muted, style = UpstreamTheme.type.m3.labelLarge)
                    }
                }
            }
        }
    }

    if (templateSheetOpen) {
        QuickTemplateSheet(
            onDismiss = { templateSheetOpen = false },
            onSelect = { template, delayMinutes ->
                templateSheetOpen = false
                onPickReminder(template, delayMinutes)
                onComplete()
            },
        )
    }
}

private data class PermissionStepData(
    val icon: String,
    val title: String,
    val reason: String,
    val granted: Boolean,
    val onAllow: () -> Unit,
)

@Composable
private fun WaterlineIllustration(modifier: Modifier = Modifier) {
    val t = UpstreamTheme.tokens
    Canvas(
        modifier = modifier.semantics {
            contentDescription =
                "A river with a waterline. A card waits at the line, rows of upcoming reminders sit below it."
        },
    ) {
        val w = size.width
        val h = size.height

        drawRoundRect(
            color = t.surface,
            topLeft = Offset(w * 0.12f, h * 0.14f),
            size = Size(w * 0.76f, h * 0.24f),
            cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
        )
        drawRoundRect(
            color = t.muted.copy(alpha = 0.35f),
            topLeft = Offset(w * 0.17f, h * 0.23f),
            size = Size(w * 0.30f, 10.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
        )
        drawRoundRect(
            color = t.buoy,
            topLeft = Offset(w * 0.62f, h * 0.21f),
            size = Size(w * 0.20f, 16.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )

        val wlY = h * 0.52f
        drawLine(
            color = t.buoy,
            start = Offset(w * 0.08f, wlY),
            end = Offset(w * 0.92f, wlY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = t.buoy,
            radius = 6.dp.toPx(),
            center = Offset(w * 0.08f, wlY),
        )

        val streamX = w * 0.22f
        drawLine(
            color = t.line,
            start = Offset(streamX, h * 0.60f),
            end = Offset(streamX, h * 0.96f),
            strokeWidth = 2.dp.toPx(),
        )
        val rowY = listOf(h * 0.67f, h * 0.80f, h * 0.93f)
        val widths = listOf(0.44f, 0.36f, 0.28f)
        rowY.forEachIndexed { idx, y ->
            drawRoundRect(
                color = t.muted.copy(alpha = 0.25f),
                topLeft = Offset(w * 0.11f, y - 5.dp.toPx()),
                size = Size(w * 0.08f, 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
            drawCircle(
                color = t.current,
                radius = 5.dp.toPx(),
                center = Offset(streamX, y),
            )
            drawRoundRect(
                color = t.muted.copy(alpha = 0.25f),
                topLeft = Offset(w * 0.28f, y - 5.dp.toPx()),
                size = Size(w * widths[idx], 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
        }
    }
}
