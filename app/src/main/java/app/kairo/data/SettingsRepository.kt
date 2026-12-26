package app.kairo.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.kairo.core.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

val Context.kairoSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "kairo_settings")

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val defaultWeekStartDay: DayOfWeek = DayOfWeek.MONDAY,
    val defaultSnoozeMinutes: Int = 15,
    val reducedMotionOverride: Boolean = false,
    val pendingPinWidgetPresetJson: String? = null,
    val onboardingPinDismissed: Boolean = false,
    val dismissedRescueToken: String = ""
)

class SettingsRepository(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WEEK_START_DAY = intPreferencesKey("week_start_day")
        val DEFAULT_SNOOZE_MINUTES = intPreferencesKey("default_snooze_minutes")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion_override")
        val PENDING_PIN_WIDGET = stringPreferencesKey("pending_pin_widget_json")
        val ONBOARDING_PIN_DISMISSED = booleanPreferencesKey("onboarding_pin_dismissed")
        val DISMISSED_RESCUE_TOKEN = stringPreferencesKey("dismissed_rescue_token")
    }

    val preferences: Flow<AppPreferences> = dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { AppThemeMode.valueOf(raw) }.getOrNull()
        } ?: AppThemeMode.DARK

        val weekStart = prefs[Keys.WEEK_START_DAY]?.let { dayNum ->
            runCatching { DayOfWeek.of(dayNum) }.getOrNull()
        } ?: DayOfWeek.MONDAY

        AppPreferences(
            themeMode = theme,
            defaultWeekStartDay = weekStart,
            defaultSnoozeMinutes = prefs[Keys.DEFAULT_SNOOZE_MINUTES] ?: 15,
            reducedMotionOverride = prefs[Keys.REDUCED_MOTION] ?: false,
            pendingPinWidgetPresetJson = prefs[Keys.PENDING_PIN_WIDGET],
            onboardingPinDismissed = prefs[Keys.ONBOARDING_PIN_DISMISSED] ?: false,
            dismissedRescueToken = prefs[Keys.DISMISSED_RESCUE_TOKEN] ?: ""
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultWeekStartDay(day: DayOfWeek) {
        dataStore.edit { it[Keys.WEEK_START_DAY] = day.value }
    }

    suspend fun setDefaultSnoozeMinutes(minutes: Int) {
        dataStore.edit { it[Keys.DEFAULT_SNOOZE_MINUTES] = minutes.coerceIn(5, 120) }
    }

    suspend fun setReducedMotionOverride(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setOnboardingPinDismissed(dismissed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_PIN_DISMISSED] = dismissed }
    }

    suspend fun setDismissedRescueToken(token: String) {
        dataStore.edit { it[Keys.DISMISSED_RESCUE_TOKEN] = token }
    }

    suspend fun savePendingPinWidgetPreset(json: String?) {
        dataStore.edit {
            if (json == null) it.remove(Keys.PENDING_PIN_WIDGET)
            else it[Keys.PENDING_PIN_WIDGET] = json
        }
    }

    suspend fun consumePendingPinWidgetPreset(): String? {
        val current = dataStore.data.first()[Keys.PENDING_PIN_WIDGET]
        if (current != null) {
            dataStore.edit { it.remove(Keys.PENDING_PIN_WIDGET) }
        }
        return current
    }

    suspend fun applyImportedPreferences(prefs: AppPreferences) {
        dataStore.edit {
            it[Keys.THEME_MODE] = prefs.themeMode.name
            it[Keys.WEEK_START_DAY] = prefs.defaultWeekStartDay.value
            it[Keys.DEFAULT_SNOOZE_MINUTES] = prefs.defaultSnoozeMinutes
            it[Keys.REDUCED_MOTION] = prefs.reducedMotionOverride
        }
    }
}
