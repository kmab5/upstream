package com.kmab.upstream.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.kmab.upstream.debug.DebugHooks
import com.kmab.upstream.ui.components.GaugeStaff
import com.kmab.upstream.ui.components.NeedsYouCard
import com.kmab.upstream.ui.components.NeedsYouVariant
import com.kmab.upstream.ui.components.ReminderIcon
import com.kmab.upstream.ui.components.StreamRow
import com.kmab.upstream.ui.components.Waterline
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.LocalReducedMotion
import com.kmab.upstream.ui.theme.UpstreamMotion
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenDebugClock: () -> Unit,
    onNewReminderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val reduced = LocalReducedMotion.current
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var downstreamOpen by remember { mutableStateOf(false) }
    val settlingIds = remember { mutableStateListOf<String>() }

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
    val nestedScroll = remember(reduced) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!reduced && abs(consumed.y) > 2f) {
                    val pulse = (abs(consumed.y) / 48f).coerceIn(0f, 1f)
                    if (pulse > stir.value) {
                        scope.launch {
                            stir.snapTo(pulse)
                            stir.animateDecay(0f, exponentialDecay(frictionMultiplier = 2.5f))
                        }
                    }
                }
                return Offset.Zero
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = t.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = t.bg,
                    titleContentColor = t.text,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewReminderClick,
                expanded = fabExpanded,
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
    ) { innerPadding ->
        if (state.isEmpty) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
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
                    onClick = onNewReminderClick,
                    colors = ButtonDefaults.buttonColors(containerColor = t.buoy, contentColor = t.onBuoy),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Start from a template", style = UpstreamTheme.type.m3.labelLarge)
                }
            }
            return@Scaffold
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(nestedScroll),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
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
                            com.kmab.upstream.engine.model.OccurrenceStatus.ACTIVE -> NeedsYouVariant.Active(
                                minutesLeft = item.minutesLeft,
                                endsAtText = item.endsAtText,
                                progress = item.activeProgress,
                                onEndEarly = {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Active sessions end early in M3")
                                    }
                                },
                            )
                            com.kmab.upstream.engine.model.OccurrenceStatus.DEFERRED -> NeedsYouVariant.Deferred(
                                deliverAtText = item.deliverAtText,
                                onSendNow = {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Send now arrives in M2")
                                    }
                                },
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
                        top = 16.dp,
                        bottom = 6.dp,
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
                                start = UpstreamSpace.gutter + UpstreamSpace.timeCol + 28.dp,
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
                            top = 20.dp,
                            bottom = 6.dp,
                        ),
                    )
                }
                items(state.watching, key = { "watch-${it.reminder.id}" }) { w ->
                    Surface(
                        color = t.bg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = UpstreamSpace.gutter, vertical = 6.dp),
                    ) {
                        Row(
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
            }

            if (state.downstream.isNotEmpty()) {
                item(key = "downstream-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { downstreamOpen = !downstreamOpen }
                            .padding(horizontal = UpstreamSpace.gutter, vertical = 12.dp),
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
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}
