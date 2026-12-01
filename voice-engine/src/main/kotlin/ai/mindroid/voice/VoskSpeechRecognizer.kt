package ai.mindroid.voice

import ai.mindroid.core.voice.SpeechRecognizer
import ai.mindroid.core.voice.VoiceEvent
import ai.mindroid.core.voice.VoiceFailure
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.IOException

/**
 * Offline speech recognition with Vosk. Audio is read from the microphone in 100 ms chunks,
 * recognised on the phone and never stored or sent anywhere.
 *
 * @param modelDirectory the installed speech model for the chosen language, or null.
 */
class VoskSpeechRecognizer(
    context: Context,
    private val modelDirectory: () -> File?,
) : SpeechRecognizer {

    private val appContext = context.applicationContext
    private var cachedModel: Pair<String, Model>? = null

    @SuppressLint("MissingPermission") // Checked at the start of listen().
    override fun listen(): Flow<VoiceEvent> = flow {
        val directory = modelDirectory()
        if (directory == null) {
            emit(VoiceEvent.Failed(VoiceFailure.NoModel))
            return@flow
        }
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            emit(VoiceEvent.Failed(VoiceFailure.PermissionDenied))
            return@flow
        }
        val model = try {
            modelFor(directory)
        } catch (error: IOException) {
            emit(VoiceEvent.Failed(VoiceFailure.ModelLoadFailed))
            return@flow
        }

        val bufferBytes = maxOf(
            AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
            CHUNK_SAMPLES * 2 * 4,
        )
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            emit(VoiceEvent.Failed(VoiceFailure.MicrophoneUnavailable))
            return@flow
        }

        val recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
        val buffer = ShortArray(CHUNK_SAMPLES)
        val started = SystemClock.elapsedRealtime()
        var heardWords = false
        try {
            record.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                emit(VoiceEvent.Level(levelOf(buffer, read)))

                if (recognizer.acceptWaveForm(buffer, read)) {
                    // Vosk detected the end of an utterance.
                    val text = voskText(recognizer.result)
                    if (text.isNotEmpty()) {
                        emit(VoiceEvent.Final(text))
                        return@flow
                    }
                } else {
                    val partial = voskText(recognizer.partialResult)
                    if (partial.isNotEmpty()) {
                        heardWords = true
                        emit(VoiceEvent.Partial(partial))
                    }
                }

                val elapsed = SystemClock.elapsedRealtime() - started
                if ((!heardWords && elapsed > SILENCE_TIMEOUT_MILLIS) || elapsed > MAX_LISTEN_MILLIS) {
                    val text = voskText(recognizer.finalResult)
                    emit(if (text.isNotEmpty()) VoiceEvent.Final(text) else VoiceEvent.Failed(VoiceFailure.NothingHeard))
                    return@flow
                }
            }
        } finally {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
            record.release()
            recognizer.close()
        }
    }.flowOn(Dispatchers.IO)

    /** Loading a model takes about a second, so the last one stays in memory. */
    @Synchronized
    private fun modelFor(directory: File): Model {
        cachedModel?.let { (path, model) -> if (path == directory.path) return model else model.close() }
        return Model(directory.path).also { cachedModel = directory.path to it }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_SAMPLES = SAMPLE_RATE / 10
        const val SILENCE_TIMEOUT_MILLIS = 6_000L
        const val MAX_LISTEN_MILLIS = 15_000L
    }
}
