package ai.mindroid.core.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface VoiceEvent {
    /** Microphone loudness, 0..1, roughly ten times a second. Drives the listening orb. */
    data class Level(val value: Float) : VoiceEvent

    /** Words recognised so far in the current utterance. May still change. */
    data class Partial(val text: String) : VoiceEvent

    /** The finished utterance. Listening ends after this. */
    data class Final(val text: String) : VoiceEvent

    data class Failed(val reason: VoiceFailure) : VoiceEvent
}

enum class VoiceFailure {
    /** No speech model is installed for the chosen language. */
    NoModel,

    PermissionDenied,

    /** The microphone is busy or unavailable. */
    MicrophoneUnavailable,

    ModelLoadFailed,

    /** Listening ended without hearing any words. */
    NothingHeard,
}

/** Offline speech recognition. Collecting the flow listens; cancelling stops the microphone. */
interface SpeechRecognizer {
    fun listen(): Flow<VoiceEvent>
}

/** Spoken replies through the phone's text-to-speech engine. */
interface SpeechOutput {
    val speaking: StateFlow<Boolean>

    fun speak(text: String)

    fun stop()
}
