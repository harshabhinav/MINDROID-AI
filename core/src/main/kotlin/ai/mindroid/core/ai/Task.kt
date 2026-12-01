package ai.mindroid.core.ai

/** Reads the screen in front of the user right now (never MINDROID's own). Null if unavailable. */
fun interface ScreenReader {
    suspend fun read(): ScreenContext?
}

/** Why a task ended early. */
enum class TaskStopReason {
    /** The user pressed Stop or the accessibility button. */
    UserStopped,

    /** The user said no to a sensitive step. */
    Declined,

    /** The step limit was reached. */
    StepLimit,

    /** Steps stopped changing anything on screen. */
    NoProgress,

    /** The model could not work out a next step. */
    Stuck,

    /** Screen reading is switched off or the screen could not be read. */
    ScreenUnavailable,

    /** No usable language model. */
    ModelUnavailable,

    /** A step failed. */
    StepFailed,
}

/** Progress of a multi-step task, as the user is told about it. */
sealed interface TaskEvent {
    /** A step was carried out; [description] says what was done and what happened. */
    data class Step(val number: Int, val description: String, val succeeded: Boolean) : TaskEvent

    data class Finished(val summary: String) : TaskEvent

    data class Stopped(val reason: TaskStopReason, val detail: String? = null) : TaskEvent
}
