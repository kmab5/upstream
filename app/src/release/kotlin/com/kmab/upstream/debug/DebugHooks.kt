package com.kmab.upstream.debug

import androidx.compose.runtime.Composable
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.runtime.AndroidSystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object DebugHooks {
    const val isDebug: Boolean = false
    val clock: Clock = AndroidSystemClock()
    val clockTick: StateFlow<Int> = MutableStateFlow(0).asStateFlow()

    suspend fun seedIfEmpty(db: UpstreamDatabase, stateStore: EngineStateStore, registry: Registry) = Unit
    suspend fun advanceByMinutes(minutes: Long, stateStore: EngineStateStore, registry: Registry) = Unit
    suspend fun advanceToNextEvent(stateStore: EngineStateStore, registry: Registry) = Unit
    suspend fun resetSeededDay(db: UpstreamDatabase, stateStore: EngineStateStore, registry: Registry) = Unit

    @Composable
    fun ClockSheet(
        visible: Boolean,
        themeOverride: ThemeMode?,
        onThemeOverride: (ThemeMode?) -> Unit,
        onDismiss: () -> Unit,
        onAdvanceMinutes: (Long) -> Unit,
        onNextEvent: () -> Unit,
        onReset: () -> Unit,
    ) = Unit
}
