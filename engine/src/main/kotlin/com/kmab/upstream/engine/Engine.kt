package com.kmab.upstream.engine

import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.EngineState
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.NotificationShape
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderDescription
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.Slot
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.model.TriggerCursor
import com.kmab.upstream.engine.model.Ulid
import com.kmab.upstream.engine.model.Verdict
import com.kmab.upstream.engine.registry.ActionHandler
import com.kmab.upstream.engine.registry.ConstraintHandler
import com.kmab.upstream.engine.registry.DescribeContext
import com.kmab.upstream.engine.registry.FiringContext
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.ResponseHandler
import com.kmab.upstream.engine.registry.TriggerHandler
import com.kmab.upstream.engine.registry.ValidationResult
import com.kmab.upstream.engine.time.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.time.Duration
import java.time.Instant

class Engine(
    private val registry: Registry,
    private val clock: Clock,
) {
    private val reminders = linkedMapOf<String, Reminder>()
    private val cursors = linkedMapOf<Pair<String, String>, Instant>()
    private val occurrences = mutableListOf<Occurrence>()
    private val sources = linkedMapOf<String, Source>()
    private val readings = linkedMapOf<Pair<String, String>, SignalReading>()
    private var engineNow: Instant = clock.now()

    private val pendingBrokenEffects = mutableListOf<Effect.MarkBroken>()
    private val dirtyOccurrences = linkedMapOf<String, Occurrence>()
    private val dirtyCursors = linkedMapOf<Pair<String, String>, TriggerCursor>()

    fun load(state: EngineState, now: Instant = clock.now()) {
        reminders.clear()
        cursors.clear()
        occurrences.clear()
        sources.clear()
        readings.clear()
        pendingBrokenEffects.clear()
        dirtyOccurrences.clear()
        dirtyCursors.clear()

        engineNow = now
        state.sources.forEach { sources[it.id] = it }
        state.readings.forEach { readings[it.sourceId to it.signal] = it }
        occurrences += state.occurrences
        state.cursors.forEach { cursors[it.reminderId to it.triggerKey] = it.lastProcessedAt }

        for (r in state.reminders) {
            val validation = validateReminder(r)
            if (validation is ParseResult.Ok) {
                reminders[r.id] = r.copy(brokenReason = null)
                for (t in r.triggers) {
                    val key = triggerKey(t)
                    if (!cursors.containsKey(r.id to key)) {
                        cursors[r.id to key] = engineNow
                        dirtyCursors[r.id to key] = TriggerCursor(r.id, key, engineNow)
                    }
                }
            } else {
                val reason = (validation as ParseResult.Error).message
                reminders[r.id] = r.copy(brokenReason = reason)
                pendingBrokenEffects += Effect.MarkBroken(r.id, reason)
            }
        }
    }

    fun state(): EngineState = EngineState(
        reminders = reminders.values.toList(),
        occurrences = occurrences.toList(),
        cursors = cursors.map { (k, v) -> TriggerCursor(k.first, k.second, v) },
        sources = sources.values.toList(),
        readings = readings.values.toList(),
    )

    fun validateReminder(r: Reminder): ParseResult<Unit> {
        val errors = linkedMapOf<String, String>()
        if (r.title.isBlank()) errors["title"] = "Give the reminder a title"
        if (r.triggers.isEmpty()) errors["triggers"] = "Add at least one trigger"
        if (r.actions.isEmpty()) errors["actions"] = "Add at least one action"

        fun validateSlot(list: List<SlotEntry>, prefix: String, expectedSlot: Slot) {
            list.forEachIndexed { i, entry ->
                val h = registry.get(entry.kind)
                if (h == null) {
                    errors["$prefix.$i.kind"] = "Unknown kind \"${entry.kind}\""
                } else if (h.slot != expectedSlot) {
                    errors["$prefix.$i.kind"] = "${entry.kind} is not a ${expectedSlot.name.lowercase()}"
                } else {
                    val parsed = h.parse(entry.config, entry.configVersion)
                    if (parsed is ParseResult.Error) {
                        parsed.errors.forEach { (f, m) -> errors["$prefix.$i.$f"] = m }
                    }
                }
            }
        }

        validateSlot(r.triggers, "triggers", Slot.TRIGGER)
        validateSlot(r.constraints, "constraints", Slot.CONSTRAINT)
        validateSlot(r.actions, "actions", Slot.ACTION)

        r.response?.let { resp ->
            val h = registry.get(resp.kind)
            if (h == null || h.slot != Slot.RESPONSE) {
                errors["response.kind"] = "Unknown response kind \"${resp.kind}\""
            } else {
                val parsed = h.parse(resp.config, resp.configVersion)
                if (parsed is ParseResult.Error) {
                    parsed.errors.forEach { (f, m) -> errors["response.$f"] = m }
                }
            }
            resp.renotifyEvery?.let {
                if (it.toMinutes() < 1L) errors["response.renotifyEvery"] = "Must be at least 1 minute"
            }
            resp.timeout?.let {
                if (it.toMinutes() < 1L) errors["response.timeout"] = "Must be at least 1 minute"
            }
        }

        return if (errors.isEmpty()) ParseResult.Ok(Unit) else ParseResult.Error(errors)
    }

    fun upsertReminder(r: Reminder, now: Instant = clock.now()): ParseResult<List<Effect>> {
        val validation = validateReminder(r)
        if (validation is ParseResult.Error) return validation

        val effects = mutableListOf<Effect>()
        val old = reminders[r.id]
        val clean = r.copy(brokenReason = null)

        val oldCursorsByKey = (old?.triggers ?: emptyList()).associate { triggerKey(it) to cursors[r.id to triggerKey(it)] }
        // Remove stale cursor entries for triggers no longer on this reminder
        cursors.keys.removeAll { it.first == r.id }
        for (t in clean.triggers) {
            val tk = triggerKey(t)
            val prevCursor = oldCursorsByKey[tk]
            val cursorTime = prevCursor ?: now
            cursors[r.id to tk] = cursorTime
            if (prevCursor == null) {
                dirtyCursors[r.id to tk] = TriggerCursor(r.id, tk, cursorTime)
            }
        }

        if (old != null) {
            val newKeys = clean.triggers.map { triggerKey(it) }
            for (i in occurrences.indices) {
                val occ = occurrences[i]
                if (occ.reminderId != r.id || !occ.status.isOpen) continue
                var updated = occ
                val newIndex = newKeys.indexOf(occ.triggerKey)
                if (newIndex >= 0) {
                    if (newIndex != occ.triggerIndex) {
                        updated = updated.copy(triggerIndex = newIndex)
                        occurrences[i] = updated
                        dirtyOccurrences[updated.id] = updated
                    }
                } else if (occ.status == OccurrenceStatus.DEFERRED) {
                    updated = closeOccurrence(i, "trigger removed")
                }
                if (clean.response == null && (updated.status == OccurrenceStatus.PENDING || updated.status == OccurrenceStatus.ACTIVE)) {
                    closeOccurrence(i, "response removed")
                    effects += Effect.Cancel(updated.id)
                }
            }
        }

        reminders[clean.id] = clean
        effects += flushPersist()
        return ParseResult.Ok(effects)
    }

    fun removeReminder(id: String): List<Effect> {
        val r = reminders.remove(id) ?: return emptyList()
        val effects = mutableListOf<Effect>()
        for (i in occurrences.indices) {
            val occ = occurrences[i]
            if (occ.reminderId == id && occ.status.isOpen) {
                closeOccurrence(i, "reminder deleted")
                effects += Effect.Cancel(occ.id)
            }
        }
        cursors.keys.removeAll { it.first == id }
        dirtyCursors.keys.removeAll { it.first == id }
        effects += flushPersist()
        return effects
    }

    fun setReading(reading: SignalReading): List<Effect> {
        val key = reading.sourceId to reading.signal
        val prev = readings[key]
        val changed = prev == null || prev.value != reading.value
        val stored = reading.copy(changedAt = if (changed) reading.observedAt else prev.changedAt)
        readings[key] = stored

        val effects = mutableListOf<Effect>()
        for (rem in reminders.values.toList()) {
            if (!rem.enabled || rem.brokenReason != null) continue
            rem.triggers.forEachIndexed { ti, trig ->
                @Suppress("UNCHECKED_CAST")
                val h = registry.get(trig.kind) as? TriggerHandler<Any> ?: return@forEachIndexed
                val cfg = (h.parse(trig.config, trig.configVersion) as? ParseResult.Ok)?.value ?: return@forEachIndexed
                if (trig.config["sourceId"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } != reading.sourceId) return@forEachIndexed
                if (trig.config["signal"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } != reading.signal) return@forEachIndexed
                if (h.onReading(cfg, stored, prev)) {
                    fire(rem, ti, stored.observedAt, stored.observedAt, effects)
                }
            }
        }
        effects += flushPersist()
        return effects
    }

    fun advanceTo(target: Instant): List<Effect> {
        val effects = mutableListOf<Effect>()
        if (pendingBrokenEffects.isNotEmpty()) {
            effects += pendingBrokenEffects
            pendingBrokenEffects.clear()
        }

        val realNow = clock.now()
        var guard = 0
        while (guard++ < 100_000) {
            val events = nextEvents()
                .map { ev -> ev.copy(effectiveTime = maxOf(ev.scheduledTime, engineNow)) }
                .filter { !it.effectiveTime.isAfter(target) }
            if (events.isEmpty()) break

            events.sortedWith(compareBy<EngineEvent>({ it.effectiveTime }, { it.type.priority })).first().let { ev ->
                engineNow = ev.effectiveTime
                when (ev.type) {
                    EventType.FIRE -> {
                        val rem = ev.reminder
                        val ti = ev.triggerIndex
                        val tk = triggerKey(rem.triggers[ti])
                        val isLateOver6h = Duration.between(ev.scheduledTime, realNow) > LATE_WAKE_CUTOFF
                        val alreadyExists = occurrences.any {
                            it.reminderId == rem.id && it.triggerKey == tk && it.scheduledFor == ev.scheduledTime
                        }
                        if (alreadyExists) {
                            updateCursor(rem.id, tk, ev.scheduledTime)
                        } else if (isLateOver6h) {
                            updateCursor(rem.id, tk, ev.scheduledTime)
                            val occ = Occurrence(
                                id = Ulid.next(realNow.toEpochMilli()),
                                reminderId = rem.id,
                                reminderTitle = rem.title,
                                triggerKey = tk,
                                triggerIndex = ti,
                                scheduledFor = ev.scheduledTime,
                                firedAt = realNow,
                                status = if (rem.response != null) OccurrenceStatus.MISSED else OccurrenceStatus.SUPPRESSED,
                                note = "phone was off",
                            )
                            occurrences += occ
                            dirtyOccurrences[occ.id] = occ
                        } else {
                            fire(rem, ti, ev.scheduledTime, engineNow, effects)
                        }
                    }
                    EventType.RECHECK -> recheck(ev.occurrence!!, ev.reminder, effects)
                    EventType.ASK -> {
                        val idx = indexOfOccurrence(ev.occurrence!!.id)
                        if (idx >= 0) ask(idx, ev.reminder, withNotification = true, effects = effects)
                    }
                    EventType.TIMEOUT -> {
                        val idx = indexOfOccurrence(ev.occurrence!!.id)
                        if (idx >= 0) {
                            val updated = occurrences[idx].copy(status = OccurrenceStatus.MISSED)
                            occurrences[idx] = updated
                            dirtyOccurrences[updated.id] = updated
                            effects += Effect.Cancel(updated.id)
                        }
                    }
                    EventType.RENOTIFY -> {
                        val idx = indexOfOccurrence(ev.occurrence!!.id)
                        if (idx >= 0) {
                            val updated = occurrences[idx].copy(lastNotifiedAt = engineNow)
                            occurrences[idx] = updated
                            dirtyOccurrences[updated.id] = updated
                            notify(updated, ev.reminder, NotificationShape.RENOTIFY, effects)
                        }
                    }
                }
            }
        }
        for (rem in reminders.values) {
            if (!rem.enabled && rem.brokenReason == null) {
                for (t in rem.triggers) {
                    val tk = triggerKey(t)
                    val cur = cursors[rem.id to tk]
                    if (cur == null || target.isAfter(cur)) {
                        updateCursor(rem.id, tk, target)
                    }
                }
            }
        }
        if (target.isAfter(engineNow)) engineNow = target
        effects += flushPersist()
        return effects
    }

    fun answer(occurrenceId: String, answer: JsonElement, now: Instant = clock.now()): ParseResult<List<Effect>> {
        val idx = indexOfOccurrence(occurrenceId)
        if (idx < 0) return ParseResult.Error(mapOf("occurrence" to "No such occurrence"))
        val occ = occurrences[idx]
        if (occ.status != OccurrenceStatus.PENDING && occ.status != OccurrenceStatus.ACTIVE) {
            return ParseResult.Error(mapOf("occurrence" to "Occurrence is ${occ.status.name.lowercase()}"))
        }
        val rem = reminders[occ.reminderId]
            ?: return ParseResult.Error(mapOf("reminder" to "Reminder not found"))
        val resp = rem.response
            ?: return ParseResult.Error(mapOf("response" to "Reminder has no response"))

        @Suppress("UNCHECKED_CAST")
        val h = registry.get(resp.kind) as? ResponseHandler<Any>
            ?: return ParseResult.Error(mapOf("response" to "Unknown response kind"))
        val cfg = (h.parse(resp.config, resp.configVersion) as? ParseResult.Ok)?.value
            ?: return ParseResult.Error(mapOf("response" to "Invalid response config"))
        val valid = h.validate(cfg, answer)
        if (valid is ValidationResult.Error) {
            return ParseResult.Error(mapOf("answer" to valid.message))
        }

        val updated = occ.copy(
            status = OccurrenceStatus.ANSWERED,
            answer = answer,
            answeredAt = now,
        )
        occurrences[idx] = updated
        dirtyOccurrences[updated.id] = updated
        return ParseResult.Ok(listOf(Effect.Cancel(updated.id)) + flushPersist())
    }

    fun skip(occurrenceId: String, now: Instant = clock.now()): ParseResult<List<Effect>> {
        val idx = indexOfOccurrence(occurrenceId)
        if (idx < 0) return ParseResult.Error(mapOf("occurrence" to "No such occurrence"))
        val occ = occurrences[idx]
        if (occ.status != OccurrenceStatus.PENDING && occ.status != OccurrenceStatus.ACTIVE) {
            return ParseResult.Error(mapOf("occurrence" to "Occurrence is ${occ.status.name.lowercase()}"))
        }
        val updated = occ.copy(
            status = OccurrenceStatus.SKIPPED,
            answeredAt = now,
        )
        occurrences[idx] = updated
        dirtyOccurrences[updated.id] = updated
        return ParseResult.Ok(listOf(Effect.Cancel(updated.id)) + flushPersist())
    }

    fun sendNow(occurrenceId: String, now: Instant = clock.now()): ParseResult<List<Effect>> {
        val idx = indexOfOccurrence(occurrenceId)
        if (idx < 0) return ParseResult.Error(mapOf("occurrence" to "No such occurrence"))
        val occ = occurrences[idx]
        if (occ.status != OccurrenceStatus.DEFERRED) {
            return ParseResult.Error(mapOf("occurrence" to "Occurrence is ${occ.status.name.lowercase()}"))
        }
        val rem = reminders[occ.reminderId]
            ?: return ParseResult.Error(mapOf("reminder" to "Reminder not found"))
        engineNow = now
        val effects = mutableListOf<Effect>()
        deliver(idx, rem, now, effects)
        return ParseResult.Ok(effects + flushPersist())
    }

    fun endEarly(occurrenceId: String, now: Instant = clock.now()): ParseResult<List<Effect>> {
        val idx = indexOfOccurrence(occurrenceId)
        if (idx < 0) return ParseResult.Error(mapOf("occurrence" to "No such occurrence"))
        val occ = occurrences[idx]
        if (occ.status != OccurrenceStatus.ACTIVE) {
            return ParseResult.Error(mapOf("occurrence" to "Occurrence is ${occ.status.name.lowercase()}"))
        }
        val rem = reminders[occ.reminderId]
            ?: return ParseResult.Error(mapOf("reminder" to "Reminder not found"))
        engineNow = now
        val effects = mutableListOf<Effect>()
        ask(idx, rem, withNotification = true, effects = effects)
        return ParseResult.Ok(effects + flushPersist())
    }

    fun nextWake(): Instant? =
        nextEvents()
            .map { maxOf(it.scheduledTime, engineNow) }
            .minOrNull()

    fun nextFire(reminderId: String): Instant? =
        nextEvents()
            .filter { it.type == EventType.FIRE && it.reminder.id == reminderId }
            .minOfOrNull { it.scheduledTime }

    fun describe(reminder: Reminder): ReminderDescription {
        val ctx = DescribeContext(zone = clock.zone, sourceName = ::sourceName)

        fun describeEntry(entry: SlotEntry): String {
            @Suppress("UNCHECKED_CAST")
            val h = registry.get(entry.kind) as? com.kmab.upstream.engine.registry.KindHandler<Any> ?: return entry.kind
            val parsed = h.parse(entry.config, entry.configVersion)
            return if (parsed is ParseResult.Ok) h.describe(parsed.value, ctx) else entry.kind
        }

        val askLine = reminder.response?.let { resp ->
            @Suppress("UNCHECKED_CAST")
            val h = registry.get(resp.kind) as? ResponseHandler<Any>
            val base = if (h != null) {
                val parsed = h.parse(resp.config, resp.configVersion)
                if (parsed is ParseResult.Ok) h.describe(parsed.value, ctx) else resp.kind
            } else resp.kind
            val parts = mutableListOf(base)
            resp.renotifyEvery?.let { parts += "remind every ${com.kmab.upstream.engine.time.LocalSchedule.fmtDuration(it.toMinutes())}" }
            resp.timeout?.let { parts += "missed after ${com.kmab.upstream.engine.time.LocalSchedule.fmtDuration(it.toMinutes())}" }
            parts.joinToString(" · ")
        }

        return ReminderDescription(
            whenLines = reminder.triggers.map(::describeEntry),
            onlyIfLines = reminder.constraints.map(::describeEntry),
            thenLines = reminder.actions.map(::describeEntry),
            askLine = askLine,
        )
    }

    private fun sourceName(id: String): String = sources[id]?.name ?: id

    private fun ctxFor(rem: Reminder, at: Instant = engineNow): FiringContext = FiringContext(
        now = at,
        zone = clock.zone,
        reminder = rem,
        occurrences = occurrences.filter { it.reminderId == rem.id },
        reading = { s, g -> readings[s to g] },
        sourceName = ::sourceName,
    )

    private fun updateCursor(reminderId: String, tk: String, at: Instant) {
        cursors[reminderId to tk] = at
        dirtyCursors[reminderId to tk] = TriggerCursor(reminderId, tk, at)
    }

    private fun closeOccurrence(index: Int, why: String): Occurrence {
        val occ = occurrences[index]
        val closed = occ.copy(
            status = OccurrenceStatus.SUPPRESSED,
            note = "closed: $why",
            deliverAt = null,
        )
        occurrences[index] = closed
        dirtyOccurrences[closed.id] = closed
        return closed
    }

    private fun fire(
        rem: Reminder,
        ti: Int,
        scheduledFor: Instant,
        firedAt: Instant,
        effects: MutableList<Effect>,
    ) {
        val tk = triggerKey(rem.triggers[ti])
        updateCursor(rem.id, tk, scheduledFor)
        val occ = Occurrence(
            id = Ulid.next(firedAt.toEpochMilli()),
            reminderId = rem.id,
            reminderTitle = rem.title,
            triggerKey = tk,
            triggerIndex = ti,
            scheduledFor = scheduledFor,
            firedAt = firedAt,
            status = OccurrenceStatus.DEFERRED,
        )
        occurrences += occ
        dirtyOccurrences[occ.id] = occ
        evaluate(occurrences.lastIndex, rem, firedAt, effects)
    }

    private fun recheck(occ: Occurrence, rem: Reminder, effects: MutableList<Effect>) {
        val idx = indexOfOccurrence(occ.id)
        if (idx < 0) return
        val trig = rem.triggers.getOrNull(occ.triggerIndex)
        if (trig == null) {
            closeOccurrence(idx, "trigger removed")
            return
        }
        @Suppress("UNCHECKED_CAST")
        val h = registry.get(trig.kind) as? TriggerHandler<Any>
        val cfg = (h?.parse(trig.config, trig.configVersion) as? ParseResult.Ok)?.value
        if (h != null && cfg != null && h.holds(cfg, ctxFor(rem)) == false) {
            val suppressed = occ.copy(
                status = OccurrenceStatus.SUPPRESSED,
                note = "stale: condition no longer holds",
                deliverAt = null,
            )
            occurrences[idx] = suppressed
            dirtyOccurrences[suppressed.id] = suppressed
            return
        }
        evaluate(idx, rem, engineNow, effects)
    }

    private fun evaluate(
        occIndex: Int,
        rem: Reminder,
        at: Instant,
        effects: MutableList<Effect>,
    ) {
        val ctx = ctxFor(rem, at)
        val descCtx = DescribeContext(zone = clock.zone, sourceName = ::sourceName)
        for (c in rem.constraints) {
            @Suppress("UNCHECKED_CAST")
            val h = registry.get(c.kind) as? ConstraintHandler<Any> ?: continue
            val cfg = (h.parse(c.config, c.configVersion) as? ParseResult.Ok)?.value ?: continue
            when (val verdict = h.check(cfg, ctx)) {
                is Verdict.Allow -> Unit
                is Verdict.DeferUntil -> {
                    val minDefer = at.plus(Duration.ofMinutes(1))
                    val nextTime = if (verdict.at.isBefore(minDefer)) minDefer else verdict.at
                    val deferred = occurrences[occIndex].copy(
                        status = OccurrenceStatus.DEFERRED,
                        deliverAt = nextTime,
                    )
                    occurrences[occIndex] = deferred
                    dirtyOccurrences[deferred.id] = deferred
                    return
                }
                is Verdict.Suppress -> {
                    val label = h.describe(cfg, descCtx)
                    val suppressed = occurrences[occIndex].copy(
                        status = OccurrenceStatus.SUPPRESSED,
                        note = "$label: ${verdict.note}",
                        deliverAt = null,
                    )
                    occurrences[occIndex] = suppressed
                    dirtyOccurrences[suppressed.id] = suppressed
                    return
                }
            }
        }
        deliver(occIndex, rem, at, effects)
    }

    private fun deliver(
        occIndex: Int,
        rem: Reminder,
        at: Instant,
        effects: MutableList<Effect>,
    ) {
        var occ = occurrences[occIndex].copy(
            deliveredAt = at,
            deliverAt = null,
            lastNotifiedAt = at,
        )
        occurrences[occIndex] = occ

        if (rem.response == null) {
            occ = occ.copy(status = OccurrenceStatus.INFO)
            occurrences[occIndex] = occ
            dirtyOccurrences[occ.id] = occ
            notify(occ, rem, NotificationShape.DELIVER, effects)
            return
        }

        val trig = rem.triggers.getOrNull(occ.triggerIndex)
        @Suppress("UNCHECKED_CAST")
        val th = trig?.let { registry.get(it.kind) as? TriggerHandler<Any> }
        val tCfg = trig?.let { (th?.parse(it.config, it.configVersion) as? ParseResult.Ok)?.value }
        val durationMin = if (th != null && tCfg != null) th.durationMinutes(tCfg) else 0L

        if (durationMin > 0L) {
            occ = occ.copy(
                status = OccurrenceStatus.ACTIVE,
                endsAt = at.plus(Duration.ofMinutes(durationMin)),
            )
            occurrences[occIndex] = occ
            dirtyOccurrences[occ.id] = occ
            notify(occ, rem, NotificationShape.DELIVER, effects)
        } else {
            occ = occ.copy(
                status = OccurrenceStatus.PENDING,
                askedAt = at,
            )
            occurrences[occIndex] = occ
            dirtyOccurrences[occ.id] = occ
            notify(occ, rem, NotificationShape.DELIVER, effects)
        }
    }

    private fun ask(
        occIndex: Int,
        rem: Reminder,
        withNotification: Boolean,
        effects: MutableList<Effect>,
    ) {
        val occ = occurrences[occIndex].copy(
            status = OccurrenceStatus.PENDING,
            askedAt = engineNow,
            lastNotifiedAt = engineNow,
        )
        occurrences[occIndex] = occ
        dirtyOccurrences[occ.id] = occ
        if (withNotification) {
            notify(occ, rem, NotificationShape.ASK, effects)
        }
    }

    private fun notify(
        occ: Occurrence,
        rem: Reminder,
        shape: NotificationShape,
        effects: MutableList<Effect>,
    ) {
        for (a in rem.actions) {
            @Suppress("UNCHECKED_CAST")
            val h = registry.get(a.kind) as? ActionHandler<Any> ?: continue
            val cfg = (h.parse(a.config, a.configVersion) as? ParseResult.Ok)?.value ?: continue
            val baseAction = h.perform(cfg, occ, rem)
            val action = when (shape) {
                NotificationShape.DELIVER -> baseAction
                NotificationShape.ASK -> baseAction.copy(body = "Time is up — did you do it?")
                NotificationShape.RENOTIFY -> baseAction.copy(body = "Still waiting for your answer")
            }
            when (shape) {
                NotificationShape.DELIVER -> effects += Effect.Post(occ, rem, shape, action)
                NotificationShape.ASK, NotificationShape.RENOTIFY ->
                    effects += Effect.Update(occ, rem, alertAgain = true, action = action)
            }
        }
    }

    private fun nextEvents(): List<EngineEvent> {
        val events = mutableListOf<EngineEvent>()
        for (rem in reminders.values) {
            if (rem.brokenReason != null) continue
            val mine = occurrences.filter { it.reminderId == rem.id }
            val timeout = rem.response?.timeout
            for (o in mine) {
                if (o.status == OccurrenceStatus.ACTIVE && o.endsAt != null) {
                    events += EngineEvent(o.endsAt, o.endsAt, EventType.ASK, rem, occurrence = o)
                }
                if (o.status == OccurrenceStatus.PENDING && o.askedAt != null && timeout != null) {
                    val t = o.askedAt.plus(timeout)
                    events += EngineEvent(t, t, EventType.TIMEOUT, rem, occurrence = o)
                }
            }

            if (!rem.enabled) continue
            val ctx = ctxFor(rem, engineNow)
            rem.triggers.forEachIndexed { ti, trig ->
                @Suppress("UNCHECKED_CAST")
                val h = registry.get(trig.kind) as? TriggerHandler<Any> ?: return@forEachIndexed
                val cfg = (h.parse(trig.config, trig.configVersion) as? ParseResult.Ok)?.value ?: return@forEachIndexed
                val after = cursors[rem.id to triggerKey(trig)] ?: engineNow
                val nextFire = h.nextFireAfter(cfg, after, ctx)
                if (nextFire != null) {
                    events += EngineEvent(nextFire, nextFire, EventType.FIRE, rem, triggerIndex = ti)
                }
            }

            for (o in mine) {
                if (o.status == OccurrenceStatus.DEFERRED && o.deliverAt != null) {
                    events += EngineEvent(o.deliverAt, o.deliverAt, EventType.RECHECK, rem, occurrence = o)
                }
            }

            val newestPending = mine.lastOrNull { it.status == OccurrenceStatus.PENDING }
            val renotifyEvery = rem.response?.renotifyEvery
            if (newestPending != null && renotifyEvery != null) {
                val base = newestPending.lastNotifiedAt ?: newestPending.askedAt ?: newestPending.firedAt
                val t = base.plus(renotifyEvery)
                events += EngineEvent(t, t, EventType.RENOTIFY, rem, occurrence = newestPending)
            }
        }
        return events
    }

    private fun indexOfOccurrence(id: String): Int = occurrences.indexOfFirst { it.id == id }

    private fun flushPersist(): List<Effect> {
        if (dirtyOccurrences.isEmpty() && dirtyCursors.isEmpty()) return emptyList()
        val persist = Effect.Persist(
            occurrences = dirtyOccurrences.values.toList(),
            cursors = dirtyCursors.values.toList(),
        )
        dirtyOccurrences.clear()
        dirtyCursors.clear()
        return listOf(persist)
    }

    private enum class EventType(val priority: Int) {
        TIMEOUT(0),
        ASK(1),
        RECHECK(2),
        FIRE(3),
        RENOTIFY(4),
    }

    private data class EngineEvent(
        val scheduledTime: Instant,
        val effectiveTime: Instant,
        val type: EventType,
        val reminder: Reminder,
        val triggerIndex: Int = -1,
        val occurrence: Occurrence? = null,
    )

    companion object {
        private val LATE_WAKE_CUTOFF = Duration.ofHours(6)
        private val canonicalJson = Json { encodeDefaults = true }

        fun triggerKey(entry: SlotEntry): String = canonicalJson.encodeToString(entry)
    }
}
