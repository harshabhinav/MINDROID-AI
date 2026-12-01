package ai.mindroid.voice

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Loudness of 16-bit PCM samples as 0..1, for the listening orb. RMS in dBFS, mapped from
 * -55 dB (room tone) to -10 dB (loud speech close to the phone).
 */
internal fun levelOf(samples: ShortArray, count: Int): Float {
    if (count <= 0) return 0f
    var sum = 0.0
    for (i in 0 until count) {
        val sample = samples[i] / 32768.0
        sum += sample * sample
    }
    val rms = sqrt(sum / count)
    if (rms <= 1e-9) return 0f
    val decibels = 20.0 * log10(rms)
    return ((decibels - QUIET_DB) / (LOUD_DB - QUIET_DB)).toFloat().coerceIn(0f, 1f)
}

private const val QUIET_DB = -55.0
private const val LOUD_DB = -10.0

private val TextField = Regex("\"(text|partial)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

/**
 * Reads the recognised words from a Vosk result such as `{ "text" : "open youtube" }` or
 * `{ "partial" : "open you" }`. A tiny parser keeps this testable on the JVM.
 */
internal fun voskText(json: String): String {
    val raw = TextField.find(json)?.groupValues?.get(2) ?: return ""
    return raw.replace("\\\"", "\"").replace("\\\\", "\\").replace("\\n", " ").trim()
}
