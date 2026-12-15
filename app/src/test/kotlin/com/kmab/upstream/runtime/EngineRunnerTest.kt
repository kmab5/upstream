package com.kmab.upstream.runtime

import androidx.room.Room
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.db.toEntity
import com.kmab.upstream.data.prefs.LastWakeInfo
import com.kmab.upstream.data.prefs.WakeLogStore
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.data.repo.OccurrenceRepository
import com.kmab.upstream.data.repo.ReminderRepository
import com.kmab.upstream.data.repo.SourceRepository
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.engine.time.FakeClock
import com.kmab.upstream.runtime.notify.EffectNotifier
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.Executor

private class FakeAlarmScheduler : AlarmScheduler {
    var exact: Boolean = true
    val scheduled = mutableListOf<Instant?>()

    override fun canScheduleExact(): Boolean = exact

    override fun schedule(at: Instant?): WakeScheduleResult {
        scheduled += at
        return WakeScheduleResult(scheduledAt = at, exactUsed = exact)
    }
}

private class FakeNotifier : EffectNotifier {
    data class Posted(val occurrenceId: String, val alertAgain: Boolean, val pendingCount: Int)
    data class Confirmation(val occurrenceId: String, val title: String, val text: String)

    val posted = mutableListOf<Posted>()
    val cancelled = mutableListOf<String>()
    val confirmations = mutableListOf<Confirmation>()

    override fun postOrUpdate(
        occurrence: Occurrence,
        reminder: Reminder,
        action: NotificationActionData,
        alertAgain: Boolean,
        todayMeasurableTotal: Double,
        pendingCountForReminder: Int,
        now: Instant,
    ) {
        posted += Posted(occurrence.id, alertAgain, pendingCountForReminder)
    }

    override fun cancel(occurrenceId: String, reminderId: String?, remainingPendingCount: Int) {
        if (occurrenceId.isNotEmpty()) cancelled += occurrenceId
    }

    override fun postConfirmation(occurrenceId: String, title: String, confirmationText: String) {
        confirmations += Confirmation(occurrenceId, title, confirmationText)
    }
}

@RunWith(RobolectricTestRunner::class)
class EngineRunnerTest {
    private lateinit var db: UpstreamDatabase
    private lateinit var reminderRepo: ReminderRepository
    private lateinit var occurrenceRepo: OccurrenceRepository
    private lateinit var stateStore: EngineStateStore
    private lateinit var scheduler: FakeAlarmScheduler
    private lateinit var notifier: FakeNotifier
    private val wakeLogs = mutableListOf<LastWakeInfo>()
    private var unlocked = true

    private val utc = ZoneOffset.UTC
    private val start = ZonedDateTime.of(2026, 12, 9, 6, 0, 0, 0, utc).toInstant()
    private lateinit var clock: FakeClock
    private lateinit var runner: EngineRunner

