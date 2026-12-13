package com.kmab.upstream.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ReminderEntity::class,
        OccurrenceEntity::class,
        TriggerCursorEntity::class,
        SourceEntity::class,
        SignalReadingEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class UpstreamDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun occurrenceDao(): OccurrenceDao
    abstract fun triggerCursorDao(): TriggerCursorDao
    abstract fun sourceDao(): SourceDao
    abstract fun signalReadingDao(): SignalReadingDao
}
