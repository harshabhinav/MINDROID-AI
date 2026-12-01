package ai.mindroid.storage

import ai.mindroid.core.settings.MotionPreference
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.core.settings.ThemeMode
import ai.mindroid.core.settings.UserSettings
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

internal class DataStoreSettingsRepository(context: Context) : SettingsRepository {

    private val store = context.applicationContext.settingsDataStore

    override val settings: Flow<UserSettings> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            val defaults = UserSettings()
            UserSettings(
                themeMode = prefs[THEME].toEnum(defaults.themeMode),
                motion = prefs[MOTION].toEnum(defaults.motion),
                saveHistory = prefs[SAVE_HISTORY] ?: defaults.saveHistory,
                voiceModelId = prefs[VOICE_MODEL],
                languageModelId = prefs[LANGUAGE_MODEL],
                actOnScreen = prefs[ACT_ON_SCREEN] ?: false,
                floatingAssistant = prefs[FLOATING_ASSISTANT] ?: false,
                speakReplies = prefs[SPEAK_REPLIES] ?: defaults.speakReplies,
            )
        }

    override suspend fun setVoiceModel(id: String) {
        store.edit { it[VOICE_MODEL] = id }
    }

    override suspend fun setLanguageModel(id: String) {
        store.edit { it[LANGUAGE_MODEL] = id }
    }

    override suspend fun setActOnScreen(enabled: Boolean) {
        store.edit { it[ACT_ON_SCREEN] = enabled }
    }

    override suspend fun setFloatingAssistant(enabled: Boolean) {
        store.edit { it[FLOATING_ASSISTANT] = enabled }
    }

    override suspend fun setSpeakReplies(enabled: Boolean) {
        store.edit { it[SPEAK_REPLIES] = enabled }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[THEME] = mode.name }
    }

    override suspend fun setMotion(preference: MotionPreference) {
        store.edit { it[MOTION] = preference.name }
    }

    override suspend fun setSaveHistory(enabled: Boolean) {
        store.edit { it[SAVE_HISTORY] = enabled }
    }

    override suspend fun reset() {
        store.edit { it.clear() }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme_mode")
        val MOTION = stringPreferencesKey("motion")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val VOICE_MODEL = stringPreferencesKey("voice_model")
        val LANGUAGE_MODEL = stringPreferencesKey("language_model")
        val ACT_ON_SCREEN = booleanPreferencesKey("act_on_screen")
        val FLOATING_ASSISTANT = booleanPreferencesKey("floating_assistant")
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
    }
}

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
