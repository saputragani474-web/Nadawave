package com.nadawave.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nadawave.app.domain.model.AccentPreset
import com.nadawave.app.domain.model.CoverQuality
import com.nadawave.app.domain.model.VisualizerStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nadawave_prefs")

data class UserPrefs(
    val darkTheme: Boolean = true,
    val accentPreset: AccentPreset = AccentPreset.VIOLET,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.BARS,
    val sleepTimerMinutes: Int = 0,
    val crossfadeSeconds: Int = 0,
    val coverQuality: CoverQuality = CoverQuality.BALANCED,
    val karaokeMode: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val COVER_QUALITY = stringPreferencesKey("cover_quality")
        val KARAOKE_MODE = booleanPreferencesKey("karaoke_mode")
    }

    val userPrefsFlow: Flow<UserPrefs> = context.dataStore.data.map { prefs ->
        UserPrefs(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            accentPreset = prefs[Keys.ACCENT_PRESET]?.let {
                runCatching { AccentPreset.valueOf(it) }.getOrNull()
            } ?: AccentPreset.VIOLET,
            visualizerStyle = prefs[Keys.VISUALIZER_STYLE]?.let {
                runCatching { VisualizerStyle.valueOf(it) }.getOrNull()
            } ?: VisualizerStyle.BARS,
            sleepTimerMinutes = prefs[Keys.SLEEP_TIMER_MINUTES] ?: 0,
            crossfadeSeconds = (prefs[Keys.CROSSFADE_SECONDS] ?: 0).coerceIn(0, 12),
            coverQuality = prefs[Keys.COVER_QUALITY]?.let {
                runCatching { CoverQuality.valueOf(it) }.getOrNull()
            } ?: CoverQuality.BALANCED,
            karaokeMode = prefs[Keys.KARAOKE_MODE] ?: false
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.dataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setVisualizerStyle(style: VisualizerStyle) {
        context.dataStore.edit { it[Keys.VISUALIZER_STYLE] = style.name }
    }

    suspend fun setSleepTimerMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.SLEEP_TIMER_MINUTES] = minutes }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 12) }
    }

    suspend fun setCoverQuality(quality: CoverQuality) {
        context.dataStore.edit { it[Keys.COVER_QUALITY] = quality.name }
    }

    suspend fun setKaraokeMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KARAOKE_MODE] = enabled }
    }
}
