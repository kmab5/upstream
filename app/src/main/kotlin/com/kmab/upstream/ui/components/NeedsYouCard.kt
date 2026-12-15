package com.kmab.upstream.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

sealed interface NeedsYouVariant {
    data class Active(
        val minutesLeft: Long,
        val endsAtText: String,
        val progress: Float,
        val onEndEarly: () -> Unit,
    ) : NeedsYouVariant

    data class YesNo(
        val metaText: String,
        val yesLabel: String,
        val noLabel: String,
        val onYes: () -> Unit,
        val onNo: () -> Unit,
    ) : NeedsYouVariant

    data class Measurable(
        val metaText: String,
        val todayTotal: Double,
        val target: Double?,
        val unit: String,
        val step: Double,
        val quickAnswers: List<Double>,
        val onAnswer: (Double) -> Unit,
    ) : NeedsYouVariant

    data class Deferred(
        val deliverAtText: String,
        val onSendNow: () -> Unit,
    ) : NeedsYouVariant
}

private enum class SwipeAnchor { LEFT, CENTER, RIGHT }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NeedsYouCard(
    occurrence: Occurrence,
    reminder: Reminder,
    variant: NeedsYouVariant,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val statusColor = statusMeta(occurrence.status).color
    val cardBg = statusColor.copy(alpha = t.tintAlpha).compositeOver(t.surface)
    val isPending = occurrence.status == OccurrenceStatus.PENDING

    val glowAlpha = if (isPending && !reduced) {
        val infinite = rememberInfiniteTransition(label = "cardBreath")
        val a by infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.65f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = UpstreamMotion.breathMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "glow",
        )
        a
    } else 0.40f

    if (variant is NeedsYouVariant.Active) {
        val sheenOffset: Float
        val spinAngle: Float
        if (!reduced) {
            val inf = rememberInfiniteTransition(label = "activeStripIdle")
            val s by inf.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.35f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 3_600, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "activeSheen",
            )
            val a by inf.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 10_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "activeSpin",
            )
            sheenOffset = s
            spinAngle = a
        } else {
            sheenOffset = -1f
            spinAngle = 0f
        }

        Surface(
            color = cardBg,
            shape = UpstreamShape.card,
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.40f)),
            modifier = modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ReminderIcon(
                        iconName = reminder.icon,
                        color = reminder.color,
                        size = 36.dp,
                        breathing = true,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reminder.title,
                            style = UpstreamTheme.type.m3.titleMedium,
                            color = t.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = UpstreamIcons.byName("timelapse"),
                                contentDescription = null,
                                tint = t.current,
                                modifier = Modifier
                                    .size(14.dp)
                                    .graphicsLayer { rotationZ = spinAngle },
                            )
                            Text(
                                text = "${variant.minutesLeft} min left · asks at ${variant.endsAtText}",
                                style = UpstreamTheme.type.m3.labelMedium,
                                color = t.muted,
                            )
                        }
                    }
                    TextButton(
                        onClick = variant.onEndEarly,
                        shape = UpstreamShape.button,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("End early", color = t.current)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(t.line),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(variant.progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(t.current),
                    ) {
                        if (!reduced) {
                            val shimmerColor = if (t.isDark) Color.White.copy(alpha = 0.35f) else t.surface.copy(alpha = 0.45f)
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        brush = Brush.horizontalGradient(
                                            colorStops = arrayOf(
                                                (sheenOffset - 0.25f).coerceIn(0f, 1f) to Color.Transparent,
                                                sheenOffset.coerceIn(0f, 1f) to shimmerColor,
                                                (sheenOffset + 0.25f).coerceIn(0f, 1f) to Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val cardContent: @Composable () -> Unit = {
        Surface(
            color = cardBg,
            shape = UpstreamShape.card,
            shadowElevation = if (t.isDark) 0.dp else 2.dp,
            border = BorderStroke(
                1.dp,
                statusColor.copy(alpha = if (t.isDark) glowAlpha else glowAlpha * 0.60f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ReminderIcon(
                        iconName = reminder.icon,
                        color = reminder.color,
                        size = 40.dp,
                        breathing = isPending,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reminder.title,
                            style = UpstreamTheme.type.m3.titleLarge,
                            color = t.text,
                        )
                        if (!reminder.notes.isNullOrBlank()) {
                            Text(
                                text = reminder.notes.orEmpty(),
                                style = UpstreamTheme.type.m3.bodyMedium,
                                color = t.muted,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusChip(status = occurrence.status)
                    val meta = when (variant) {
                        is NeedsYouVariant.YesNo -> variant.metaText
                        is NeedsYouVariant.Measurable -> variant.metaText
                        is NeedsYouVariant.Deferred -> "Held until ${variant.deliverAtText} by quiet hours"
                        is NeedsYouVariant.Active -> ""
                    }
                    Text(
                        text = meta,
                        style = UpstreamTheme.type.m3.labelMedium,
                        color = t.muted,
                    )
                }

                when (variant) {
                    is NeedsYouVariant.YesNo -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = variant.onYes,
                                shape = UpstreamShape.button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = t.buoy,
                                    contentColor = t.onBuoy,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = UpstreamIcons.byName("check"),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(variant.yesLabel, style = UpstreamTheme.type.m3.labelLarge)
                            }
                            FilledTonalButton(
                                onClick = variant.onNo,
                                shape = UpstreamShape.button,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = t.surface2,
                                    contentColor = t.text,
                                ),
                                border = BorderStroke(1.dp, t.line),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(variant.noLabel, style = UpstreamTheme.type.m3.labelLarge)
                            }
                        }
                    }
                    is NeedsYouVariant.Measurable -> {
                        if (variant.target != null && variant.target > 0.0) {
                            GaugeStaff(
                                value = variant.todayTotal,
                                max = variant.target,
                                thresholds = emptyList(),
                                label = "${reminder.title} today",
                                unit = " ${variant.unit}",
                                mini = true,
                            )
                        }
                        val unitStr = variant.unit.trim()
                        val safeStep = variant.step.coerceAtLeast(0.01)
                        var customAmount by remember(occurrence.id) {
                            val base = variant.quickAnswers.maxOrNull()
                                ?.let { roundToStep(it + safeStep, safeStep) }
                                ?: safeStep
                            mutableStateOf(base.coerceAtLeast(safeStep))
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                variant.quickAnswers.take(3).forEachIndexed { idx, amt ->
                                    val label = if (unitStr.length in 1..3) {
                                        "+${formatCompactNum(amt)} $unitStr"
                                    } else {
                                        "+${formatCompactNum(amt)}"
                                    }
                                    if (idx == 0) {
                                        Button(
                                            onClick = { variant.onAnswer(amt) },
                                            shape = UpstreamShape.field,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = t.buoy,
                                                contentColor = t.onBuoy,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                style = UpstreamTheme.type.m3.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = { variant.onAnswer(amt) },
                                            shape = UpstreamShape.field,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = t.surface2,
                                                contentColor = t.text,
                                            ),
                                            border = BorderStroke(1.dp, t.line),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                style = UpstreamTheme.type.m3.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                color = t.surface2.copy(alpha = 0.55f),
                                shape = UpstreamShape.field,
                                border = BorderStroke(1.dp, t.line),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val canDecrease = customAmount > safeStep + 1e-6
                                    IconButton(
                                        onClick = {
                                            customAmount = roundToStep(
                                                (customAmount - safeStep).coerceAtLeast(safeStep),
                                                safeStep,
                                            )
                                        },
                                        enabled = canDecrease,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Surface(
                                            color = t.surface,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, t.line),
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = UpstreamIcons.byName("remove"),
                                                    contentDescription = "Decrease custom amount",
                                                    tint = if (canDecrease) t.text else t.dim,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = formatCompactNum(customAmount),
                                            style = UpstreamTheme.type.m3.titleMedium,
                                            color = t.text,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = unitStr.ifEmpty { "custom" },
                                            style = UpstreamTheme.type.m3.labelSmall,
                                            color = t.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            customAmount = roundToStep(customAmount + safeStep, safeStep)
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Surface(
                                            color = t.surface,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, t.line),
                                            modifier = Modifier.size(36.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = UpstreamIcons.byName("add"),
                                                    contentDescription = "Increase custom amount",
                                                    tint = t.text,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }

                                    FilledTonalButton(
                                        onClick = { variant.onAnswer(customAmount) },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = t.current.copy(alpha = if (t.isDark) 0.22f else 0.14f),
                                            contentColor = t.current,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        modifier = Modifier.heightIn(min = 44.dp),
                                    ) {
                                        Text("Log", style = UpstreamTheme.type.m3.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                    is NeedsYouVariant.Deferred -> {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = variant.onSendNow,
                                shape = UpstreamShape.button,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = t.surface2,
                                    contentColor = t.text,
                                ),
                                border = BorderStroke(1.dp, t.line),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Send now", style = UpstreamTheme.type.m3.labelLarge)
                            }
                        }
                    }
                    is NeedsYouVariant.Active -> Unit
                }
            }
        }
    }

    if (variant is NeedsYouVariant.YesNo) {
        val haptics = LocalHapticFeedback.current
        var widthPx by remember { mutableFloatStateOf(1f) }
        val state = remember(occurrence.id) {
            AnchoredDraggableState(initialValue = SwipeAnchor.CENTER)
        }
        LaunchedEffect(widthPx) {
            if (widthPx > 1f) {
                state.updateAnchors(
                    DraggableAnchors {
                        SwipeAnchor.LEFT at -widthPx
                        SwipeAnchor.CENTER at 0f
                        SwipeAnchor.RIGHT at widthPx
                    }
                )
            }
        }
        val offsetPx = state.offset.let { if (it.isNaN()) 0f else it }
        val progress = (abs(offsetPx) / (widthPx * 0.4f).coerceAtLeast(1f)).coerceIn(0f, 1.5f)
        val armed = progress >= 1f
        var wasArmed by remember { mutableStateOf(false) }
        LaunchedEffect(armed) {
            if (armed && !wasArmed) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            wasArmed = armed
        }
        LaunchedEffect(state.currentValue) {
            when (state.currentValue) {
                SwipeAnchor.RIGHT -> variant.onYes()
                SwipeAnchor.LEFT -> variant.onNo()
                SwipeAnchor.CENTER -> Unit
            }
        }

        val labelScale by animateFloatAsState(
            targetValue = if (armed) 1.15f else 1f,
            animationSpec = UpstreamMotion.quick(reduced),
            label = "swipeScale",
        )

        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(UpstreamShape.card)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(variant.yesLabel) { variant.onYes(); true },
                        CustomAccessibilityAction(variant.noLabel) { variant.onNo(); true },
                    )
                },
        ) {
            if (abs(offsetPx) > 1f) {
                val toYes = offsetPx > 0f
                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .background(if (toYes) t.kelp.copy(alpha = 0.22f) else t.surface2)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (toYes) Arrangement.Start else Arrangement.End,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.graphicsLayer {
                            scaleX = labelScale
                            scaleY = labelScale
                        },
                    ) {
                        Icon(
                            imageVector = UpstreamIcons.byName(if (toYes) "check_circle" else "skip_next"),
                            contentDescription = null,
                            tint = if (toYes) t.kelp else t.muted,
                        )
                        Text(
                            text = if (toYes) variant.yesLabel else variant.noLabel,
                            style = UpstreamTheme.type.m3.labelLarge,
                            color = if (toYes) t.kelp else t.muted,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetPx.roundToInt(), 0) }
                    .anchoredDraggable(
                        state = state,
                        orientation = Orientation.Horizontal,
                        flingBehavior = AnchoredDraggableDefaults.flingBehavior(
                            state = state,
                            positionalThreshold = { totalDistance -> totalDistance * 0.4f },
                            animationSpec = UpstreamMotion.gestureSpring(reduced),
                        ),
                    ),
            ) {
                cardContent()
            }
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            cardContent()
        }
    }
}

private fun roundToStep(value: Double, step: Double): Double {
    val factor = 10_000.0
    val rounded = (value * factor).roundToLong() / factor
    return if (abs(rounded) < 1e-6) step else rounded
}

private fun formatCompactNum(v: Double): String {
    val rounded = (v * 10_000.0).roundToLong() / 10_000.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toLong().toString()
    } else {
        rounded.toString().trimEnd('0').trimEnd('.')
    }
}
