package com.kmab.upstream.ui.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kmab.upstream.data.prefs.RemindersFilter
import com.kmab.upstream.data.prefs.SettingsStore
import com.kmab.upstream.data.repo.ReminderRepository
import com.kmab.upstream.data.repo.SourceRepository
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.TriggerHandler
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.runtime.EngineRunner
import com.kmab.upstream.runtime.WakeReason
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ResponseGlyph { NONE, YES_NO, MEASURABLE }

data class ReminderRowModel(
    val reminder: Reminder,
    val nextText: String,
    val fromSource: Boolean,
    val glyph: ResponseGlyph,
    val brokenReason: String?,
)

data class ReminderGroup(
    val category: String?,
    val items: List<ReminderRowModel>,
)

data class RemindersUiState(
    val filter: RemindersFilter = RemindersFilter.ALL,
    val groups: List<ReminderGroup> = emptyList(),
    val attentionCount: Int = 0,
)

data class RemindersSnackMessage(
    val text: String,
    val reminderId: String,
    val previousEnabled: Boolean,
)

class RemindersViewModel(
    private val reminderRepo: ReminderRepository,
    sourceRepo: SourceRepository,
    private val settingsStore: SettingsStore,
    private val registry: Registry,
    private val clock: Clock,
    private val engineRunner: EngineRunner? = null,
) : ViewModel() {

    private val _snack = MutableSharedFlow<RemindersSnackMessage>(extraBufferCapacity = 4)
    val snack = _snack.asSharedFlow()

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val dayTimeFmt = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ENGLISH)

    val uiState: StateFlow<RemindersUiState> = combine(
        reminderRepo.observeAll(),
        sourceRepo.observeReadings(),
        settingsStore.remindersFilter,
    ) { reminders, readings, filter ->
        buildState(reminders, readings, filter)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RemindersUiState(),
    )

    private fun buildState(
        reminders: List<Reminder>,
        readings: List<SignalReading>,
        filter: RemindersFilter,
    ): RemindersUiState {
        val now = clock.now()
        val zone = clock.zone
        val today = now.atZone(zone).toLocalDate()
        val readingMap = readings.associateBy { it.sourceId to it.signal }

        val filtered = reminders.filter { r ->
            val isSource = r.triggers.any { it.kind == "core.signalThreshold" || it.kind == "core.signalTime" }
            when (filter) {
                RemindersFilter.ALL -> true
                RemindersFilter.SCHEDULED -> !isSource
                RemindersFilter.SOURCES -> isSource
                RemindersFilter.PAUSED -> !r.enabled
                RemindersFilter.ATTENTION -> r.brokenReason != null
            }
        }

        val models = filtered.map { r ->
            val isSource = r.triggers.any { it.kind == "core.signalThreshold" || it.kind == "core.signalTime" }
            val nextText = computeNextText(r, now, today, zone, readingMap)
            val glyph = when (r.response?.kind) {
                null -> ResponseGlyph.NONE
                "core.measurable" -> ResponseGlyph.MEASURABLE
                else -> ResponseGlyph.YES_NO
            }
            ReminderRowModel(
                reminder = r,
                nextText = nextText,
                fromSource = isSource,
                glyph = glyph,
                brokenReason = r.brokenReason,
            )
        }

        val hasAnyCategory = models.any { !it.reminder.category.isNullOrBlank() }
        val groups = if (hasAnyCategory) {
            val grouped = models.groupBy { it.reminder.category?.takeIf { c -> c.isNotBlank() } ?: "Other" }
            grouped.entries
                .sortedWith(compareBy<Map.Entry<String, List<ReminderRowModel>>> { it.key == "Other" }.thenBy { it.key })
                .map { ReminderGroup(it.key, it.value) }
        } else {
            listOf(ReminderGroup(null, models))
        }

        return RemindersUiState(
            filter = filter,
            groups = groups,
            attentionCount = reminders.count { it.brokenReason != null },
        )
    }

    private fun computeNextText(
        r: Reminder,
        now: Instant,
        today: LocalDate,
        zone: java.time.ZoneId,
        readings: Map<Pair<String, String>, SignalReading>,
    ): String {
        if (r.brokenReason != null) return "Needs attention"
        if (!r.enabled) return "Paused"

        val thresh = r.triggers.firstOrNull { it.kind == "core.signalThreshold" }
        if (thresh != null) {
            val sId = (thresh.config["sourceId"] as? JsonPrimitive)?.content
            val sig = (thresh.config["signal"] as? JsonPrimitive)?.content
            val num = (readings[sId to sig]?.value as? SignalValue.Numeric)?.value
            if (num != null) return "Watching · ${num.toInt()}%"
            return "Watching"
        }

        val ctx = FiringContext(
            now = now,
            zone = zone,
            reminder = r,
            occurrences = emptyList(),
            reading = { s, g -> readings[s to g] },
        )
        val next = r.triggers.mapNotNull { trig ->
            @Suppress("UNCHECKED_CAST")
            val h = registry.get(trig.kind) as? TriggerHandler<Any> ?: return@mapNotNull null
            val cfg = (h.parse(trig.config, trig.configVersion) as? ParseResult.Ok)?.value ?: return@mapNotNull null
            h.nextFireAfter(cfg, now, ctx)
        }.minOrNull() ?: return "No upcoming fire"

        val z = next.atZone(zone)
        return when (z.toLocalDate()) {
            today -> timeFmt.format(z)
            today.plusDays(1) -> "Tomorrow ${timeFmt.format(z)}"
            else -> dayTimeFmt.format(z)
        }
    }

    fun selectFilter(filter: RemindersFilter) {
        viewModelScope.launch {
            settingsStore.setRemindersFilter(filter)
        }
    }

    fun toggleEnabled(reminder: Reminder) {
        viewModelScope.launch {
            val prev = reminder.enabled
            reminderRepo.upsert(reminder.copy(enabled = !prev, updatedAt = clock.now()))
            engineRunner?.runNow(WakeReason.REMINDER_CHANGED)
            _snack.tryEmit(
                RemindersSnackMessage(
                    text = if (!prev) "${reminder.title} resumed" else "${reminder.title} paused",
                    reminderId = reminder.id,
                    previousEnabled = prev,
                )
            )
        }
    }

    fun setEnabled(reminderId: String, enabled: Boolean) {
        viewModelScope.launch {
            val existing = reminderRepo.get(reminderId) ?: return@launch
            reminderRepo.upsert(existing.copy(enabled = enabled, updatedAt = clock.now()))
            engineRunner?.runNow(WakeReason.REMINDER_CHANGED)
        }
    }
}
