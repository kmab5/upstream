package com.kmab.upstream.ui.today

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.db.toEntity
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.data.repo.OccurrenceRepository
import com.kmab.upstream.data.repo.ReminderRepository
import com.kmab.upstream.data.repo.SourceRepository
import com.kmab.upstream.debug.DebugSeeder
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.FakeClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Duration
import java.time.ZoneOffset
import java.util.concurrent.Executor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TodayViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var db: UpstreamDatabase

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            UpstreamDatabase::class.java,
        )
            .allowMainThreadQueries()
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun seeded_state_at_1024_produces_meds_pending_tally_upstream_and_watching_and_answering_settles_downstream() = runBlocking {
        val utc = ZoneOffset.UTC
        val start = DebugSeeder.seedStart(utc)
        val now1024 = DebugSeeder.defaultNow(utc)
        val clock = FakeClock(start, utc)
        val registry = coreRegistry()

        val reminderRepo = ReminderRepository(db.reminderDao())
        val occurrenceRepo = OccurrenceRepository(db.occurrenceDao(), db.triggerCursorDao())
        val sourceRepo = SourceRepository(db.sourceDao(), db.signalReadingDao())
        val stateStore = EngineStateStore(reminderRepo, occurrenceRepo, sourceRepo)

        db.reminderDao().upsertAll(DebugSeeder.exampleReminders(start).map { it.toEntity() })
        db.sourceDao().upsertAll(DebugSeeder.exampleSources().map { it.toEntity() })
        db.signalReadingDao().upsertAll(DebugSeeder.exampleReadings(start).map { it.toEntity() })

        val engine = Engine(registry, clock)
        engine.load(stateStore.loadEngineState())
        val at0812 = start.plus(Duration.ofMinutes(132))
        stateStore.applyEffects(engine.advanceTo(at0812), at0812)

        val water8 = engine.state().occurrences.first { it.reminderId == "r-water" }
        val r0 = engine.answer(water8.id, JsonPrimitive(2), at0812)
        if (r0 is com.kmab.upstream.engine.registry.ParseResult.Ok) stateStore.applyEffects(r0.value, at0812)

        stateStore.applyEffects(engine.advanceTo(now1024), now1024)
        val water10 = engine.state().occurrences.last { it.reminderId == "r-water" }
        val r1 = engine.skip(water10.id, now1024)
        if (r1 is com.kmab.upstream.engine.registry.ParseResult.Ok) stateStore.applyEffects(r1.value, now1024)

        clock.set(now1024)
        val vm = TodayViewModel(
            reminderRepo = reminderRepo,
            occurrenceRepo = occurrenceRepo,
            sourceRepo = sourceRepo,
            stateStore = stateStore,
            registry = registry,
            clock = clock,
            clockTick = MutableStateFlow(0),
            use24Hour = true,
        )

        try {
            val state = withTimeout(5_000) { vm.uiState.first { it.needsYou.isNotEmpty() } }
            assertEquals("10:24", state.nowText)
            assertEquals("1 done · 1 waiting", state.tally)
            assertEquals(1, state.needsYou.size)
            assertEquals("r-meds-am", state.needsYou[0].reminder.id)
            assertEquals(OccurrenceStatus.PENDING, state.needsYou[0].occurrence.status)

            val upstreamTimes = state.upstream.map { it.scheduledFor }
            assertEquals(upstreamTimes.sorted(), upstreamTimes)
            assertTrue(state.upstream.isNotEmpty())

            assertEquals(1, state.watching.size)
            assertEquals("r-ai-low", state.watching[0].reminder.id)
            assertEquals(64.0, state.watching[0].currentValue, 0.01)

            // Answer Morning meds -> moves to downstream and waiting drops to 0
            vm.answer(state.needsYou[0].occurrence.id, JsonPrimitive("yes"))
            val afterAnswer = withTimeout(5_000) { vm.uiState.first { it.needsYou.isEmpty() && it.tally == "2 done" } }
            assertTrue(afterAnswer.downstream.any { it.reminder.id == "r-meds-am" && it.occurrence.status == OccurrenceStatus.ANSWERED })
            assertEquals("2 done", afterAnswer.tally)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
