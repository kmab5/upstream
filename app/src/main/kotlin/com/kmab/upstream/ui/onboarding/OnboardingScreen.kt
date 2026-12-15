package com.kmab.upstream.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.runtime.ReliabilityInspector
import com.kmab.upstream.runtime.ReliabilityStatus
import com.kmab.upstream.ui.components.QuickTemplateSheet
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OnboardingScreen(
    onPickReminder: (Reminder, Long?) -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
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

    val permSteps = listOf(
        PermissionStepData(
            icon = "notifications",
            title = "Notifications",
            reason = "So reminders can reach you on time.",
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
            reason = "Prevents background sleep delays. Optional.",
            granted = status.batteryUnrestricted,
            onAllow = {
                runCatching {
                    context.startActivity(ReliabilityInspector.batteryOptimizationIntent(context))
                }
            },
        ),
    )

    RiverBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimatedVisibility(
                        visible = page > 0,
                        enter = fadeIn(tween(220)) + slideInHorizontally { -16 },
                        exit = fadeOut(tween(160)) + slideOutHorizontally { -16 },
                    ) {
                        IconButton(
                            onClick = { page = (page - 1).coerceAtLeast(0) },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = UpstreamIcons.byName("arrow_back"),
                                contentDescription = "Back",
                                tint = t.text,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.padding(start = if (page == 0) 8.dp else 0.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(3) { idx ->
                            val selected = idx == page
                            val passed = idx < page
                            val pillWidth by animateDpAsState(
                                targetValue = if (selected) 24.dp else 8.dp,
                                animationSpec = tween(if (reduced) 1 else 260, easing = FastOutSlowInEasing),
                                label = "stepWidth",
                            )
                            val pillColor by animateColorAsState(
                                targetValue = when {
                                    selected -> t.buoy
                                    passed -> t.current
                                    else -> t.line2
                                },
                                animationSpec = tween(if (reduced) 1 else 240),
                                label = "stepColor",
                            )
                            Box(
                                modifier = Modifier
                                    .width(pillWidth)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .background(pillColor),
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onComplete,
                    shape = UpstreamShape.button,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Skip",
                        style = UpstreamTheme.type.m3.labelLarge,
                        color = t.muted,
                    )
                }
            }

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = if (reduced) 1 else 360,
                        easing = FastOutSlowInEasing,
                    )
                    val fadeSpec = tween<Float>(
                        durationMillis = if (reduced) 1 else 300,
                        easing = FastOutSlowInEasing,
                    )
                    (slideInHorizontally(slideSpec) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(fadeSpec))
                        .togetherWith(
                            slideOutHorizontally(slideSpec) { w -> if (forward) -w / 4 else w / 4 } + fadeOut(fadeSpec)
                        )
                },
                label = "onboardingHero",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(min = 190.dp),
            ) { currentPage ->
                when (currentPage) {
                    0 -> WaterlineHeroStage(modifier = Modifier.fillMaxSize())
                    1 -> PermissionsHeroStage(status = status, modifier = Modifier.fillMaxSize())
                    else -> StreamReadyHeroStage(modifier = Modifier.fillMaxSize())
                }
            }

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(
                        durationMillis = if (reduced) 1 else 340,
                        easing = FastOutSlowInEasing,
                    )
                    val fadeSpec = tween<Float>(
                        durationMillis = if (reduced) 1 else 260,
                        easing = FastOutSlowInEasing,
                    )
                    (slideInHorizontally(slideSpec) { w -> if (forward) w / 5 else -w / 5 } + fadeIn(fadeSpec))
                        .togetherWith(
                            slideOutHorizontally(slideSpec) { w -> if (forward) -w / 5 else w / 5 } + fadeOut(fadeSpec)
                        )
                },
                label = "onboardingBody",
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
            ) { currentPage ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (currentPage) {
                        0 -> {
                            Text(
                                text = "upstream",
                                style = UpstreamTheme.type.m3.labelLarge,
                                color = t.buoy,
                            )
                            Text(
                                text = "Everything that needs you, at the waterline",
                                style = UpstreamTheme.type.m3.headlineMedium,
                                color = t.text,
                            )
                            Text(
                                text = "One quiet stream for meds, workouts, hydration, and live signals. What is coming floats upstream; what is handled drifts down.",
                                style = UpstreamTheme.type.m3.bodyLarge,
                                color = t.muted,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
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

                        1 -> {
                            Text(
                                text = "Let upstream reach you",
                                style = UpstreamTheme.type.m3.headlineMedium,
                                color = t.text,
                            )
                            Text(
                                text = "Three quick permissions so reminders arrive on the minute.",
                                style = UpstreamTheme.type.m3.bodyMedium,
                                color = t.muted,
                            )
                            permSteps.forEachIndexed { idx, step ->
                                val isCurrent = idx == permIndex
                                val done = idx < permIndex || step.granted
                                Surface(
                                    color = t.surface,
                                    shape = UpstreamShape.card,
                                    shadowElevation = if (t.isDark) 0.dp else 1.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            step.granted -> t.kelp.copy(alpha = 0.45f)
                                            isCurrent -> t.current
                                            else -> t.line
                                        },
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (step.granted) t.kelp.copy(alpha = 0.16f) else t.surface2,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = UpstreamIcons.byName(if (step.granted) "check" else step.icon),
                                                    contentDescription = null,
                                                    tint = if (step.granted) t.kelp else t.text,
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
                                        if (isCurrent && !step.granted) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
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
                                        } else if (isCurrent && done) {
                                            Button(
                                                onClick = { permIndex = (permIndex + 1).coerceAtMost(3) },
                                                shape = UpstreamShape.button,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = t.current,
                                                    contentColor = t.onCurrent,
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp),
                                            ) {
                                                Text("Next item", style = UpstreamTheme.type.m3.labelLarge)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { page = 2 },
                                shape = UpstreamShape.button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = t.buoy,
                                    contentColor = t.onBuoy,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp),
                            ) {
                                Text(
                                    text = if (status.allEssentialReady) "Continue" else "Continue anyway",
                                    style = UpstreamTheme.type.m3.labelLarge,
                                )
                            }
                        }

                        else -> {
                            Text(
                                text = "Ready to start",
                                style = UpstreamTheme.type.m3.headlineMedium,
                                color = t.text,
                            )
                            Text(
                                text = "Pick a template to test an immediate reminder, or open Today and add things on your own schedule.",
                                style = UpstreamTheme.type.m3.bodyLarge,
                                color = t.muted,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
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
                                Text("Open Today", color = t.current, style = UpstreamTheme.type.m3.labelLarge)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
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
private fun WaterlineHeroStage(modifier: Modifier = Modifier) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val phase: Float
    val drift: Float
    val pulse: Float
    if (reduced) {
        phase = 0.6f
        drift = 0.35f
        pulse = 0.5f
    } else {
        val inf = rememberInfiniteTransition(label = "waterlineHero")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4_200, easing = LinearEasing), RepeatMode.Restart),
            label = "wave",
        )
        val d by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(5_600, easing = LinearEasing), RepeatMode.Restart),
            label = "drift",
        )
        val pu by inf.animateFloat(
            initialValue = 0.3f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(2_200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "pulse",
        )
        phase = p
        drift = d
        pulse = pu
    }

    Canvas(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .semantics {
                contentDescription = "Animated river stream with a floating reminder above the glowing waterline."
            },
    ) {
        val w = size.width
        val h = size.height
        val wlY = h * 0.50f
        val leftX = w * 0.08f
        val rightX = w * 0.92f
        val waveAmp = 5.dp.toPx()

        // Soft glowing pool centered behind the waterline
        drawCircle(
            brush = Brush.radialGradient(
                0f to t.current.copy(alpha = if (t.isDark) 0.22f else 0.12f),
                0.7f to t.current.copy(alpha = if (t.isDark) 0.06f else 0.03f),
                1f to Color.Transparent,
                center = Offset(w * 0.5f, wlY),
                radius = w * 0.48f,
            ),
            center = Offset(w * 0.5f, wlY),
            radius = w * 0.48f,
        )

        // Floating waiting card above waterline
        val cardBob = sin(phase) * 5.dp.toPx()
        val cardW = w * 0.78f
        val cardH = (h * 0.22f).coerceIn(58.dp.toPx(), 96.dp.toPx())
        val cardLeft = (w - cardW) / 2f
        val cardTop = wlY - cardH - 22.dp.toPx() + cardBob
        drawRoundRect(
            color = t.surface,
            topLeft = Offset(cardLeft, cardTop),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
        )
        drawRoundRect(
            color = t.buoy.copy(alpha = 0.28f + 0.32f * pulse),
            topLeft = Offset(cardLeft, cardTop),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx()),
        )
        drawCircle(
            color = t.rcRose.copy(alpha = 0.22f),
            radius = 15.dp.toPx(),
            center = Offset(cardLeft + 26.dp.toPx(), cardTop + cardH * 0.5f),
        )
        drawCircle(
            color = t.rcRose,
            radius = 6.dp.toPx(),
            center = Offset(cardLeft + 26.dp.toPx(), cardTop + cardH * 0.5f),
        )
        drawRoundRect(
            color = t.muted.copy(alpha = 0.35f),
            topLeft = Offset(cardLeft + 50.dp.toPx(), cardTop + cardH * 0.36f),
            size = Size(cardW * 0.36f, 10.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
        )
        drawRoundRect(
            color = t.buoy,
            topLeft = Offset(cardLeft + cardW - 68.dp.toPx(), cardTop + cardH * 0.5f - 14.dp.toPx()),
            size = Size(54.dp.toPx(), 28.dp.toPx()),
            cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
        )

        // Undulating waterline synced to buoy dot on left
        val wlPath = Path()
        val wakePath = Path()
        val steps = 44
        for (i in 0..steps) {
            val frac = i / steps.toFloat()
            val x = leftX + (rightX - leftX) * frac
            val y = wlY + sin(phase + frac * 10f) * waveAmp
            val wy = wlY + 5.dp.toPx() + sin(phase * 0.85f - frac * 8f) * (waveAmp * 0.55f)
            if (i == 0) {
                wlPath.moveTo(x, y)
                wakePath.moveTo(x, wy)
            } else {
                wlPath.lineTo(x, y)
                wakePath.lineTo(x, wy)
            }
        }
        drawPath(
            path = wakePath,
            color = t.buoy.copy(alpha = 0.24f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = wlPath,
            color = t.buoy,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )
        val dotY = wlY + sin(phase) * waveAmp
        drawCircle(
            color = t.buoy.copy(alpha = 0.16f + 0.18f * pulse),
            radius = 12.dp.toPx(),
            center = Offset(leftX, dotY),
        )
        drawCircle(
            color = t.buoy,
            radius = 5.5.dp.toPx(),
            center = Offset(leftX, dotY),
        )

        // Stream channel below waterline with rising upstream beads
        val streamX = w * 0.23f
        val streamTop = wlY + 20.dp.toPx()
        val streamBottom = h * 0.94f
        drawLine(
            color = t.line,
            start = Offset(streamX, streamTop),
            end = Offset(streamX, streamBottom),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        val rowPalette = listOf(t.current, t.rcLime, t.rcSky)
        val rowWidths = listOf(0.46f, 0.36f, 0.42f)
        for (i in 0..2) {
            val slotT = ((drift + i / 3f) % 1f)
            val y = streamBottom - (streamBottom - streamTop) * slotT
            val edgeAlpha = (sin(slotT * PI).toFloat()).coerceIn(0.15f, 1f)
            drawRoundRect(
                color = t.muted.copy(alpha = 0.26f * edgeAlpha),
                topLeft = Offset(w * 0.09f, y - 4.dp.toPx()),
                size = Size(w * 0.09f, 8.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            drawCircle(
                color = rowPalette[i].copy(alpha = edgeAlpha),
                radius = 5.dp.toPx(),
                center = Offset(streamX, y),
            )
            drawRoundRect(
                color = t.muted.copy(alpha = 0.26f * edgeAlpha),
                topLeft = Offset(streamX + 18.dp.toPx(), y - 5.dp.toPx()),
                size = Size(w * rowWidths[i], 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
        }
    }
}

@Composable
private fun PermissionsHeroStage(
    status: ReliabilityStatus,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val ring1: Float
    val ring2: Float
    val ring3: Float
    val orbit: Float
    if (reduced) {
        ring1 = 0.3f
        ring2 = 0.65f
        ring3 = 0.9f
        orbit = 0f
    } else {
        val inf = rememberInfiniteTransition(label = "permHero")
        val r1 by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(3_200, easing = LinearEasing), RepeatMode.Restart),
            label = "ring1",
        )
        val o by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(8_000, easing = LinearEasing), RepeatMode.Restart),
            label = "orbit",
        )
        ring1 = r1
        ring2 = (r1 + 0.33f) % 1f
        ring3 = (r1 + 0.66f) % 1f
        orbit = o
    }

    Canvas(
        modifier = modifier
            .padding(20.dp)
            .semantics {
                contentDescription = "Animated permission beacons radiating toward Notifications, Exact alarms, and Battery."
            },
    ) {
        val center = Offset(size.width / 2f, size.height * 0.52f)
        val maxR = size.minDimension * 0.44f

        listOf(ring1, ring2, ring3).forEach { r ->
            val rad = maxR * (0.24f + 0.76f * r)
            val alpha = (1f - r) * 0.45f
            drawCircle(
                color = (if (status.allEssentialReady) t.kelp else t.current).copy(alpha = alpha),
                radius = rad,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        val hubColor = if (status.allEssentialReady) t.kelp else t.buoy
        drawCircle(color = hubColor.copy(alpha = 0.16f), radius = 26.dp.toPx(), center = center)
        drawCircle(color = hubColor, radius = 12.dp.toPx(), center = center)

        val nodes = listOf(
            -PI / 2.0 + sin(orbit) * 0.08 to status.notificationsAllowed,
            -PI / 2.0 + (2.0 * PI / 3.0) + cos(orbit) * 0.08 to status.exactAlarmsAllowed,
            -PI / 2.0 + (4.0 * PI / 3.0) + sin(orbit + 1.5) * 0.08 to status.batteryUnrestricted,
        )
        val orbitR = maxR * 0.74f
        nodes.forEach { (angle, ok) ->
            val pt = Offset(
                x = center.x + (cos(angle) * orbitR).toFloat(),
                y = center.y + (sin(angle) * orbitR).toFloat(),
            )
            drawLine(
                color = (if (ok) t.kelp else t.line).copy(alpha = 0.6f),
                start = center,
                end = pt,
                strokeWidth = 1.5.dp.toPx(),
            )
            drawCircle(
                color = t.surface,
                radius = 18.dp.toPx(),
                center = pt,
            )
            drawCircle(
                color = if (ok) t.kelp else t.current,
                radius = 18.dp.toPx(),
                center = pt,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = if (ok) t.kelp else t.buoy.copy(alpha = 0.65f),
                radius = 6.dp.toPx(),
                center = pt,
            )
        }
    }
}

@Composable
private fun StreamReadyHeroStage(modifier: Modifier = Modifier) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val phase: Float
    if (reduced) {
        phase = 0.5f
    } else {
        val inf = rememberInfiniteTransition(label = "readyHero")
        val p by inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(4_800, easing = LinearEasing), RepeatMode.Restart),
            label = "flow",
        )
        phase = p
    }

    Canvas(
        modifier = modifier
            .padding(20.dp)
            .semantics {
                contentDescription = "Animated calm river bands carrying sample reminder pills."
            },
    ) {
        val w = size.width
        val h = size.height
        val bands = listOf(
            Triple(h * 0.28f, t.rcRose, 0.72f),
            Triple(h * 0.50f, t.rcLime, 0.56f),
            Triple(h * 0.72f, t.rcSky, 0.66f),
        )
        bands.forEachIndexed { idx, (baseY, dotColor, barFrac) ->
            val path = Path()
            val offsetPhase = phase + idx * 1.4f
            for (step in 0..40) {
                val frac = step / 40f
                val x = w * 0.06f + w * 0.88f * frac
                val y = baseY + sin(offsetPhase + frac * 6f) * 6.dp.toPx()
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = t.line,
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
            )
            val cardY = baseY + sin(offsetPhase + 1.8f) * 6.dp.toPx() - 20.dp.toPx()
            val cardW = w * barFrac
            val cardX = (w - cardW) / 2f
            drawRoundRect(
                color = t.surface,
                topLeft = Offset(cardX, cardY),
                size = Size(cardW, 40.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
            )
            drawRoundRect(
                color = dotColor.copy(alpha = 0.45f),
                topLeft = Offset(cardX, cardY),
                size = Size(cardW, 40.dp.toPx()),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = dotColor,
                radius = 7.dp.toPx(),
                center = Offset(cardX + 20.dp.toPx(), cardY + 20.dp.toPx()),
            )
            drawRoundRect(
                color = t.muted.copy(alpha = 0.30f),
                topLeft = Offset(cardX + 38.dp.toPx(), cardY + 15.dp.toPx()),
                size = Size(cardW * 0.55f, 10.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
        }
    }
}
