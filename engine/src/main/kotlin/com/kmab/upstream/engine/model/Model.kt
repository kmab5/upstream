package com.kmab.upstream.engine.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant

object InstantEpochMillisSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("InstantEpochMillis", PrimitiveKind.LONG)

    override fun serialize(encoder: Encoder, value: Instant) {
        encoder.encodeLong(value.toEpochMilli())
    }

    override fun deserialize(decoder: Decoder): Instant =
        Instant.ofEpochMilli(decoder.decodeLong())
}

object MinutesDurationSerializer : KSerializer<Duration> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("DurationMinutes", PrimitiveKind.LONG)

    override fun serialize(encoder: Encoder, value: Duration) {
        encoder.encodeLong(value.toMinutes())
    }

    override fun deserialize(decoder: Decoder): Duration =
        Duration.ofMinutes(decoder.decodeLong())
}

@Serializable
enum class Slot {
    TRIGGER,
    CONSTRAINT,
    ACTION,
    RESPONSE,
}

@Serializable
enum class ReminderColor {
    ROSE,
    SAND,
    SUN,
    LIME,
    MINT,
    TEAL,
    SKY,
    INDIGO,
    IRIS,
    ORCHID;

    companion object {
        fun defaultForIcon(icon: String): ReminderColor = when (icon) {
            "pill", "medication", "favorite", "dentistry", "visibility" -> ROSE
            "battery_charging_full", "home", "cleaning_services", "local_laundry_service", "delete", "shopping_cart", "payments", "pets" -> SAND
            "local_cafe", "restaurant", "cake" -> SUN
            "fitness_center", "directions_run" -> LIME
            "potted_plant", "self_improvement", "spa" -> MINT
            "code", "language", "dns" -> TEAL
            "water_drop", "flight", "computer" -> SKY
            "smart_toy", "bolt", "notifications" -> INDIGO
            "work", "school", "menu_book", "call", "mail" -> IRIS
            "bedtime", "alarm", "event", "music_note", "checkroom", "star" -> ORCHID
            else -> SKY
        }
    }
}

@Serializable
data class SlotEntry(
    val kind: String,
    val config: JsonObject = JsonObject(emptyMap()),
    val configVersion: Int = 1,
)

@Serializable
data class ResponseSpec(
    val kind: String,
    val config: JsonObject = JsonObject(emptyMap()),
    val configVersion: Int = 1,
    @Serializable(with = MinutesDurationSerializer::class)
    val renotifyEvery: Duration? = null,
    @Serializable(with = MinutesDurationSerializer::class)
    val timeout: Duration? = null,
)

@Serializable
data class Reminder(
    val id: String,
    val title: String,
    val notes: String? = null,
    val icon: String = "notifications",
    val color: ReminderColor = ReminderColor.defaultForIcon(icon),
    val category: String? = null,
    val enabled: Boolean = true,
    val isTemplate: Boolean = false,
    val triggers: List<SlotEntry>,
    val constraints: List<SlotEntry> = emptyList(),
    val actions: List<SlotEntry> = listOf(SlotEntry(kind = "core.notify")),
    val response: ResponseSpec? = null,
    val brokenReason: String? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val createdAt: Instant = Instant.EPOCH,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val updatedAt: Instant = createdAt,
)

@Serializable
enum class OccurrenceStatus {
    DEFERRED,
    ACTIVE,
    PENDING,
    ANSWERED,
    SKIPPED,
    MISSED,
    INFO,
    SUPPRESSED;

    val isOpen: Boolean
        get() = this == DEFERRED || this == ACTIVE || this == PENDING
}

@Serializable
data class OccurrenceEdit(
    @Serializable(with = InstantEpochMillisSerializer::class)
    val at: Instant,
    val previousStatus: OccurrenceStatus,
    val previousAnswer: JsonElement? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val previousAnsweredAt: Instant? = null,
)

