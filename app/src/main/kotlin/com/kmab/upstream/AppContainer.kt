package com.kmab.upstream

import android.content.Context
import android.os.UserManager
import android.text.format.DateFormat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.prefs.InMemorySecretStore
import com.kmab.upstream.data.prefs.SecretStore
import com.kmab.upstream.data.prefs.SettingsStore
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.data.repo.OccurrenceRepository
import com.kmab.upstream.data.repo.ReminderRepository
import com.kmab.upstream.data.repo.SourceRepository
import com.kmab.upstream.debug.DebugHooks
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.model.Ulid
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.runtime.AndroidWakeScheduler
import com.kmab.upstream.runtime.EngineRunner
import com.kmab.upstream.runtime.WakeReason
import com.kmab.upstream.runtime.notify.AndroidEffectNotifier
import com.kmab.upstream.runtime.notify.NotificationFactory
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val db: UpstreamDatabase = Room.databaseBuilder(
        appContext,
        UpstreamDatabase::class.java,
        "upstream.db",
    ).build()

    val registry: Registry = coreRegistry()
    val clock: Clock = DebugHooks.clock
    val clockTick: StateFlow<Int> = DebugHooks.clockTick

    val reminderRepo = ReminderRepository(db.reminderDao())
    val occurrenceRepo = OccurrenceRepository(db.occurrenceDao(), db.triggerCursorDao())
    val sourceRepo = SourceRepository(db.sourceDao(), db.signalReadingDao())
    val stateStore = EngineStateStore(reminderRepo, occurrenceRepo, sourceRepo)
    val settingsStore = SettingsStore(appContext)
    val secretStore: SecretStore = InMemorySecretStore()

    val wakeScheduler = AndroidWakeScheduler(appContext)
    val notificationFactory = NotificationFactory(
        context = appContext,
        registry = registry,
        use24Hour = DateFormat.is24HourFormat(appContext),
    )
    val notifier = AndroidEffectNotifier(appContext, notificationFactory)

    val engineRunner: EngineRunner = EngineRunner(
        stateStore = stateStore,
        occurrenceRepo = occurrenceRepo,
        registry = registry,
        clock = clock,
        wakeScheduler = wakeScheduler,
        notifier = notifier,
        wakeLogStore = settingsStore,
        isUserUnlocked = {
            appContext.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
        },
        use24Hour = { DateFormat.is24HourFormat(appContext) },
        onStateChanged = { DebugHooks.bumpTick() },
    )

    suspend fun createReminderFromTemplate(
        template: Reminder,
        delayMinutes: Long? = null,
    ): ParseResult<Reminder> {
        val now = clock.now()
        val id = Ulid.next(now.toEpochMilli())
        val triggers = if (delayMinutes != null) {
            val fireAt = now.plus(Duration.ofMinutes(delayMinutes.coerceAtLeast(1L)))
            val durationMin = if (template.id == "tpl-workout") 2L else null
            listOf(
                SlotEntry(
                    kind = "core.once",
                    config = buildJsonObject {
                        put("at", fireAt.toEpochMilli())
                        if (durationMin != null) put("duration", durationMin)
                    },
                )
            )
        } else if (template.id == "tpl-once") {
            val fireAt = now.plus(Duration.ofHours(1))
            listOf(
                SlotEntry(
                    kind = "core.once",
                    config = buildJsonObject { put("at", fireAt.toEpochMilli()) },
                )
            )
        } else {
            template.triggers
        }

        val reminder = template.copy(
            id = id,
            isTemplate = false,
            enabled = true,
            triggers = triggers,
            brokenReason = null,
            createdAt = now,
            updatedAt = now,
        )

        val engine = Engine(registry, clock)
        engine.load(stateStore.loadEngineState(), now)
        return when (val res = engine.upsertReminder(reminder, now)) {
            is ParseResult.Ok -> {
                reminderRepo.upsert(reminder)
                stateStore.applyEffects(res.value, now)
                engineRunner.runNow(WakeReason.REMINDER_CHANGED)
                ParseResult.Ok(reminder)
            }
            is ParseResult.Error -> res
        }
    }

    suspend fun advanceByMinutes(minutes: Long) {
        DebugHooks.advanceByMinutes(minutes, engineRunner)
    }

    suspend fun advanceToNextEvent() {
        DebugHooks.advanceToNextEvent(engineRunner, stateStore, registry)
    }

    suspend fun resetSeededDay() {
        DebugHooks.resetSeededDay(db, stateStore, registry, engineRunner)
    }

    suspend fun switchDebugClockLive(live: Boolean) {
        DebugHooks.setSimulated(!live, db, stateStore, registry, engineRunner)
    }
}

inline fun <reified VM : ViewModel> viewModelFactory(
    crossinline create: () -> VM,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
}
