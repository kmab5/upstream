package com.kmab.upstream.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmab.upstream.engine.kinds.coreTemplates
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.ui.theme.UpstreamShape
import com.kmab.upstream.ui.theme.UpstreamTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickTemplateSheet(
    onDismiss: () -> Unit,
    onSelect: (template: Reminder, delayMinutes: Long?) -> Unit,
) {
    val t = UpstreamTheme.tokens
    val templates = remember { coreTemplates() }
    val delays = remember {
        listOf<Pair<Long?, String>>(
            1L to "In 1 min",
            2L to "In 2 min",
            5L to "In 5 min",
            null to "Default schedule",
        )
    }
    var selectedDelay by remember { mutableStateOf<Long?>(1L) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = UpstreamShape.sheet,
        containerColor = t.surface,
        contentColor = t.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Start from a template",
                style = UpstreamTheme.type.m3.titleLarge,
                color = t.text,
            )
            Text(
                text = "Pick when the first reminder should fire so you can test notifications right away or use its daily schedule.",
                style = UpstreamTheme.type.m3.bodyMedium,
                color = t.muted,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(delays, key = { it.second }) { (mins, label) ->
                    FilterChip(
                        selected = selectedDelay == mins,
                        onClick = { selectedDelay = mins },
                        label = { Text(label, style = UpstreamTheme.type.m3.labelLarge) },
                        colors = UpstreamTheme.filterChipColors(),
                        shape = UpstreamShape.chip,
                    )
                }
            }

            templates.forEach { tpl ->
                val subtitle = when {
                    selectedDelay == 1L && tpl.id == "tpl-workout" -> "2-min session in 1 min · Ask Done/Skip at end"
                    selectedDelay != null -> "Fires once in $selectedDelay min · ${tpl.category ?: "General"}"
                    tpl.id == "tpl-meds" -> "Daily at 08:00 · Taken / Skip · re-notify 10 min"
                    tpl.id == "tpl-workout" -> "Daily at 18:00 for 45 min · asks at the end"
                    tpl.id == "tpl-water" -> "Every 2 h, 08:00-22:00 · measurable (glasses)"
                    else -> "One-off in 1 hour · notification only"
                }
                Surface(
                    color = t.surface2.copy(alpha = 0.55f),
                    shape = UpstreamShape.card,
                    border = BorderStroke(1.dp, t.line),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { onSelect(tpl, selectedDelay) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ReminderIcon(iconName = tpl.icon, color = tpl.color, size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.title, style = UpstreamTheme.type.m3.titleMedium, color = t.text)
                            Text(subtitle, style = UpstreamTheme.type.m3.bodyMedium, color = t.muted)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