@Serializable
data class Occurrence(
    val id: String,
    val reminderId: String,
    val reminderTitle: String,
    val triggerKey: String,
    val triggerIndex: Int = 0,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val scheduledFor: Instant,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val firedAt: Instant,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val deliveredAt: Instant? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val endsAt: Instant? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val askedAt: Instant? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val deliverAt: Instant? = null,
    val status: OccurrenceStatus,
    val answer: JsonElement? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val answeredAt: Instant? = null,
    val note: String? = null,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val lastNotifiedAt: Instant? = null,
    val edits: List<OccurrenceEdit> = emptyList(),
)

@Serializable
enum class SignalType {
    VALUE,
    TIME,
}

@Serializable
data class SignalSpec(
    val key: String,
    val type: SignalType,
    val unit: String? = null,
    val description: String = "",
)

@Serializable
data class Source(
    val id: String,
    val pluginId: String,
    val name: String,
    val config: JsonObject = JsonObject(emptyMap()),
    val enabled: Boolean = true,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val lastRefreshAt: Instant? = null,
    val lastError: String? = null,
)

@Serializable
sealed interface SignalValue {
    @Serializable
    data class Numeric(val value: Double) : SignalValue

    @Serializable
    data class Timestamp(
        @Serializable(with = InstantEpochMillisSerializer::class)
        val value: Instant,
    ) : SignalValue
}

@Serializable
data class SignalReading(
    val sourceId: String,
    val signal: String,
    val value: SignalValue,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val observedAt: Instant,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val changedAt: Instant,
)

sealed interface Verdict {
    data object Allow : Verdict
    data class DeferUntil(val at: Instant) : Verdict
    data class Suppress(val note: String) : Verdict
}

@Serializable
enum class NotificationShape {
    DELIVER,
    ASK,
    RENOTIFY,
}

data class NotificationActionData(
    val style: String = "notification",
    val priority: String = "normal",
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    val title: String,
    val body: String,
)

sealed interface Effect {
    data class Post(
        val occurrence: Occurrence,
        val reminder: Reminder,
        val shape: NotificationShape,
        val action: NotificationActionData,
    ) : Effect

    data class Update(
        val occurrence: Occurrence,
        val reminder: Reminder,
        val alertAgain: Boolean,
        val action: NotificationActionData,
    ) : Effect

    data class Cancel(val occurrenceId: String) : Effect

    data class Persist(
        val occurrences: List<Occurrence>,
        val cursors: List<TriggerCursor>,
    ) : Effect

    data class MarkBroken(
        val reminderId: String,
        val reason: String?,
    ) : Effect
}

@Serializable
data class TriggerCursor(
    val reminderId: String,
    val triggerKey: String,
    @Serializable(with = InstantEpochMillisSerializer::class)
    val lastProcessedAt: Instant,
)

data class EngineState(
    val reminders: List<Reminder> = emptyList(),
    val occurrences: List<Occurrence> = emptyList(),
    val cursors: List<TriggerCursor> = emptyList(),
    val sources: List<Source> = emptyList(),
    val readings: List<SignalReading> = emptyList(),
)

data class ReminderDescription(
    val whenLines: List<String>,
    val onlyIfLines: List<String>,
    val thenLines: List<String>,
    val askLine: String?,
)

object Ulid {
    private const val ENCODING = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val random = SecureRandom()

    fun next(timestampMs: Long = System.currentTimeMillis()): String {
        val chars = CharArray(26)
        var time = timestampMs
        for (i in 9 downTo 0) {
            chars[i] = ENCODING[(time and 31L).toInt()]
            time = time ushr 5
        }
        val randBytes = ByteArray(10)
        random.nextBytes(randBytes)
        var bitBuf = 0
        var bits = 0
        var outIdx = 10
        for (b in randBytes) {
            bitBuf = (bitBuf shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5 && outIdx < 26) {
                bits -= 5
                chars[outIdx++] = ENCODING[(bitBuf ushr bits) and 31]
            }
        }
        while (outIdx < 26) {
            chars[outIdx++] = ENCODING[0]
        }
        return String(chars)
    }
}
