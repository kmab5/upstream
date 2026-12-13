package com.kmab.upstream.data.repo

import com.kmab.upstream.data.db.OccurrenceDao
import com.kmab.upstream.data.db.TriggerCursorDao
import com.kmab.upstream.data.db.toEntity
import com.kmab.upstream.data.db.toModel
import com.kmab.upstream.engine.model.Effect
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.TriggerCursor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

class OccurrenceRepository(
    private val occurrenceDao: OccurrenceDao,
    private val cursorDao: TriggerCursorDao,
) {
    fun observeAll(): Flow<List<Occurrence>> =
        occurrenceDao.observeAll().map { list -> list.map { it.toModel() } }

    fun observeDay(day: LocalDate, zone: ZoneId): Flow<List<Occurrence>> {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return occurrenceDao.observeDay(start, end).map { list -> list.map { it.toModel() } }
    }

    fun observeOpenAndDay(day: LocalDate, zone: ZoneId): Flow<List<Occurrence>> {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return occurrenceDao.observeOpenAndDay(start, end).map { list -> list.map { it.toModel() } }
    }

    suspend fun allOccurrences(): List<Occurrence> = occurrenceDao.getAll().map { it.toModel() }

    suspend fun openOccurrences(): List<Occurrence> = occurrenceDao.getOpen().map { it.toModel() }

    suspend fun allCursors(): List<TriggerCursor> = cursorDao.getAll().map { it.toModel() }

    suspend fun upsertAll(occurrences: List<Occurrence>, cursors: List<TriggerCursor>) {
        if (occurrences.isNotEmpty()) occurrenceDao.upsertAll(occurrences.map { it.toEntity() })
        if (cursors.isNotEmpty()) cursorDao.upsertAll(cursors.map { it.toEntity() })
    }

    suspend fun applyPersist(effect: Effect.Persist) {
        upsertAll(effect.occurrences, effect.cursors)
    }
}
