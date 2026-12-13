package com.kmab.upstream.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class RemindersFilter { ALL, SCHEDULED, SOURCES, PAUSED, ATTENTION }

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "upstream_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val TILT_ENABLED = booleanPreferencesKey("tilt_enabled")
        val REMINDERS_FILTER = stringPreferencesKey("reminders_filter")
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
}
