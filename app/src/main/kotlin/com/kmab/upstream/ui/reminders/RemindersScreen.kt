package com.kmab.upstream.ui.reminders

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kmab.upstream.data.prefs.RemindersFilter
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.ui.components.FabAboveSnackbarOverlay
import com.kmab.upstream.ui.components.QuickTemplateSheet
import com.kmab.upstream.ui.components.ReminderIcon
import com.kmab.upstream.ui.components.RiverBackground
import com.kmab.upstream.ui.icons.UpstreamIcons
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamSpace
import com.kmab.upstream.ui.theme.UpstreamTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    viewModel: RemindersViewModel,
    onPickTemplate: ((Reminder, Long?) -> Unit)? = null,
    onNewReminderClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val t = UpstreamTheme.tokens
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var templateSheetOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.snack.collect { msg ->
            val res = snackbarHostState.showSnackbar(
                message = msg.text,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
                viewModel.setEnabled(msg.reminderId, msg.previousEnabled)
            }
        }
    }

    val chips = listOf(
        RemindersFilter.ALL to "All",
        RemindersFilter.SCHEDULED to "Scheduled",
        RemindersFilter.SOURCES to "From sources",
        RemindersFilter.PAUSED to "Paused",
        RemindersFilter.ATTENTION to if (state.attentionCount > 0) "Needs attention (${state.attentionCount})" else "Needs attention",
    )

    RiverBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text("Reminders", style = UpstreamTheme.type.m3.headlineMedium, color = t.text)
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
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    item(key = "filter-chips") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = UpstreamSpace.gutter, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(chips, key = { it.first.name }) { (filter, label) ->
                                val selected = state.filter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectFilter(filter) },
                                    label = { Text(label, style = UpstreamTheme.type.m3.labelLarge) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = UpstreamIcons.byName("check"),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else null,
                                    colors = UpstreamTheme.filterChipColors(),
                                    shape = UpstreamShape.chip,
                                )
                            }
                        }
                    }

                    if (state.groups.isEmpty() || state.groups.all { it.items.isEmpty() }) {
                        item(key = "empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = when (state.filter) {
                                        RemindersFilter.PAUSED -> "No paused reminders"
                                        RemindersFilter.ATTENTION -> "Everything looks healthy"
                                        else -> "No reminders here"
                                    },
                                    style = UpstreamTheme.type.m3.titleLarge,
                                    color = t.text,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = when (state.filter) {
                                        RemindersFilter.PAUSED -> "Turn a reminder off and it waits here."
                                        RemindersFilter.ATTENTION -> "Broken configs or missing sources show up here."
                                        else -> "Tap New reminder to create one."
                                    },
                                    style = UpstreamTheme.type.m3.bodyMedium,
                                    color = t.muted,
                                )
                            }
                        }
                    } else {
                        state.groups.forEach { group ->
                            if (group.category != null) {
                                item(key = "cat-${group.category}") {
                                    Text(
                                        text = group.category,
                                        style = UpstreamTheme.type.m3.titleMedium,
                                        color = t.text,
                                        modifier = Modifier.padding(
                                            start = UpstreamSpace.gutter,
                                            end = UpstreamSpace.gutter,
                                            top = 16.dp,
                                            bottom = 4.dp,
                                        ),
                                    )
                                }
                            }
                            items(group.items, key = { it.reminder.id }) { row ->
                                val r = row.reminder
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = UpstreamSpace.rowMin)
                                        .padding(horizontal = UpstreamSpace.gutter, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ReminderIcon(
                                        iconName = r.icon,
                                        color = r.color,
                                        size = 40.dp,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = r.title,
                                            style = UpstreamTheme.type.m3.titleMedium,
                                            color = if (r.enabled) t.text else t.muted,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (row.fromSource) {
                                                Icon(
                                                    imageVector = UpstreamIcons.byName("water"),
                                                    contentDescription = null,
                                                    tint = t.muted,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Text(
                                                text = row.nextText,
                                                style = UpstreamTheme.type.m3.bodyMedium,
                                                color = if (row.brokenReason != null) t.missed else t.muted,
                                            )
                                            val glyphIcon = when (row.glyph) {
                                                ResponseGlyph.NONE -> "send"
                                                ResponseGlyph.YES_NO -> "check_box"
                                                ResponseGlyph.MEASURABLE -> "add_circle"
                                            }
                                            Icon(
                                                imageVector = UpstreamIcons.byName(glyphIcon),
                                                contentDescription = null,
                                                tint = t.dim,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = r.enabled,
                                        onCheckedChange = { viewModel.toggleEnabled(r) },
                                        colors = UpstreamTheme.switchColors(),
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
                            onClick = {
                                when {
                                    onNewReminderClick != null -> onNewReminderClick()
                                    onPickTemplate != null -> templateSheetOpen = true
                                    else -> scope.launch {
                                        snackbarHostState.showSnackbar("Editor and templates arrive in M3")
                                    }
                                }
                            },
                            shape = UpstreamShape.fab,
                            containerColor = t.buoy,
                            contentColor = t.onBuoy,
                            icon = {
                                Icon(imageVector = UpstreamIcons.byName("add"), contentDescription = null)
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
