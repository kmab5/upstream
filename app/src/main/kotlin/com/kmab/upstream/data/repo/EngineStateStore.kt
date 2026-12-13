package com.kmab.upstream.data.repo

import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.EngineState
import java.time.Instant

class EngineStateStore(
    private val reminders: ReminderRepository,
    private val occurrences: OccurrenceRepository,
    private val sources: SourceRepository,
) {
    suspend fun loadEngineState(): EngineState = EngineState(
        reminders = reminders.getAll(),
        occurrences = occurrences.allOccurrences(),
        cursors = occurrences.allCursors(),
        sources = sources.allSources(),
        readings = sources.allReadings(),
    )

    suspend fun applyEffects(effects: List<Effect>, now: Instant) {
        for (effect in effects) {
            when (effect) {
                is Effect.Persist -> occurrences.applyPersist(effect)
                is Effect.MarkBroken -> {
                    val existing = reminders.get(effect.reminderId)
                    if (existing != null && existing.brokenReason != effect.reason) {
                        reminders.upsert(existing.copy(brokenReason = effect.reason, updatedAt = now))
                    }
                }
                is Effect.Post, is Effect.Update, is Effect.Cancel -> Unit // Handled by notification/widget layer in M2/M7
            }
        }
    }
}
