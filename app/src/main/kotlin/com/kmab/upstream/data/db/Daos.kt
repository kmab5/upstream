package com.kmab.upstream.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder WHERE isTemplate = 0 ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminder WHERE isTemplate = 1 ORDER BY title ASC")
    fun observeTemplates(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminder WHERE isTemplate = 0")
    suspend fun getAll(): List<ReminderEntity>

    @Query("SELECT * FROM reminder WHERE id = :id")
    suspend fun getById(id: String): ReminderEntity?

    @Query("SELECT COUNT(*) FROM reminder WHERE isTemplate = 0")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ReminderEntity>)

    @Query("DELETE FROM reminder WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM reminder")
    suspend fun deleteAll()
}

@Dao
interface OccurrenceDao {
    @Query("SELECT * FROM occurrence ORDER BY scheduledFor DESC")
    fun observeAll(): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrence WHERE scheduledFor >= :dayStartMs AND scheduledFor < :dayEndMs ORDER BY scheduledFor ASC")
    fun observeDay(dayStartMs: Long, dayEndMs: Long): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrence WHERE status IN ('DEFERRED', 'ACTIVE', 'PENDING') OR (scheduledFor >= :dayStartMs AND scheduledFor < :dayEndMs) ORDER BY scheduledFor ASC")
    fun observeOpenAndDay(dayStartMs: Long, dayEndMs: Long): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrence")
    suspend fun getAll(): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrence WHERE status IN ('DEFERRED', 'ACTIVE', 'PENDING')")
    suspend fun getOpen(): List<OccurrenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<OccurrenceEntity>)

    @Query("DELETE FROM occurrence")
    suspend fun deleteAll()
}

@Dao
interface TriggerCursorDao {
    @Query("SELECT * FROM trigger_cursor")
    suspend fun getAll(): List<TriggerCursorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TriggerCursorEntity>)

    @Query("DELETE FROM trigger_cursor WHERE reminderId = :reminderId")
    suspend fun deleteForReminder(reminderId: String)

    @Query("DELETE FROM trigger_cursor")
    suspend fun deleteAll()
}

@Dao
interface SourceDao {
    @Query("SELECT * FROM source ORDER BY name ASC")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM source")
    suspend fun getAll(): List<SourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SourceEntity>)

    @Query("DELETE FROM source WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM source")
    suspend fun deleteAll()
}

@Dao
interface SignalReadingDao {
    @Query("SELECT * FROM signal_reading")
    fun observeAll(): Flow<List<SignalReadingEntity>>

    @Query("SELECT * FROM signal_reading")
    suspend fun getAll(): List<SignalReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<SignalReadingEntity>)

    @Query("DELETE FROM signal_reading")
    suspend fun deleteAll()
}
