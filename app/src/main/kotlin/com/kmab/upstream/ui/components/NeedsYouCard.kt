package com.kmab.upstream.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

    val glowAlpha = if (occurrence.status == OccurrenceStatus.PENDING && !reduced) {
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
                    ReminderIcon(iconName = reminder.icon, color = reminder.color, size = 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reminder.title,
                            style = UpstreamTheme.type.m3.titleMedium,
                            color = t.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${variant.minutesLeft} min left · asks at ${variant.endsAtText}",
                            style = UpstreamTheme.type.m3.labelMedium,
                            color = t.muted,
                        )
                    }
                    TextButton(
                        onClick = variant.onEndEarly,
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
                            .height(3.dp)
                            .background(t.current),
                    )
                }
            }
        }
        return
    }

    val cardContent: @Composable () -> Unit = {
        Surface(
            color = cardBg,
            shape = UpstreamShape.card,
            border = BorderStroke(1.dp, statusColor.copy(alpha = glowAlpha)),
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
                    ReminderIcon(iconName = reminder.icon, color = reminder.color, size = 40.dp)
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
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = t.surface2,
                                    contentColor = t.text,
                                ),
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
                        var customAmount by remember(occurrence.id) { mutableStateOf(variant.step) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            variant.quickAnswers.take(2).forEachIndexed { idx, amt ->
                                val label = "+${formatCompactNum(amt)}"
                                if (idx == 0) {
                                    Button(
                                        onClick = { variant.onAnswer(amt) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = t.buoy,
                                            contentColor = t.onBuoy,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(label, style = UpstreamTheme.type.m3.labelLarge)
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { variant.onAnswer(amt) },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = t.surface2,
                                            contentColor = t.text,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(label, style = UpstreamTheme.type.m3.labelLarge)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    customAmount = (customAmount - variant.step).coerceAtLeast(variant.step)
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Text("-", style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                            }
                            TextButton(
                                onClick = { variant.onAnswer(customAmount) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("+${formatCompactNum(customAmount)}", color = t.current)
                            }
                            IconButton(
                                onClick = { customAmount += variant.step },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = UpstreamIcons.byName("add"),
                                    contentDescription = "Increase amount",
                                    tint = t.text,
                                )
                            }
                        }
                    }
                    is NeedsYouVariant.Deferred -> {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = variant.onSendNow,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = t.surface2,
                                    contentColor = t.text,
                                ),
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

private fun formatCompactNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
