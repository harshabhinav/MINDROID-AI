package ai.mindroid.app.voice

import ai.mindroid.core.voice.SpeechRecognizer
import ai.mindroid.core.voice.VoiceEvent
import ai.mindroid.core.voice.VoiceFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface VoiceListening {
    data object Idle : VoiceListening

    /** The microphone is open; [partial] holds the words heard so far. */
    data class Listening(val partial: String) : VoiceListening

    data class Failed(val reason: VoiceFailure) : VoiceListening
}

/**
 * One listening session at a time for a screen. Owned by a ViewModel, so leaving the screen
 * closes the microphone.
 */
class VoiceSession(private val scope: CoroutineScope, private val recognizer: SpeechRecognizer) {

    private val listeningState = MutableStateFlow<VoiceListening>(VoiceListening.Idle)
    val state: StateFlow<VoiceListening> = listeningState.asStateFlow()

    private val levelState = MutableStateFlow(0f)

    /** Live microphone level, read every frame by the orb. */
    val level: StateFlow<Float> = levelState.asStateFlow()

    private var job: Job? = null

    val isListening: Boolean get() = job?.isActive == true

    /** Starts listening, or stops if already listening. [onFinal] receives the utterance. */
    fun toggle(onFinal: (String) -> Unit) {
        if (isListening) stop() else start(onFinal)
    }

    fun start(onFinal: (String) -> Unit) {
        job?.cancel()
        listeningState.value = VoiceListening.Listening("")
        job = scope.launch {
            try {
                recognizer.listen().collect { event ->
                    when (event) {
                        is VoiceEvent.Level -> levelState.value = event.value
                        is VoiceEvent.Partial -> listeningState.value = VoiceListening.Listening(event.text)
                        is VoiceEvent.Final -> {
                            listeningState.value = VoiceListening.Idle
                            onFinal(event.text)
                        }
                        is VoiceEvent.Failed -> listeningState.value = VoiceListening.Failed(event.reason)
                    }
                }
            } finally {
                levelState.value = 0f
                if (listeningState.value is VoiceListening.Listening) listeningState.value = VoiceListening.Idle
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun clearFailure() {
        if (listeningState.value is VoiceListening.Failed) listeningState.value = VoiceListening.Idle
    }
}
