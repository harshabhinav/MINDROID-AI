package ai.mindroid.core.settings

import kotlinx.coroutines.flow.Flow

enum class ThemeMode { System, Dark, Light }

enum class MotionPreference {
    /** Follow Android's "Remove animations" setting. */
    System,

    /** Always minimise motion, whatever the system setting. */
    Reduced,
}

data class UserSettings(
    /** Dark is the signature look and the default. */
    val themeMode: ThemeMode = ThemeMode.Dark,
    val motion: MotionPreference = MotionPreference.System,
    /** When off, conversations are deleted as soon as they are closed. */
    val saveHistory: Boolean = true,
    /** Preferred speech model; null picks the first one installed. */
    val voiceModelId: String? = null,
    /** Asset id of the language model to use; the first installed one if null or missing. */
    val languageModelId: String? = null,
    /** Whether MINDROID may tap, type and scroll on screen (each action still confirmed). Off by default. */
    val actOnScreen: Boolean = false,
    /** Whether the floating MINDROID orb is shown over other apps. Off by default. */
    val floatingAssistant: Boolean = false,
    /** Read replies aloud with the phone's text-to-speech. */
    val speakReplies: Boolean = false,
)

interface SettingsRepository {
    val settings: Flow<UserSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setMotion(preference: MotionPreference)

    suspend fun setSaveHistory(enabled: Boolean)

    suspend fun setVoiceModel(id: String)

    suspend fun setLanguageModel(id: String)

    suspend fun setActOnScreen(enabled: Boolean)

    suspend fun setFloatingAssistant(enabled: Boolean)

    suspend fun setSpeakReplies(enabled: Boolean)

    suspend fun reset()
}
