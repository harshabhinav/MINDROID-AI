package ai.mindroid.llm

/**
 * How many CPU threads the model may use right now. Normally two cores are left for the rest of
 * the phone (as in llama.cpp's Android example); when the phone is warm or saving battery, fewer
 * threads mean less heat and drain, at some cost in speed.
 */
object ThreadPolicy {
    /** android.os.PowerManager.THERMAL_STATUS_MODERATE: noticeable throttling. */
    const val THERMAL_MODERATE = 2

    fun threads(cores: Int, thermalStatus: Int, powerSave: Boolean): Int {
        val normal = (cores - 2).coerceIn(MIN_THREADS, MAX_THREADS)
        return if (powerSave || thermalStatus >= THERMAL_MODERATE) MIN_THREADS else normal
    }

    const val MIN_THREADS = 2
    const val MAX_THREADS = 4
}