    @Before
    fun setup() {
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            UpstreamDatabase::class.java,
        )
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
        reminderRepo = ReminderRepository(db.reminderDao())
        occurrenceRepo = OccurrenceRepository(db.occurrenceDao(), db.triggerCursorDao())
        val sourceRepo = SourceRepository(db.sourceDao(), db.signalReadingDao())
        stateStore = EngineStateStore(reminderRepo, occurrenceRepo, sourceRepo)
        scheduler = FakeAlarmScheduler()
        notifier = FakeNotifier()
        clock = FakeClock(start, utc)
        runner = EngineRunner(
            stateStore = stateStore,
            occurrenceRepo = occurrenceRepo,
            registry = coreRegistry(),
            clock = clock,
            wakeScheduler = scheduler,
            notifier = notifier,
            wakeLogStore = WakeLogStore { wakeLogs += it },
            isUserUnlocked = { unlocked },
            use24Hour = { true },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun medsReminder(renotifyMin: Long = 10L, timeoutMin: Long = 120L) = Reminder(
        id = "r-meds",
        title = "Morning meds",
        icon = "pill",
        color = ReminderColor.ROSE,
        triggers = listOf(
            SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("08:00")) }) })
        ),
        actions = listOf(SlotEntry("core.notify")),
        response = ResponseSpec(
            kind = "core.yesNo",
            config = buildJsonObject { put("yesLabel", "Taken"); put("noLabel", "Skip") },
            renotifyEvery = Duration.ofMinutes(renotifyMin),
            timeout = Duration.ofMinutes(timeoutMin),
        ),
        createdAt = start,
    )

    @Test
    fun direct_boot_locked_skips_database_access_cleanly() = runBlocking {
        unlocked = false
        val wake = runner.runNow(WakeReason.BOOT)
        assertNull(wake)
        assertTrue(wakeLogs.isEmpty())
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun wake_fires_renotifies_and_times_out_with_scheduler_and_notifications() = runBlocking {
        db.reminderDao().upsertAll(listOf(medsReminder().toEntity()))

        val next0 = runner.runNow(WakeReason.APP_START)
        assertEquals(start.plus(Duration.ofHours(2)), next0)
        assertEquals(start.plus(Duration.ofHours(2)), scheduler.scheduled.last())

        // Fire at 08:00
        clock.set(start.plus(Duration.ofHours(2)))
        runner.runNow(WakeReason.ALARM)
        assertEquals(1, notifier.posted.size)
        assertTrue(notifier.posted.last().alertAgain)

        // Re-notify at 08:10 updates same occurrence
        clock.set(start.plus(Duration.ofHours(2).plusMinutes(10)))
        runner.runNow(WakeReason.ALARM)
        assertEquals(2, notifier.posted.size)
        assertEquals(notifier.posted[0].occurrenceId, notifier.posted[1].occurrenceId)
        assertTrue(notifier.posted[1].alertAgain)

        // Timeout at 10:01 cancels notification and marks MISSED
        clock.set(start.plus(Duration.ofHours(4).plusMinutes(1)))
        runner.runNow(WakeReason.ALARM)
        val occ = occurrenceRepo.allOccurrences().single()
        assertEquals(OccurrenceStatus.MISSED, occ.status)
        assertTrue(occ.id in notifier.cancelled)
    }

    @Test
    fun shade_answer_posts_confirmation_and_schedules_next_wake() = runBlocking {
        db.reminderDao().upsertAll(listOf(medsReminder().toEntity()))
        runner.runNow(WakeReason.APP_START)
        clock.set(start.plus(Duration.ofHours(2)))
        runner.runNow(WakeReason.ALARM)
        val occId = occurrenceRepo.allOccurrences().single().id

        val res = runner.answer(occId, JsonPrimitive("yes"), fromNotification = true)
        assertTrue(res is ParseResult.Ok)
        assertEquals(OccurrenceStatus.ANSWERED, occurrenceRepo.allOccurrences().single().status)
        assertEquals(1, notifier.confirmations.size)
        assertEquals("Taken · 08:00", notifier.confirmations[0].text)
        assertNotNull(scheduler.scheduled.last())
    }

    @Test
    fun end_early_asks_active_workout_and_send_now_delivers_deferred() = runBlocking {
        val workout = Reminder(
            id = "r-workout",
            title = "Workout",
            icon = "fitness_center",
            color = ReminderColor.LIME,
            triggers = listOf(
                SlotEntry(
                    "core.calendar",
                    buildJsonObject {
                        put("times", buildJsonArray { add(JsonPrimitive("18:00")) })
                        put("duration", 45)
                    },
                )
            ),
            actions = listOf(SlotEntry("core.notify")),
            response = ResponseSpec("core.yesNo", JsonObject(emptyMap()), timeout = Duration.ofMinutes(60)),
            createdAt = start,
        )
        val quietAlert = Reminder(
            id = "r-quiet",
            title = "Night check",
            triggers = listOf(
                SlotEntry("core.calendar", buildJsonObject { put("times", buildJsonArray { add(JsonPrimitive("07:00")) }) })
            ),
            constraints = listOf(
                SlotEntry(
                    "core.timeWindow",
                    buildJsonObject { put("from", "06:00"); put("to", "09:00"); put("mode", "block") },
                )
            ),
            actions = listOf(SlotEntry("core.notify")),
            createdAt = start,
        )
        db.reminderDao().upsertAll(listOf(workout.toEntity(), quietAlert.toEntity()))
        runner.runNow(WakeReason.APP_START)

        // 07:00 fires quietAlert as DEFERRED
        clock.set(start.plus(Duration.ofHours(1)))
        runner.runNow(WakeReason.ALARM)
        val deferred = occurrenceRepo.allOccurrences().single { it.reminderId == "r-quiet" }
        assertEquals(OccurrenceStatus.DEFERRED, deferred.status)

        // sendNow delivers it immediately
        assertTrue(runner.sendNow(deferred.id) is ParseResult.Ok)
        assertEquals(OccurrenceStatus.INFO, occurrenceRepo.allOccurrences().single { it.id == deferred.id }.status)
        assertTrue(notifier.posted.any { it.occurrenceId == deferred.id })

        // 18:10 workout is ACTIVE, endEarly asks immediately
        clock.set(start.plus(Duration.ofHours(12).plusMinutes(10)))
        runner.runNow(WakeReason.ALARM)
        val active = occurrenceRepo.allOccurrences().single { it.reminderId == "r-workout" }
        assertEquals(OccurrenceStatus.ACTIVE, active.status)

        assertTrue(runner.endEarly(active.id) is ParseResult.Ok)
        val asked = occurrenceRepo.allOccurrences().single { it.id == active.id }
        assertEquals(OccurrenceStatus.PENDING, asked.status)
        assertTrue(notifier.posted.count { it.occurrenceId == active.id } >= 2)
    }

    @Test
    fun live_advancing_clock_fires_once_reminder_without_skipping() = runBlocking {
        // Simulates Instant.now() advancing by +2 ms on every clock.now() read.
        var base = start
        val liveClock = object : Clock {
            override fun now(): Instant {
                base = base.plusMillis(2L)
                return base
            }
            override val zone = utc
        }
        val liveRunner = EngineRunner(
            stateStore = stateStore,
            occurrenceRepo = occurrenceRepo,
            registry = coreRegistry(),
            clock = liveClock,
            wakeScheduler = scheduler,
            notifier = notifier,
            wakeLogStore = WakeLogStore { wakeLogs += it },
            isUserUnlocked = { true },
            use24Hour = { true },
        )

        val fireAt = start.plus(Duration.ofMinutes(1))
        val once = Reminder(
            id = "r-once-live",
            title = "Medication",
            triggers = listOf(SlotEntry("core.once", buildJsonObject { put("at", fireAt.toEpochMilli()) })),
            actions = listOf(SlotEntry("core.notify")),
            response = ResponseSpec("core.yesNo", JsonObject(emptyMap())),
            createdAt = start,
        )
        val eng = com.kmab.upstream.engine.Engine(coreRegistry(), liveClock)
        eng.load(stateStore.loadEngineState(), start)
        val upsertEffects = (eng.upsertReminder(once, start) as ParseResult.Ok).value
        db.reminderDao().upsertAll(listOf(once.toEntity()))
        stateStore.applyEffects(upsertEffects, start)
        liveRunner.runNow(WakeReason.REMINDER_CHANGED)

        base = fireAt
        liveRunner.runNow(WakeReason.ALARM)
        val occ = occurrenceRepo.allOccurrences().single { it.reminderId == "r-once-live" }
        assertEquals(OccurrenceStatus.PENDING, occ.status)
        assertEquals(1, notifier.posted.count { it.occurrenceId == occ.id })
    }

    @Test
    fun early_alarm_jitter_within_grace_window_fires_due_reminder() = runBlocking {
        val fireAt = start.plus(Duration.ofMinutes(1))
        val once = Reminder(
            id = "r-once-early",
            title = "Medication",
            triggers = listOf(SlotEntry("core.once", buildJsonObject { put("at", fireAt.toEpochMilli()) })),
            actions = listOf(SlotEntry("core.notify")),
            response = ResponseSpec("core.yesNo", JsonObject(emptyMap())),
            createdAt = start,
        )
        db.reminderDao().upsertAll(listOf(once.toEntity()))
        runner.runNow(WakeReason.REMINDER_CHANGED)

        clock.set(fireAt.minusMillis(500L))
        runner.runNow(WakeReason.ALARM)
        val occ = occurrenceRepo.allOccurrences().single { it.reminderId == "r-once-early" }
        assertEquals(OccurrenceStatus.PENDING, occ.status)
        assertEquals(1, notifier.posted.count { it.occurrenceId == occ.id })
    }
}
