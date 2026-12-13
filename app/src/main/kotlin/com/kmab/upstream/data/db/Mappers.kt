package com.kmab.upstream.data.db

import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceEdit
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SignalReading
import com.kmab.upstream.engine.model.SignalValue
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Source
import com.kmab.upstream.engine.model.TriggerCursor
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.Instant

internal object DbJson {
    val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
}

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    title = title,
    notes = notes,
    icon = icon,
    color = color.name,
    category = category,
    enabled = enabled,
    isTemplate = isTemplate,
    triggersJson = DbJson.json.encodeToString(triggers),
    constraintsJson = DbJson.json.encodeToString(constraints),
    actionsJson = DbJson.json.encodeToString(actions),
    responseJson = response?.let { DbJson.json.encodeToString(it) },
    brokenReason = brokenReason,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

fun ReminderEntity.toModel(): Reminder = Reminder(
    id = id,
    title = title,
    notes = notes,
    icon = icon,
    color = runCatching { ReminderColor.valueOf(color) }.getOrElse { ReminderColor.defaultForIcon(icon) },
    category = category,
    enabled = enabled,
    isTemplate = isTemplate,
    triggers = DbJson.json.decodeFromString<List<SlotEntry>>(triggersJson),
    constraints = DbJson.json.decodeFromString<List<SlotEntry>>(constraintsJson),
    actions = DbJson.json.decodeFromString<List<SlotEntry>>(actionsJson),
    response = responseJson?.let { DbJson.json.decodeFromString<ResponseSpec>(it) },
    brokenReason = brokenReason,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

fun Occurrence.toEntity(): OccurrenceEntity = OccurrenceEntity(
    id = id,
    reminderId = reminderId,
    reminderTitle = reminderTitle,
    triggerKey = triggerKey,
    triggerIndex = triggerIndex,
    scheduledFor = scheduledFor.toEpochMilli(),
    firedAt = firedAt.toEpochMilli(),
    deliveredAt = deliveredAt?.toEpochMilli(),
    endsAt = endsAt?.toEpochMilli(),
    askedAt = askedAt?.toEpochMilli(),
    deliverAt = deliverAt?.toEpochMilli(),
    status = status.name,
    answerJson = answer?.let { DbJson.json.encodeToString(it) },
    answeredAt = answeredAt?.toEpochMilli(),
    note = note,
    lastNotifiedAt = lastNotifiedAt?.toEpochMilli(),
    editsJson = DbJson.json.encodeToString(edits),
)

fun OccurrenceEntity.toModel(): Occurrence = Occurrence(
    id = id,
    reminderId = reminderId,
    reminderTitle = reminderTitle,
    triggerKey = triggerKey,
    triggerIndex = triggerIndex,
    scheduledFor = Instant.ofEpochMilli(scheduledFor),
    firedAt = Instant.ofEpochMilli(firedAt),
    deliveredAt = deliveredAt?.let(Instant::ofEpochMilli),
    endsAt = endsAt?.let(Instant::ofEpochMilli),
    askedAt = askedAt?.let(Instant::ofEpochMilli),
    deliverAt = deliverAt?.let(Instant::ofEpochMilli),
    status = OccurrenceStatus.valueOf(status),
    answer = answerJson?.let { DbJson.json.decodeFromString<JsonElement>(it) },
    answeredAt = answeredAt?.let(Instant::ofEpochMilli),
    note = note,
    lastNotifiedAt = lastNotifiedAt?.let(Instant::ofEpochMilli),
    edits = DbJson.json.decodeFromString<List<OccurrenceEdit>>(editsJson),
)

fun TriggerCursor.toEntity(): TriggerCursorEntity = TriggerCursorEntity(
    reminderId = reminderId,
    triggerKey = triggerKey,
    lastProcessedAt = lastProcessedAt.toEpochMilli(),
)

fun TriggerCursorEntity.toModel(): TriggerCursor = TriggerCursor(
    reminderId = reminderId,
    triggerKey = triggerKey,
    lastProcessedAt = Instant.ofEpochMilli(lastProcessedAt),
)

fun Source.toEntity(): SourceEntity = SourceEntity(
    id = id,
    pluginId = pluginId,
    name = name,
    configJson = DbJson.json.encodeToString(config),
    enabled = enabled,
    lastRefreshAt = lastRefreshAt?.toEpochMilli(),
    lastError = lastError,
)

fun SourceEntity.toModel(): Source = Source(
    id = id,
    pluginId = pluginId,
    name = name,
    config = DbJson.json.decodeFromString<JsonObject>(configJson),
    enabled = enabled,
    lastRefreshAt = lastRefreshAt?.let(Instant::ofEpochMilli),
    lastError = lastError,
)

fun SignalReading.toEntity(): SignalReadingEntity = SignalReadingEntity(
    sourceId = sourceId,
    signal = signal,
    valueNum = (value as? SignalValue.Numeric)?.value,
    valueTime = (value as? SignalValue.Timestamp)?.value?.toEpochMilli(),
    observedAt = observedAt.toEpochMilli(),
    changedAt = changedAt.toEpochMilli(),
)

fun SignalReadingEntity.toModel(): SignalReading {
    val signalValue = when {
        valueNum != null -> SignalValue.Numeric(valueNum)
        valueTime != null -> SignalValue.Timestamp(Instant.ofEpochMilli(valueTime))
        else -> SignalValue.Numeric(0.0)
    }
    return SignalReading(
        sourceId = sourceId,
        signal = signal,
        value = signalValue,
        observedAt = Instant.ofEpochMilli(observedAt),
        changedAt = Instant.ofEpochMilli(changedAt),
    )
}
