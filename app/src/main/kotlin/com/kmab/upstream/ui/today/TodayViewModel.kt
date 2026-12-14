package com.kmab.upstream.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.data.repo.OccurrenceRepository
import com.kmab.upstream.data.repo.ReminderRepository
import com.kmab.upstream.data.repo.SourceRepository
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.kinds.MeasurableConfig
import com.kmab.upstream.engine.kinds.YesNoConfig
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.ResponseHandler
import com.kmab.upstream.engine.registry.TriggerHandler
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.engine.time.LocalSchedule
import com.kmab.upstream.runtime.EngineRunner
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

data class NeedsYouItem(
    val occurrence: Occurrence,
    val reminder: Reminder,
    val metaText: String,
    val yesLabel: String = "Done",
    val noLabel: String = "Skip",
    val unit: String = "",
    val step: Double = 1.0,
    val quickAnswers: List<Double> = listOf(1.0),
    val todayTotal: Double = 0.0,
    val target: Double? = null,
    val endsAtText: String = "",
    val minutesLeft: Long = 0L,
    val activeProgress: Float = 0f,
    val deliverAtText: String = "",
)

data class UpstreamItem(
    val reminder: Reminder,
    val scheduledFor: Instant,
    val timeText: String,
    val summary: String,
    val fromSource: Boolean,
)

data class WatchingItem(
    val reminder: Reminder,
    val sourceName: String,
    val signal: String,
    val currentValue: Double,
    val threshold: Double,
    val unit: String,
)

data class DownstreamItem(
    val occurrence: Occurrence,
    val reminder: Reminder,
    val timeText: String,
    val summary: String,
    val tailLabel: String?,
)

data class TodayUiState(
    val dateTitle: String = "",
    val dateSub: String = "",
    val nowText: String = "",
    val tally: String = "",
    val isEmpty: Boolean = true,
    val needsYou: List<NeedsYouItem> = emptyList(),
    val upstream: List<UpstreamItem> = emptyList(),
    val watching: List<WatchingItem> = emptyList(),
    val downstream: List<DownstreamItem> = emptyList(),
    val use24Hour: Boolean = true,
)

data class TodaySnackMessage(
    val text: String,
    val canUndo: Boolean = false,
)

