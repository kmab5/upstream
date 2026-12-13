package com.kmab.upstream.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "reminder")
data class ReminderEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String?,
    val icon: String,
    val color: String,
    val category: String?,
    val enabled: Boolean,
    val isTemplate: Boolean,
    val triggersJson: String,
    val constraintsJson: String,
    val actionsJson: String,
    val responseJson: String?,
    val brokenReason: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "occurrence",
    indices = [
        Index(value = ["reminderId"]),
        Index(value = ["status"]),
        Index(value = ["scheduledFor"]),
        Index(value = ["reminderId", "scheduledFor"]),
    ],
)
data class OccurrenceEntity(
    @PrimaryKey val id: String,
    val reminderId: String,
    val reminderTitle: String,
    val triggerKey: String,
    val triggerIndex: Int,
    val scheduledFor: Long,
    val firedAt: Long,
    val deliveredAt: Long?,
    val endsAt: Long?,
    val askedAt: Long?,
    val deliverAt: Long?,
    val status: String,
    val answerJson: String?,
    val answeredAt: Long?,
    val note: String?,
    val lastNotifiedAt: Long?,
    val editsJson: String,
)

@Entity(
    tableName = "trigger_cursor",
    primaryKeys = ["reminderId", "triggerKey"],
)
data class TriggerCursorEntity(
    val reminderId: String,
    val triggerKey: String,
    val lastProcessedAt: Long,
)

@Entity(tableName = "source")
data class SourceEntity(
    @PrimaryKey val id: String,
    val pluginId: String,
    val name: String,
    val configJson: String,
    val enabled: Boolean,
    val lastRefreshAt: Long?,
    val lastError: String?,
)

@Entity(
    tableName = "signal_reading",
    primaryKeys = ["sourceId", "signal"],
)
data class SignalReadingEntity(
    val sourceId: String,
    val signal: String,
    val valueNum: Double?,
    val valueTime: Long?,
    val observedAt: Long,
    val changedAt: Long,
)
