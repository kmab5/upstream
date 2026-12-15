package com.kmab.upstream.debug

import androidx.compose.runtime.Composable
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.runtime.AndroidSystemClock
import com.kmab.upstream.runtime.EngineRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object DebugHooks {
    const val isDebug: Boolean = false
    val clock: Clock = AndroidSystemClock()
    private val _clockTick = MutableStateFlow(0)
    val clockTick: StateFlow<Int> = _clockTick.asStateFlow()

    fun bumpTick() {
        _clockTick.value++
    }
    suspend fun setSimulated(
        simulated: Boolean,
        db: UpstreamDatabase,
        stateStore: EngineStateStore,
        registry: Registry,
        runner: EngineRunner,
    ) = Unit
    suspend fun advanceByMinutes(minutes: Long, runner: EngineRunner) = Unit
    suspend fun advanceToNextEvent(runner: EngineRunner, stateStore: EngineStateStore, registry: Registry) = Unit
    suspend fun resetSeededDay(db: UpstreamDatabase, stateStore: EngineStateStore, registry: Registry, runner: EngineRunner) = Unit

    @Composable
    fun ClockSheet(
        visible: Boolean,
        themeOverride: ThemeMode?,
        onThemeOverride: (ThemeMode?) -> Unit,
        onDismiss: () -> Unit,
        onAdvanceMinutes: (Long) -> Unit,
        onNextEvent: () -> Unit,
        onReset: () -> Unit,
        onSwitchLiveMode: (Boolean) -> Unit,
    ) = Unit
}
