package com.kmab.upstream

import android.content.Context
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
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.coreRegistry
import com.kmab.upstream.engine.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db: UpstreamDatabase = Room.databaseBuilder(
        appContext,
        UpstreamDatabase::class.java,
        "upstream.db",
    ).build()

    val registry: Registry = coreRegistry()
    val clock: Clock = DebugHooks.clock
    val clockTick = DebugHooks.clockTick

    val reminderRepo = ReminderRepository(db.reminderDao())
    val occurrenceRepo = OccurrenceRepository(db.occurrenceDao(), db.triggerCursorDao())
    val sourceRepo = SourceRepository(db.sourceDao(), db.signalReadingDao())
    val stateStore = EngineStateStore(reminderRepo, occurrenceRepo, sourceRepo)
    val settingsStore = SettingsStore(appContext)
    val secretStore: SecretStore = InMemorySecretStore()

    init {
        scope.launch {
            DebugHooks.seedIfEmpty(db, stateStore, registry)
        }
    }

    suspend fun advanceByMinutes(minutes: Long) {
        DebugHooks.advanceByMinutes(minutes, stateStore, registry)
    }

    suspend fun advanceToNextEvent() {
        DebugHooks.advanceToNextEvent(stateStore, registry)
    }

    suspend fun resetSeededDay() {
        DebugHooks.resetSeededDay(db, stateStore, registry)
    }
}

inline fun <reified VM : ViewModel> viewModelFactory(
    crossinline create: () -> VM,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
}
