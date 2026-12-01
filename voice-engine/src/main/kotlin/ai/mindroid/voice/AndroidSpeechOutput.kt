package ai.mindroid.voice

import ai.mindroid.core.voice.SpeechOutput
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Spoken replies through the phone's own text-to-speech engine. When the engine offers a
 * voice that works without a network connection, that voice is chosen.
 */
class AndroidSpeechOutput(context: Context) : SpeechOutput {

    private val appContext = context.applicationContext
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    private val speakingState = MutableStateFlow(false)
    override val speaking: StateFlow<Boolean> = speakingState.asStateFlow()

    override fun speak(text: String) {
        if (text.isBlank()) return
        val tts = engine ?: create()
        if (!ready) {
            pending = text
            return
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
    }

    override fun stop() {
        pending = null
        engine?.stop()
        speakingState.value = false
    }

    private fun create(): TextToSpeech {
        val tts = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                configure()
                pending?.let { speak(it) }
            }
            pending = null
        }
        tts.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    speakingState.value = true
                }

                override fun onDone(utteranceId: String?) {
                    speakingState.value = false
                }

                @Deprecated("Required override on older APIs")
                override fun onError(utteranceId: String?) {
                    speakingState.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    speakingState.value = false
                }
            },
        )
        engine = tts
        return tts
    }

    private fun configure() {
        val tts = engine ?: return
        val locale = Locale.getDefault()
        tts.voices
            ?.filter { !it.isNetworkConnectionRequired && it.locale.language == locale.language }
            ?.minByOrNull { if (it.locale == locale) 0 else 1 }
            ?.let { tts.voice = it }
            ?: tts.setLanguage(locale)
    }

    private companion object {
        const val UTTERANCE_ID = "mindroid-reply"
    }
}
