package com.kmab.upstream.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class RemindersFilter { ALL, SCHEDULED, SOURCES, PAUSED, ATTENTION }

data class LastWakeInfo(
    val atEpochMs: Long,
    val expectedAtEpochMs: Long?,
    val reason: String,
    val exact: Boolean,
    val nextWakeEpochMs: Long?,
)

fun interface WakeLogStore {
    suspend fun recordWake(info: LastWakeInfo)
}

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "upstream_settings")

class SettingsStore(private val context: Context) : WakeLogStore {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val TILT_ENABLED = booleanPreferencesKey("tilt_enabled")
        val REMINDERS_FILTER = stringPreferencesKey("reminders_filter")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val LAST_WAKE_AT = longPreferencesKey("last_wake_at")
        val LAST_WAKE_EXPECTED = longPreferencesKey("last_wake_expected")
        val LAST_WAKE_REASON = stringPreferencesKey("last_wake_reason")
        val LAST_WAKE_EXACT = booleanPreferencesKey("last_wake_exact")
        val LAST_WAKE_NEXT = longPreferencesKey("last_wake_next")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    val reduceMotion: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.REDUCE_MOTION] ?: false
    }

    val tiltEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.TILT_ENABLED] ?: true
    }

    val remindersFilter: Flow<RemindersFilter> = context.dataStore.data.map { prefs ->
        runCatching { RemindersFilter.valueOf(prefs[Keys.REMINDERS_FILTER] ?: RemindersFilter.ALL.name) }
            .getOrDefault(RemindersFilter.ALL)
    }

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val lastWake: Flow<LastWakeInfo?> = context.dataStore.data.map { prefs ->
        val at = prefs[Keys.LAST_WAKE_AT] ?: return@map null
        LastWakeInfo(
            atEpochMs = at,
            expectedAtEpochMs = prefs[Keys.LAST_WAKE_EXPECTED],
            reason = prefs[Keys.LAST_WAKE_REASON] ?: "UNKNOWN",
            exact = prefs[Keys.LAST_WAKE_EXACT] ?: true,
            nextWakeEpochMs = prefs[Keys.LAST_WAKE_NEXT],
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun setTiltEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TILT_ENABLED] = enabled }
    }

    suspend fun setRemindersFilter(filter: RemindersFilter) {
        context.dataStore.edit { it[Keys.REMINDERS_FILTER] = filter.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    override suspend fun recordWake(info: LastWakeInfo) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_WAKE_AT] = info.atEpochMs
            if (info.expectedAtEpochMs != null) {
                prefs[Keys.LAST_WAKE_EXPECTED] = info.expectedAtEpochMs
            } else {
                prefs.remove(Keys.LAST_WAKE_EXPECTED)
            }
            prefs[Keys.LAST_WAKE_REASON] = info.reason
            prefs[Keys.LAST_WAKE_EXACT] = info.exact
            if (info.nextWakeEpochMs != null) {
                prefs[Keys.LAST_WAKE_NEXT] = info.nextWakeEpochMs
            } else {
                prefs.remove(Keys.LAST_WAKE_NEXT)
            }
        }
    }
}
