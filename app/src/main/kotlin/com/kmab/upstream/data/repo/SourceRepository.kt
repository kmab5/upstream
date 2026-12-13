package com.kmab.upstream.data.repo

import com.kmab.upstream.data.db.SignalReadingDao
import com.kmab.upstream.data.db.SourceDao
import com.kmab.upstream.data.db.toEntity
import com.kmab.upstream.data.db.toModel
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SourceRepository(
    private val sourceDao: SourceDao,
    private val readingDao: SignalReadingDao,
) {
    fun observeSources(): Flow<List<Source>> =
        sourceDao.observeAll().map { list -> list.map { it.toModel() } }

    fun observeReadings(): Flow<List<SignalReading>> =
        readingDao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun allSources(): List<Source> = sourceDao.getAll().map { it.toModel() }

    suspend fun allReadings(): List<SignalReading> = readingDao.getAll().map { it.toModel() }

    suspend fun upsertSource(source: Source) {
        sourceDao.upsert(source.toEntity())
    }

    suspend fun upsertSources(sources: List<Source>) {
        sourceDao.upsertAll(sources.map { it.toEntity() })
    }

    suspend fun upsertReadings(readings: List<SignalReading>) {
        readingDao.upsertAll(readings.map { it.toEntity() })
    }
}
