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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kmab.upstream.data.db.UpstreamDatabase
import com.kmab.upstream.data.prefs.ThemeMode
import com.kmab.upstream.data.repo.EngineStateStore
import com.kmab.upstream.engine.Engine
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.time.FakeClock
import com.kmab.upstream.engine.time.LocalSchedule
import com.kmab.upstream.ui.theme.UpstreamShape
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Duration
import java.time.ZoneId

object DebugHooks {
    const val isDebug: Boolean = true
    private val fakeClock = FakeClock(
        instant = DebugSeeder.defaultNow(ZoneId.systemDefault()),
        zone = ZoneId.systemDefault(),
    )
    val clock: FakeClock = fakeClock

    private val _clockTick = MutableStateFlow(0)
    val clockTick: StateFlow<Int> = _clockTick.asStateFlow()

    suspend fun seedIfEmpty(db: UpstreamDatabase, stateStore: EngineStateStore, registry: Registry) {
        if (db.reminderDao().count() == 0) {
            DebugSeeder.seed(db, stateStore, registry, fakeClock)
            _clockTick.value++
        }
    }

    suspend fun advanceByMinutes(minutes: Long, stateStore: EngineStateStore, registry: Registry) {
        val engine = Engine(registry, fakeClock)
        engine.load(stateStore.loadEngineState())
        val target = fakeClock.now().plus(Duration.ofMinutes(minutes))
        fakeClock.set(target)
        val effects = engine.advanceTo(target)
        stateStore.applyEffects(effects, target)
        _clockTick.value++
    }

    suspend fun advanceToNextEvent(stateStore: EngineStateStore, registry: Registry) {
        val engine = Engine(registry, fakeClock)
        engine.load(stateStore.loadEngineState())
        val next = engine.nextWake() ?: return
        fakeClock.set(next)
        val effects = engine.advanceTo(next)
        stateStore.applyEffects(effects, next)
        _clockTick.value++
    }

    suspend fun resetSeededDay(db: UpstreamDatabase, stateStore: EngineStateStore, registry: Registry) {
        DebugSeeder.seed(db, stateStore, registry, fakeClock)
        _clockTick.value++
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
    ) {
        if (!visible) return
        ModalBottomSheet(onDismissRequest = onDismiss, shape = UpstreamShape.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Debug clock · ${LocalSchedule.fmt(fakeClock.now(), fakeClock.zone)}",
                    style = MaterialTheme.typography.titleLarge,
                )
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
                OutlinedButton(onClick = onReset, shape = UpstreamShape.button, modifier = Modifier.fillMaxWidth()) {
                    Text("Reset seeded day (10:24)")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