class TodayViewModel(
    private val reminderRepo: ReminderRepository,
    private val occurrenceRepo: OccurrenceRepository,
    private val sourceRepo: SourceRepository,
    private val stateStore: EngineStateStore,
    private val registry: Registry,
    private val clock: Clock,
    clockTick: StateFlow<Int>,
    private val use24Hour: Boolean = true,
    private val engineRunner: EngineRunner? = null,
) : ViewModel() {

    private var lastUndoSnapshot: Occurrence? = null
    private val _snack = MutableSharedFlow<TodaySnackMessage>(extraBufferCapacity = 4)
    val snack = _snack.asSharedFlow()

    private val timeFmt24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val timeFmt12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dayTitleFmt = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private val dateSubFmt = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)

    val uiState: StateFlow<TodayUiState> = combine(
        reminderRepo.observeAll(),
        occurrenceRepo.observeAll(),
        sourceRepo.observeSources(),
        sourceRepo.observeReadings(),
        clockTick,
    ) { reminders, occurrences, sources, readings, _ ->
        buildState(reminders, occurrences, sources, readings)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayUiState(use24Hour = use24Hour),
    )

    private fun buildState(
        reminders: List<Reminder>,
        allOccurrences: List<Occurrence>,
        sources: List<com.kmab.upstream.engine.model.Source>,
        readings: List<SignalReading>,
    ): TodayUiState {
        val now = clock.now()
        val zone = clock.zone
        val zNow = now.atZone(zone)
        val dayStart = LocalSchedule.startOfDay(now, zone)
        val dayEnd = LocalSchedule.addDays(now, 1L, zone)

        val remById = reminders.associateBy { it.id }
        val readingMap = readings.associateBy { it.sourceId to it.signal }
        val sourceMap = sources.associateBy { it.id }

        val todayOccs = allOccurrences.filter {
            !it.scheduledFor.isBefore(dayStart) && it.scheduledFor.isBefore(dayEnd)
        }
        val openOccs = allOccurrences.filter { it.status.isOpen }

        val oneHourLater = now.plus(Duration.ofHours(1))
        val orderMap = mapOf(
            OccurrenceStatus.ACTIVE to 0,
            OccurrenceStatus.PENDING to 1,
            OccurrenceStatus.DEFERRED to 2,
        )

        val measurableTotals = todayOccs
            .filter { it.status == OccurrenceStatus.ANSWERED }
            .groupBy { it.reminderId }
            .mapValues { (_, list) ->
                list.sumOf { (it.answer as? JsonPrimitive)?.doubleOrNull ?: 0.0 }
            }

        val needsItems = openOccs
            .filter { occ ->
                when (occ.status) {
                    OccurrenceStatus.ACTIVE, OccurrenceStatus.PENDING -> true
                    OccurrenceStatus.DEFERRED -> occ.deliverAt != null && !occ.deliverAt!!.isAfter(oneHourLater)
                    else -> false
                }
            }
            .sortedWith(compareBy<Occurrence>({ orderMap[it.status] ?: 9 }, { -it.firedAt.toEpochMilli() }))
            .mapNotNull { occ ->
                val rem = remById[occ.reminderId] ?: return@mapNotNull null
                toNeedsYouItem(occ, rem, now, zone, measurableTotals[rem.id] ?: 0.0)
            }

        val downItems = todayOccs
            .filter { !it.status.isOpen }
            .sortedByDescending { it.answeredAt ?: it.deliveredAt ?: it.firedAt }
            .mapNotNull { occ ->
                val rem = remById[occ.reminderId] ?: return@mapNotNull null
                val ts = occ.answeredAt ?: occ.deliveredAt ?: occ.firedAt
                val answerLabel = formatAnswerLabel(occ, rem)
                DownstreamItem(
                    occurrence = occ,
                    reminder = rem,
                    timeText = formatClock(ts),
                    summary = answerLabel ?: occ.note ?: statusDefaultLabel(occ.status),
                    tailLabel = if (occ.status == OccurrenceStatus.ANSWERED) answerLabel else null,
                )
            }

        val doneCount = downItems.count { it.occurrence.status == OccurrenceStatus.ANSWERED }
        val waitingCount = needsItems.count { it.occurrence.status == OccurrenceStatus.PENDING }
        val sentCount = downItems.count { it.occurrence.status == OccurrenceStatus.INFO }
        val tally = listOfNotNull(
            doneCount.takeIf { it > 0 }?.let { "$it done" },
            waitingCount.takeIf { it > 0 }?.let { "$it waiting" },
            sentCount.takeIf { it > 0 }?.let { "$it sent" },
        ).joinToString(" · ")

        val engine = Engine(registry, clock)
        val upstreamItems = mutableListOf<UpstreamItem>()
        for (rem in reminders) {
            if (!rem.enabled || rem.brokenReason != null) continue
            val desc = engine.describe(rem)
            val ctx = FiringContext(
                now = now,
                zone = zone,
                reminder = rem,
                occurrences = allOccurrences.filter { it.reminderId == rem.id },
                reading = { s, g -> readingMap[s to g] },
                sourceName = { sourceMap[it]?.name ?: it },
            )
            rem.triggers.forEachIndexed { idx, trig ->
                @Suppress("UNCHECKED_CAST")
                val h = registry.get(trig.kind) as? TriggerHandler<Any> ?: return@forEachIndexed
                val cfg = (h.parse(trig.config, trig.configVersion) as? ParseResult.Ok)?.value ?: return@forEachIndexed
                var cursor = now
                repeat(24) {
                    val next = h.nextFireAfter(cfg, cursor, ctx) ?: return@forEachIndexed
                    if (!next.isBefore(dayEnd)) return@forEachIndexed
                    upstreamItems += UpstreamItem(
                        reminder = rem,
                        scheduledFor = next,
                        timeText = formatClock(next),
                        summary = desc.whenLines.getOrNull(idx) ?: rem.title,
                        fromSource = trig.kind == "core.signalTime",
                    )
                    cursor = next
                }
            }
        }
        upstreamItems.sortBy { it.scheduledFor }

        val watchingItems = reminders
            .filter { it.enabled && it.brokenReason == null }
            .mapNotNull { rem ->
                val trig = rem.triggers.firstOrNull { it.kind == "core.signalThreshold" } ?: return@mapNotNull null
                val sId = (trig.config["sourceId"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                val sig = (trig.config["signal"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                val th = (trig.config["value"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val reading = readingMap[sId to sig]
                val num = (reading?.value as? SignalValue.Numeric)?.value ?: return@mapNotNull null
                val srcName = sourceMap[sId]?.name?.substringBefore(" —")?.substringBefore(" ·") ?: sId
                WatchingItem(
                    reminder = rem,
                    sourceName = srcName,
                    signal = sig,
                    currentValue = num,
                    threshold = th,
                    unit = "%",
                )
            }

        return TodayUiState(
            dateTitle = dayTitleFmt.format(zNow),
            dateSub = "Today · ${dateSubFmt.format(zNow)}",
            nowText = formatClock(now),
            tally = tally,
            isEmpty = reminders.isEmpty(),
            needsYou = needsItems,
            upstream = upstreamItems,
            watching = watchingItems,
            downstream = downItems,
            use24Hour = use24Hour,
        )
    }

    private fun toNeedsYouItem(
        occ: Occurrence,
        rem: Reminder,
        now: Instant,
        zone: java.time.ZoneId,
        todayTotal: Double,
    ): NeedsYouItem {
        val scheduledStr = formatClock(occ.scheduledFor)
        if (occ.status == OccurrenceStatus.ACTIVE && occ.endsAt != null) {
            val leftMin = Duration.between(now, occ.endsAt).toMinutes().coerceAtLeast(0L)
            val totalMin = Duration.between(occ.firedAt, occ.endsAt).toMinutes().coerceAtLeast(1L)
            val elapsedMin = (totalMin - leftMin).coerceAtLeast(0L)
            return NeedsYouItem(
                occurrence = occ,
                reminder = rem,
                metaText = "$leftMin min left",
                endsAtText = formatClock(occ.endsAt!!),
                minutesLeft = leftMin,
                activeProgress = elapsedMin.toFloat() / totalMin.toFloat(),
            )
        }
        if (occ.status == OccurrenceStatus.DEFERRED && occ.deliverAt != null) {
            return NeedsYouItem(
                occurrence = occ,
                reminder = rem,
                metaText = "Held until ${formatClock(occ.deliverAt!!)}",
                deliverAtText = formatClock(occ.deliverAt!!),
            )
        }

        val resp = rem.response
        val h = resp?.let { registry.get(it.kind) as? ResponseHandler<*> }
        if (resp?.kind == "core.measurable" && h != null) {
            @Suppress("UNCHECKED_CAST")
            val mh = h as ResponseHandler<MeasurableConfig>
            val cfg = (mh.parse(resp.config, resp.configVersion) as? ParseResult.Ok)?.value ?: MeasurableConfig()
            val quick = if (cfg.quickAnswers.isNotEmpty()) cfg.quickAnswers else listOf(cfg.step)
            val totalStr = if (todayTotal % 1.0 == 0.0) todayTotal.toLong().toString() else todayTotal.toString()
            val targetStr = cfg.target?.value?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
            val meta = if (targetStr != null) "$scheduledStr · $totalStr of $targetStr ${cfg.unit} today"
            else "$scheduledStr · $totalStr ${cfg.unit} today"
            return NeedsYouItem(
                occurrence = occ,
                reminder = rem,
                metaText = meta,
                unit = cfg.unit,
                step = cfg.step,
                quickAnswers = quick,
                todayTotal = todayTotal,
                target = cfg.target?.value,
            )
        }

        val yesNoCfg = if (resp?.kind == "core.yesNo" && h != null) {
            @Suppress("UNCHECKED_CAST")
            val yh = h as ResponseHandler<YesNoConfig>
            (yh.parse(resp.config, resp.configVersion) as? ParseResult.Ok)?.value ?: YesNoConfig()
        } else YesNoConfig()

        val lastNudge = occ.lastNotifiedAt
        val asked = occ.askedAt ?: occ.firedAt
        val meta = if (lastNudge != null && lastNudge.isAfter(asked)) {
            "$scheduledStr · nudged ${relativeAgo(lastNudge, now)}"
        } else {
            "$scheduledStr · asked ${relativeAgo(asked, now)}"
        }
        return NeedsYouItem(
            occurrence = occ,
            reminder = rem,
            metaText = meta,
            yesLabel = yesNoCfg.yesLabel,
            noLabel = yesNoCfg.noLabel,
        )
    }

    fun answer(occurrenceId: String, value: JsonElement) {
        viewModelScope.launch {
            val state = stateStore.loadEngineState()
            val rem = state.occurrences.find { it.id == occurrenceId }
                ?.let { occ -> state.reminders.find { it.id == occ.reminderId } }
                ?: return@launch
            val now = clock.now()
            val res = if (engineRunner != null) {
                engineRunner.answer(occurrenceId, value, fromNotification = false)
            } else {
                val prev = state.occurrences.find { it.id == occurrenceId } ?: return@launch
                val engine = Engine(registry, clock)
                engine.load(state)
                when (val r = engine.answer(occurrenceId, value, now)) {
                    is ParseResult.Ok -> {
                        stateStore.applyEffects(r.value, now)
                        ParseResult.Ok(prev)
                    }
                    is ParseResult.Error -> r
                }
            }
            if (res is ParseResult.Ok) {
                lastUndoSnapshot = res.value
                val verb = formatVerb(value, rem)
                _snack.tryEmit(TodaySnackMessage("$verb · ${formatClock(now)}", canUndo = true))
            }
        }
    }

    fun skip(occurrenceId: String) {
        viewModelScope.launch {
            val now = clock.now()
            val res = if (engineRunner != null) {
                engineRunner.skip(occurrenceId, fromNotification = false)
            } else {
                val state = stateStore.loadEngineState()
                val prev = state.occurrences.find { it.id == occurrenceId } ?: return@launch
                val engine = Engine(registry, clock)
                engine.load(state)
                when (val r = engine.skip(occurrenceId, now)) {
                    is ParseResult.Ok -> {
                        stateStore.applyEffects(r.value, now)
                        ParseResult.Ok(prev)
                    }
                    is ParseResult.Error -> r
                }
            }
            if (res is ParseResult.Ok) {
                lastUndoSnapshot = res.value
                _snack.tryEmit(TodaySnackMessage("Skipped · ${formatClock(now)}", canUndo = true))
            }
        }
    }

    fun endEarly(occurrenceId: String) {
        viewModelScope.launch {
            engineRunner?.endEarly(occurrenceId)
        }
    }

    fun sendNow(occurrenceId: String) {
        viewModelScope.launch {
            engineRunner?.sendNow(occurrenceId)
        }
    }

    fun undoLast() {
        val snap = lastUndoSnapshot ?: return
        lastUndoSnapshot = null
        viewModelScope.launch {
            if (engineRunner != null) {
                engineRunner.undo(snap)
            } else {
                occurrenceRepo.upsertAll(listOf(snap), emptyList())
            }
        }
    }

    private fun formatClock(instant: Instant): String {
        val z = instant.atZone(clock.zone)
        return (if (use24Hour) timeFmt24 else timeFmt12).format(z)
    }

    private fun relativeAgo(from: Instant, now: Instant): String {
        val mins = Duration.between(from, now).toMinutes().coerceAtLeast(0L)
        return when {
            mins < 1L -> "just now"
            mins < 60L -> "$mins min ago"
            else -> "${mins / 60L} h ${mins % 60L} min ago"
        }
    }

    private fun formatVerb(value: JsonElement, rem: Reminder): String {
        val prim = value as? JsonPrimitive
        if (prim != null && prim.isString && prim.content == "yes") {
            val label = (rem.response?.config?.get("yesLabel") as? JsonPrimitive)?.content
            return label ?: "Done"
        }
        val num = prim?.doubleOrNull
        if (num != null) {
            val unit = (rem.response?.config?.get("unit") as? JsonPrimitive)?.content ?: ""
            val numStr = if (num % 1.0 == 0.0) num.toLong().toString() else num.toString()
            return "+$numStr $unit".trim()
        }
        return "Done"
    }

    private fun formatAnswerLabel(occ: Occurrence, rem: Reminder): String? {
        val ans = occ.answer as? JsonPrimitive ?: return null
        if (ans.isString && ans.content == "yes") {
            return (rem.response?.config?.get("yesLabel") as? JsonPrimitive)?.content ?: "Done"
        }
        val num = ans.doubleOrNull
        if (num != null) {
            val unit = (rem.response?.config?.get("unit") as? JsonPrimitive)?.content ?: ""
            val numStr = if (num % 1.0 == 0.0) num.toLong().toString() else num.toString()
            return "$numStr $unit".trim()
        }
        return ans.content
    }

    private fun statusDefaultLabel(status: OccurrenceStatus): String = when (status) {
        OccurrenceStatus.ANSWERED -> "Done"
        OccurrenceStatus.SKIPPED -> "Skipped"
        OccurrenceStatus.MISSED -> "Missed"
        OccurrenceStatus.INFO -> "Sent"
        OccurrenceStatus.SUPPRESSED -> "Not sent"
        OccurrenceStatus.DEFERRED -> "Held"
        OccurrenceStatus.ACTIVE -> "In progress"
        OccurrenceStatus.PENDING -> "Waiting for you"
    }
}
