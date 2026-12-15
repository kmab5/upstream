package com.kmab.upstream.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kmab.upstream.debug.DebugHooks
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.runtime.ReliabilityStatus
import com.kmab.upstream.ui.components.FabAboveSnackbarOverlay
import com.kmab.upstream.ui.components.GaugeStaff
import com.kmab.upstream.ui.components.NeedsYouCard
import com.kmab.upstream.ui.components.NeedsYouVariant
import com.kmab.upstream.ui.components.QuickTemplateSheet
import com.kmab.upstream.ui.components.ReminderIcon
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.components.StreamRow
import com.kmab.upstream.ui.components.StreamRowDefaults
import com.kmab.upstream.ui.components.Waterline
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenDebugClock: () -> Unit,
    onOpenSettings: () -> Unit = {},
    reliability: ReliabilityStatus = ReliabilityStatus(),
    onResumeRefresh: () -> Unit = {},
    onMinuteTick: () -> Unit = {},
    onFixNotifications: () -> Unit = {},
    onFixExactAlarms: () -> Unit = {},
    onPickTemplate: ((Reminder, Long?) -> Unit)? = null,
    onNewReminderClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var downstreamOpen by remember { mutableStateOf(false) }
    var templateSheetOpen by remember { mutableStateOf(false) }
    val settlingIds = remember { mutableStateListOf<String>() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onResumeRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            onMinuteTick()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snack.collect { msg ->
            val res = snackbarHostState.showSnackbar(
                message = msg.text,
                actionLabel = if (msg.canUndo) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
                viewModel.undoLast()
            }
        }
    }

    val stir = remember { Animatable(0f) }
    var decayJob by remember { mutableStateOf<Job?>(null) }

    fun pulseStir(target: Float) {
        decayJob?.cancel()
        decayJob = scope.launch {
            stir.snapTo(maxOf(stir.value, target.coerceIn(0f, 0.75f)))
            delay(80)
            stir.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1_200, easing = FastOutSlowInEasing),
            )
        }
    }

    val nestedScroll = remember(reduced) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!reduced && abs(consumed.y) > 4f) {
                    val boosted = (stir.value + abs(consumed.y) / 480f).coerceAtMost(0.75f)
                    pulseStir(boosted)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!reduced && abs(available.y) > 80f) {
                    pulseStir((abs(available.y) / 6500f).coerceIn(0f, 0.75f))
                }
                return Velocity.Zero
            }
        }
    }

    val fabExpanded by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40
        }
    }

    val waterlineStuck by remember {
        derivedStateOf {
            val wlInfo = listState.layoutInfo.visibleItemsInfo.find { it.key == "waterline" }
            wlInfo != null && wlInfo.offset <= 0
        }
    }

    val timeColWidth = StreamRowDefaults.timeColumnWidth(state.use24Hour)

    fun settleAndAnswer(occId: String, action: () -> Unit) {
        if (reduced) {
            action()
            return
        }
        settlingIds += occId
        scope.launch {
            delay(UpstreamMotion.settleMs.toLong())
            action()
            settlingIds.remove(occId)
        }
    }

    val triggerNewReminder: () -> Unit = {
        when {
            onNewReminderClick != null -> onNewReminderClick()
            onPickTemplate != null -> templateSheetOpen = true
            else -> scope.launch {
                snackbarHostState.showSnackbar("Editor and templates arrive in M3")
            }
        }
    }

    RiverBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(state.dateSub, style = UpstreamTheme.type.m3.labelMedium, color = t.muted)
                            Text(state.dateTitle, style = UpstreamTheme.type.m3.headlineMedium, color = t.text)
                        }
                    },
                    actions = {
                        if (DebugHooks.isDebug) {
                            IconButton(onClick = onOpenDebugClock, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    imageVector = UpstreamIcons.byName("schedule"),
                                    contentDescription = "Debug clock",
                                    tint = t.muted,
                                )
                            }
                        }
                        IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = UpstreamIcons.byName("settings"),
                                contentDescription = "Settings",
                                tint = t.muted,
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                if (state.isEmpty) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                    ) {
                        if (!reliability.allEssentialReady) {
                            DegradedReliabilityBanner(
                                reliability = reliability,
                                onFixNotifications = onFixNotifications,
                                onFixExactAlarms = onFixExactAlarms,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Nothing in the stream yet", style = UpstreamTheme.type.m3.titleLarge, color = t.text)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Reminders you add show up here, at the time they matter.",
                                style = UpstreamTheme.type.m3.bodyMedium,
                                color = t.muted,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = triggerNewReminder,
                                shape = UpstreamShape.button,
                                colors = ButtonDefaults.buttonColors(containerColor = t.buoy, contentColor = t.onBuoy),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Start from a template", style = UpstreamTheme.type.m3.labelLarge)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .nestedScroll(nestedScroll),
                        contentPadding = PaddingValues(bottom = 96.dp),
                    ) {
                        if (!reliability.allEssentialReady) {
                            item(key = "degraded-banner") {
                                Box(
                                    modifier = Modifier.padding(
                                        horizontal = UpstreamSpace.gutter,
                                        vertical = 6.dp,
                                    ),
                                ) {
                                    DegradedReliabilityBanner(
                                        reliability = reliability,
                                        onFixNotifications = onFixNotifications,
                                        onFixExactAlarms = onFixExactAlarms,
                                    )
                                }
                            }
                        }

                        if (state.needsYou.isEmpty()) {
                            item(key = "needs-clear") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = UpstreamSpace.gutter, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = UpstreamIcons.byName("check_circle"),
                                        contentDescription = null,
                                        tint = t.kelp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        "Nothing needs you right now.",
                                        style = UpstreamTheme.type.m3.bodyMedium,
                                        color = t.muted,
                                    )
                                }
                            }
                        } else {
                            items(state.needsYou, key = { it.occurrence.id }) { item ->
                                val visible = item.occurrence.id !in settlingIds
                                AnimatedVisibility(
                                    visible = visible,
                                    enter = fadeIn(UpstreamMotion.standard(reduced)) + expandVertically(UpstreamMotion.standard(reduced)),
                                    exit = fadeOut(UpstreamMotion.settle(reduced)) + shrinkVertically(UpstreamMotion.settle(reduced)),
                                    modifier = Modifier.animateItem(),
                                ) {
                                    val variant = when (item.occurrence.status) {
                                        OccurrenceStatus.ACTIVE -> NeedsYouVariant.Active(
                                            minutesLeft = item.minutesLeft,
                                            endsAtText = item.endsAtText,
                                            progress = item.activeProgress,
                                            onEndEarly = { viewModel.endEarly(item.occurrence.id) },
                                        )
                                        OccurrenceStatus.DEFERRED -> NeedsYouVariant.Deferred(
                                            deliverAtText = item.deliverAtText,
                                            onSendNow = { viewModel.sendNow(item.occurrence.id) },
                                        )
                                        else -> if (item.reminder.response?.kind == "core.measurable") {
                                            NeedsYouVariant.Measurable(
                                                metaText = item.metaText,
                                                todayTotal = item.todayTotal,
                                                target = item.target,
                                                unit = item.unit,
                                                step = item.step,
                                                quickAnswers = item.quickAnswers,
                                                onAnswer = { amt ->
                                                    settleAndAnswer(item.occurrence.id) {
                                                        viewModel.answer(item.occurrence.id, JsonPrimitive(amt))
                                                    }
                                                },
                                            )
                                        } else {
                                            NeedsYouVariant.YesNo(
                                                metaText = item.metaText,
                                                yesLabel = item.yesLabel,
                                                noLabel = item.noLabel,
                                                onYes = {
                                                    settleAndAnswer(item.occurrence.id) {
                                                        viewModel.answer(item.occurrence.id, JsonPrimitive("yes"))
                                                    }
                                                },
                                                onNo = {
                                                    settleAndAnswer(item.occurrence.id) {
                                                        viewModel.skip(item.occurrence.id)
                                                    }
                                                },
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier.padding(
                                            horizontal = UpstreamSpace.gutter,
                                            vertical = 6.dp,
                                        ),
                                    ) {
                                        NeedsYouCard(
                                            occurrence = item.occurrence,
                                            reminder = item.reminder,
                                            variant = variant,
                                        )
                                    }
                                }
                            }
                        }

                        stickyHeader(key = "waterline") {
                            Waterline(
                                nowText = state.nowText,
                                tally = state.tally,
                                condensed = waterlineStuck,
                                stir = stir.value,
                            )
                        }

                        item(key = "upstream-header") {
                            Text(
                                text = "Upstream",
                                style = UpstreamTheme.type.m3.titleMedium,
                                color = t.text,
                                modifier = Modifier.padding(
                                    start = UpstreamSpace.gutter,
                                    end = UpstreamSpace.gutter,
                                    top = 24.dp,
                                    bottom = 12.dp,
                                ),
                            )
                        }

                        val shownUpstream = state.upstream.take(6)
                        if (shownUpstream.isEmpty()) {
                            item(key = "upstream-empty") {
                                Text(
                                    text = "Clear for the rest of today.",
                                    style = UpstreamTheme.type.m3.bodyMedium,
                                    color = t.muted,
                                    modifier = Modifier.padding(horizontal = UpstreamSpace.gutter, vertical = 10.dp),
                                )
                            }
                        } else {
                            items(
                                items = shownUpstream,
                                key = { "up-${it.reminder.id}-${it.scheduledFor.toEpochMilli()}" },
                            ) { up ->
                                StreamRow(
                                    timeText = up.timeText,
                                    title = up.reminder.title,
                                    summary = up.summary,
                                    reminderColor = up.reminder.color,
                                    fromSource = up.fromSource,
                                    timeColWidth = timeColWidth,
                                    stir = stir.value,
                                    modifier = Modifier.animateItem(),
                                )
                            }
                            if (state.upstream.size > 6) {
                                item(key = "upstream-more") {
                                    Text(
                                        text = "${state.upstream.size - 6} more later today",
                                        style = UpstreamTheme.type.m3.labelLarge,
                                        color = t.current,
                                        modifier = Modifier.padding(
                                            start = UpstreamSpace.gutter + timeColWidth + 28.dp,
                                            top = 4.dp,
                                            bottom = 8.dp,
                                        ),
                                    )
                                }
                            }
                        }

                        if (state.watching.isNotEmpty()) {
                            item(key = "watching-header") {
                                Text(
                                    text = "Watching",
                                    style = UpstreamTheme.type.m3.titleMedium,
                                    color = t.text,
                                    modifier = Modifier.padding(
                                        start = UpstreamSpace.gutter,
                                        end = UpstreamSpace.gutter,
                                        top = 28.dp,
                                        bottom = 12.dp,
                                    ),
                                )
                            }
                            items(state.watching, key = { "watch-${it.reminder.id}" }) { w ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = UpstreamSpace.gutter, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ReminderIcon(iconName = w.reminder.icon, color = w.reminder.color, size = 36.dp)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(w.reminder.title, style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                                        Text(
                                            text = "${w.sourceName} · ${w.currentValue.toInt()}${w.unit} · fires below ${w.threshold.toInt()}${w.unit}",
                                            style = UpstreamTheme.type.m3.bodyMedium,
                                            color = t.muted,
                                        )
                                        GaugeStaff(
                                            value = w.currentValue,
                                            thresholds = listOf(w.threshold),
                                            label = "${w.sourceName} ${w.signal}",
                                            unit = w.unit,
                                            mini = true,
                                        )
                                    }
                                }
                            }
                        }

                        if (state.downstream.isNotEmpty()) {
                            item(key = "downstream-header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 20.dp, bottom = 8.dp)
                                        .heightIn(min = 48.dp)
                                        .clickable { downstreamOpen = !downstreamOpen }
                                        .padding(horizontal = UpstreamSpace.gutter, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text("Downstream", style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                                        Text(
                                            text = state.downstream.size.toString(),
                                            style = UpstreamTheme.type.numberSmall,
                                            color = t.muted,
                                        )
                                    }
                                    Icon(
                                        imageVector = UpstreamIcons.byName(if (downstreamOpen) "expand_less" else "expand_more"),
                                        contentDescription = if (downstreamOpen) "Collapse downstream" else "Expand downstream",
                                        tint = t.muted,
                                    )
                                }
                            }
                            if (downstreamOpen) {
                                items(state.downstream, key = { "down-${it.occurrence.id}" }) { d ->
                                    StreamRow(
                                        timeText = d.timeText,
                                        title = d.reminder.title,
                                        summary = d.summary,
                                        reminderColor = d.reminder.color,
                                        status = d.occurrence.status,
                                        tailLabel = d.tailLabel,
                                        timeColWidth = timeColWidth,
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }
                    }
                }

                FabAboveSnackbarOverlay(
                    snackbarHostState = snackbarHostState,
                    fab = {
                        ExtendedFloatingActionButton(
                            onClick = triggerNewReminder,
                            expanded = fabExpanded || state.isEmpty,
                            shape = UpstreamShape.fab,
                            containerColor = t.buoy,
                            contentColor = t.onBuoy,
                            icon = {
                                Icon(
                                    imageVector = UpstreamIcons.byName("add"),
                                    contentDescription = null,
                                )
                            },
                            text = {
                                Text("New reminder", style = UpstreamTheme.type.m3.labelLarge)
                            },
                        )
                    },
                )
            }
        }
    }

    if (templateSheetOpen && onPickTemplate != null) {
        QuickTemplateSheet(
            onDismiss = { templateSheetOpen = false },
            onSelect = { tpl, delay ->
                templateSheetOpen = false
                onPickTemplate(tpl, delay)
                scope.launch {
                    val label = if (delay != null) "${tpl.title} set for $delay min from now"
                    else "${tpl.title} added"
                    snackbarHostState.showSnackbar(label)
                }
            },
        )
    }
}

@Composable
private fun DegradedReliabilityBanner(
    reliability: ReliabilityStatus,
    onFixNotifications: () -> Unit,
    onFixExactAlarms: () -> Unit,
) {
    val t = UpstreamTheme.tokens
    val notifMissing = !reliability.notificationsAllowed
    val message = if (notifMissing) {
        "Notifications are off, so nothing will reach you."
    } else {
        "Reminders may arrive up to 15 min late."
    }
    val onFix = if (notifMissing) onFixNotifications else onFixExactAlarms
    val bg = t.buoy.copy(alpha = if (t.isDark) 0.14f else 0.10f).compositeOver(t.surface)

    Surface(
        color = bg,
        shape = UpstreamShape.card,
        border = BorderStroke(1.dp, t.buoy.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = UpstreamIcons.byName("error"),
                contentDescription = null,
                tint = t.buoy,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = UpstreamTheme.type.m3.bodyMedium,
                color = t.text,
                modifier = Modifier.weight(1f),
            )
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
                Text("Fix", style = UpstreamTheme.type.m3.labelLarge)
            }
        }
    }
}
