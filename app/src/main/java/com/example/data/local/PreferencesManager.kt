package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kincircle_prefs")

class PreferencesManager(private val context: Context) {
  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val HAS_SEEN_ONBOARDING = booleanPreferencesKey("has_seen_onboarding")
    val SIMULATED_DEMO_MODE = booleanPreferencesKey("simulated_demo_mode")
    val CHECKIN_REMINDER_MINUTES = intPreferencesKey("checkin_reminder_minutes")
  }

  val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
    val raw = prefs[Keys.THEME_MODE]
    ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
  }

  val hasSeenOnboarding: Flow<Boolean> = context.dataStore.data.map { prefs ->
    prefs[Keys.HAS_SEEN_ONBOARDING] ?: false
  }

  val simulatedDemoMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
    prefs[Keys.SIMULATED_DEMO_MODE] ?: false
  }

  val checkInReminderMinutes: Flow<Int> = context.dataStore.data.map { prefs ->
    prefs[Keys.CHECKIN_REMINDER_MINUTES] ?: 0
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setHasSeenOnboarding(seen: Boolean) {
    context.dataStore.edit { it[Keys.HAS_SEEN_ONBOARDING] = seen }
  }

  suspend fun setSimulatedDemoMode(enabled: Boolean) {
    context.dataStore.edit { it[Keys.SIMULATED_DEMO_MODE] = enabled }
  }

  suspend fun setCheckInReminderMinutes(minutes: Int) {
    context.dataStore.edit { it[Keys.CHECKIN_REMINDER_MINUTES] = minutes }
  }
}
