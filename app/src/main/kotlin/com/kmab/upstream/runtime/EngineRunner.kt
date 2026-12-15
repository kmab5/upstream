package com.kmab.upstream.runtime

import com.kmab.upstream.data.prefs.LastWakeInfo
import com.kmab.upstream.data.prefs.WakeLogStore
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.data.repo.OccurrenceRepository
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.EngineState
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.engine.time.LocalSchedule
import com.kmab.upstream.runtime.notify.EffectNotifier
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class WakeReason {
    APP_START,
    APP_RESUME,
    ALARM,
    BOOT,
    TIME_CHANGE,
    PACKAGE_REPLACED,
    REMINDER_CHANGED,
    MANUAL_CHECK,
}

class EngineRunner(
    private val stateStore: EngineStateStore,
    private val occurrenceRepo: OccurrenceRepository,
    private val registry: Registry,
    private val clock: Clock,
    private val wakeScheduler: AlarmScheduler,
    private val notifier: EffectNotifier,
    private val wakeLogStore: WakeLogStore,
    private val isUserUnlocked: () -> Boolean = { true },
    private val use24Hour: () -> Boolean = { true },
    private val onStateChanged: () -> Unit = {},
) {
    private val mutex = Mutex()
    private val fmt24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val fmt12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    suspend fun runNow(reason: WakeReason): Instant? = mutex.withLock {
        runLocked(reason, onlyIfDue = false)
    }

    suspend fun runIfDue(): Instant? = mutex.withLock {
        runLocked(WakeReason.ALARM, onlyIfDue = true)
    }

    private suspend fun runLocked(reason: WakeReason, onlyIfDue: Boolean): Instant? {
        if (!isUserUnlocked()) return null
        val state = stateStore.loadEngineState()
        val now = clock.now()
        val engine = Engine(registry, clock)
        engine.load(state, now)
        val expectedBefore = engine.nextWake()
        val advanceTarget = if (
            reason == WakeReason.ALARM &&
            expectedBefore != null &&
            expectedBefore.isAfter(now) &&
            Duration.between(now, expectedBefore) <= ALARM_EARLY_GRACE
        ) {
            expectedBefore
        } else {
            now
        }
        if (onlyIfDue && (expectedBefore == null || expectedBefore.isAfter(advanceTarget))) {
            return expectedBefore
        }
        val effects = engine.advanceTo(advanceTarget)
        stateStore.applyEffects(effects, advanceTarget)
        val after = engine.state()
        dispatchEffects(effects, after, advanceTarget)
        val nextWake = engine.nextWake()
        val sched = wakeScheduler.schedule(nextWake)
        wakeLogStore.recordWake(
            LastWakeInfo(
                atEpochMs = now.toEpochMilli(),
                expectedAtEpochMs = expectedBefore?.takeIf { !it.isAfter(advanceTarget) }?.toEpochMilli(),
                reason = reason.name,
                exact = sched.exactUsed,
                nextWakeEpochMs = sched.scheduledAt?.toEpochMilli(),
            )
        )
        onStateChanged()
        return nextWake
    }

    suspend fun answer(
        occurrenceId: String,
        value: JsonElement,
        fromNotification: Boolean = false,
    ): ParseResult<Occurrence> = mutex.withLock {
        if (!isUserUnlocked()) return@withLock ParseResult.Error(mapOf("boot" to "Device locked"))
        val state = stateStore.loadEngineState()
        val prev = state.occurrences.find { it.id == occurrenceId }
            ?: return@withLock ParseResult.Error(mapOf("occurrence" to "No such occurrence"))
        val rem = state.reminders.find { it.id == prev.reminderId }
        val now = clock.now()
        val engine = Engine(registry, clock)
        engine.load(state, now)
        when (val res = engine.answer(occurrenceId, value, now)) {
            is ParseResult.Ok -> {
                stateStore.applyEffects(res.value, now)
                val after = engine.state()
                val remaining = pendingCount(after.occurrences, prev.reminderId)
                if (fromNotification && rem != null) {
                    val label = "${formatVerb(value, rem)} · ${formatClock(now)}"
                    notifier.postConfirmation(occurrenceId, rem.title, label)
                    if (remaining < 2) {
                        notifier.cancel(occurrenceId = "", reminderId = prev.reminderId, remainingPendingCount = remaining)
                    }
                } else {
                    dispatchEffects(res.value, after, now)
                }
                wakeScheduler.schedule(engine.nextWake())
                onStateChanged()
                ParseResult.Ok(prev)
            }
            is ParseResult.Error -> res
        }
    }

    suspend fun skip(
        occurrenceId: String,
        fromNotification: Boolean = false,
    ): ParseResult<Occurrence> = mutex.withLock {
        if (!isUserUnlocked()) return@withLock ParseResult.Error(mapOf("boot" to "Device locked"))
        val state = stateStore.loadEngineState()
        val prev = state.occurrences.find { it.id == occurrenceId }
            ?: return@withLock ParseResult.Error(mapOf("occurrence" to "No such occurrence"))
        val rem = state.reminders.find { it.id == prev.reminderId }
        val now = clock.now()
        val engine = Engine(registry, clock)
        engine.load(state, now)
        when (val res = engine.skip(occurrenceId, now)) {
            is ParseResult.Ok -> {
                stateStore.applyEffects(res.value, now)
                val after = engine.state()
                val remaining = pendingCount(after.occurrences, prev.reminderId)
                if (fromNotification && rem != null) {
                    notifier.postConfirmation(occurrenceId, rem.title, "Skipped · ${formatClock(now)}")
                    if (remaining < 2) {
                        notifier.cancel(occurrenceId = "", reminderId = prev.reminderId, remainingPendingCount = remaining)
                    }
                } else {
                    dispatchEffects(res.value, after, now)
                }
                wakeScheduler.schedule(engine.nextWake())
                onStateChanged()
                ParseResult.Ok(prev)
            }
            is ParseResult.Error -> res
        }
    }

    suspend fun endEarly(occurrenceId: String): ParseResult<Unit> = mutex.withLock {
        if (!isUserUnlocked()) return@withLock ParseResult.Error(mapOf("boot" to "Device locked"))
        val state = stateStore.loadEngineState()
        val engine = Engine(registry, clock)
        val now = clock.now()
        engine.load(state, now)
        when (val res = engine.endEarly(occurrenceId, now)) {
            is ParseResult.Ok -> {
                stateStore.applyEffects(res.value, now)
                dispatchEffects(res.value, engine.state(), now)
                wakeScheduler.schedule(engine.nextWake())
                onStateChanged()
                ParseResult.Ok(Unit)
            }
            is ParseResult.Error -> res
        }
    }

    suspend fun sendNow(occurrenceId: String): ParseResult<Unit> = mutex.withLock {
        if (!isUserUnlocked()) return@withLock ParseResult.Error(mapOf("boot" to "Device locked"))
        val state = stateStore.loadEngineState()
        val engine = Engine(registry, clock)
        val now = clock.now()
        engine.load(state, now)
        when (val res = engine.sendNow(occurrenceId, now)) {
            is ParseResult.Ok -> {
                stateStore.applyEffects(res.value, now)
                dispatchEffects(res.value, engine.state(), now)
                wakeScheduler.schedule(engine.nextWake())
                onStateChanged()
                ParseResult.Ok(Unit)
            }
            is ParseResult.Error -> res
        }
    }

    suspend fun undo(previous: Occurrence) = mutex.withLock {
        if (!isUserUnlocked()) return@withLock
        occurrenceRepo.upsertAll(listOf(previous), emptyList())
        val state = stateStore.loadEngineState()
        val now = clock.now()
        val engine = Engine(registry, clock)
        engine.load(state, now)
        wakeScheduler.schedule(engine.nextWake())
        onStateChanged()
    }

    private fun dispatchEffects(effects: List<Effect>, after: EngineState, now: Instant) {
        val zone = clock.zone
        val dayStart = LocalSchedule.startOfDay(now, zone)
        val dayEnd = LocalSchedule.addDays(now, 1L, zone)
        val occById = after.occurrences.associateBy { it.id }

        fun todayTotal(reminderId: String): Double =
            after.occurrences
                .asSequence()
                .filter {
                    it.reminderId == reminderId &&
                        it.status == OccurrenceStatus.ANSWERED &&
                        !it.scheduledFor.isBefore(dayStart) &&
                        it.scheduledFor.isBefore(dayEnd)
                }
                .sumOf { (it.answer as? JsonPrimitive)?.doubleOrNull ?: 0.0 }

        for (effect in effects) {
            when (effect) {
                is Effect.Post -> notifier.postOrUpdate(
                    occurrence = effect.occurrence,
                    reminder = effect.reminder,
                    action = effect.action,
                    alertAgain = true,
                    todayMeasurableTotal = todayTotal(effect.reminder.id),
                    pendingCountForReminder = pendingCount(after.occurrences, effect.reminder.id),
                    now = now,
                )
                is Effect.Update -> notifier.postOrUpdate(
                    occurrence = effect.occurrence,
                    reminder = effect.reminder,
                    action = effect.action,
                    alertAgain = effect.alertAgain,
                    todayMeasurableTotal = todayTotal(effect.reminder.id),
                    pendingCountForReminder = pendingCount(after.occurrences, effect.reminder.id),
                    now = now,
                )
                is Effect.Cancel -> {
                    val occ = occById[effect.occurrenceId]
                    val remId = occ?.reminderId
                    notifier.cancel(
                        occurrenceId = effect.occurrenceId,
                        reminderId = remId,
                        remainingPendingCount = if (remId != null) pendingCount(after.occurrences, remId) else 0,
                    )
                }
                is Effect.Persist, is Effect.MarkBroken -> Unit
            }
        }
    }

    private fun pendingCount(occurrences: List<Occurrence>, reminderId: String): Int =
        occurrences.count { it.reminderId == reminderId && it.status == OccurrenceStatus.PENDING }

    private fun formatClock(instant: Instant): String {
        val z = instant.atZone(clock.zone)
        return (if (use24Hour()) fmt24 else fmt12).format(z)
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

    companion object {
        private val ALARM_EARLY_GRACE: Duration = Duration.ofMillis(2_000L)
    }
}
