package com.kmab.upstream.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.time.Clock
import com.kmab.upstream.engine.time.FakeClock
import com.kmab.upstream.engine.time.LocalSchedule
import com.kmab.upstream.runtime.AndroidSystemClock
import com.kmab.upstream.runtime.EngineRunner
import com.kmab.upstream.runtime.WakeReason
import com.kmab.upstream.ui.theme.UpstreamShape
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

object DebugHooks {
    const val isDebug: Boolean = true
    private val liveClock = AndroidSystemClock()
    private val fakeClock = FakeClock(
        instant = DebugSeeder.defaultNow(ZoneId.systemDefault()),
        zone = ZoneId.systemDefault(),
    )

    private val _isSimulated = MutableStateFlow(false)
    val isSimulated: StateFlow<Boolean> = _isSimulated.asStateFlow()

    val clock: Clock = object : Clock {
        override fun now(): Instant = if (_isSimulated.value) fakeClock.now() else liveClock.now()
        override val zone: ZoneId get() = if (_isSimulated.value) fakeClock.zone else liveClock.zone
    }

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
    ) {
        _isSimulated.value = simulated
        if (simulated && db.reminderDao().count() == 0) {
            DebugSeeder.seed(db, stateStore, registry, fakeClock)
        }
        runner.runNow(WakeReason.MANUAL_CHECK)
        bumpTick()
    }

    suspend fun advanceByMinutes(minutes: Long, runner: EngineRunner) {
        if (!_isSimulated.value) return
        fakeClock.set(fakeClock.now().plus(Duration.ofMinutes(minutes)))
        runner.runNow(WakeReason.MANUAL_CHECK)
        bumpTick()
    }

    suspend fun advanceToNextEvent(
        runner: EngineRunner,
        stateStore: EngineStateStore,
        registry: Registry,
    ) {
        if (!_isSimulated.value) return
        val engine = Engine(registry, fakeClock)
        engine.load(stateStore.loadEngineState())
        val next = engine.nextWake() ?: return
        fakeClock.set(next)
        runner.runNow(WakeReason.MANUAL_CHECK)
        bumpTick()
    }

    suspend fun resetSeededDay(
        db: UpstreamDatabase,
        stateStore: EngineStateStore,
        registry: Registry,
        runner: EngineRunner,
    ) {
        _isSimulated.value = true
        DebugSeeder.seed(db, stateStore, registry, fakeClock)
        runner.runNow(WakeReason.MANUAL_CHECK)
        bumpTick()
    }

    @OptIn(ExperimentalMaterial3Api::class)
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
    ) {
        if (!visible) return
        val simulated by isSimulated.collectAsState()
        val tick by clockTick.collectAsState()
        val nowLabel = tick.let { LocalSchedule.fmt(clock.now(), clock.zone) }

        ModalBottomSheet(onDismissRequest = onDismiss, shape = UpstreamShape.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Debug clock · $nowLabel",
                    style = MaterialTheme.typography.titleLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !simulated,
                        onClick = { onSwitchLiveMode(true) },
                        shape = UpstreamShape.chip,
                        label = { Text("Live clock") },
                    )
                    FilterChip(
                        selected = simulated,
                        onClick = { onSwitchLiveMode(false) },
                        shape = UpstreamShape.chip,
                        label = { Text("Simulated 10:24") },
                    )
                }
                if (simulated) {
                    Text(
                        text = "Advance the simulated clock to test firings, timeouts, and settle animations.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { onAdvanceMinutes(10L) }, shape = UpstreamShape.button, modifier = Modifier.weight(1f)) {
                            Text("+10 min")
                        }
                        Button(onClick = { onAdvanceMinutes(60L) }, shape = UpstreamShape.button, modifier = Modifier.weight(1f)) {
                            Text("+1 h")
                        }
                        Button(onClick = onNextEvent, shape = UpstreamShape.button, modifier = Modifier.weight(1f)) {
                            Text("Next")
                        }
                    }
                    OutlinedButton(onClick = onReset, shape = UpstreamShape.button, modifier = Modifier.fillMaxWidth()) {
                        Text("Reset seeded day (10:24)")
                    }
                } else {
                    Text(
                        text = "Using live system time for real AlarmManager wakes and notifications. Tap + New reminder to schedule 1-min test firings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Theme preview override",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = themeOverride == null,
                        onClick = { onThemeOverride(null) },
                        shape = UpstreamShape.chip,
                        label = { Text("System") },
                    )
                    FilterChip(
                        selected = themeOverride == ThemeMode.DARK,
                        onClick = { onThemeOverride(ThemeMode.DARK) },
                        shape = UpstreamShape.chip,
                        label = { Text("Deep") },
                    )
                    FilterChip(
                        selected = themeOverride == ThemeMode.LIGHT,
                        onClick = { onThemeOverride(ThemeMode.LIGHT) },
                        shape = UpstreamShape.chip,
                        label = { Text("Shallow") },
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
