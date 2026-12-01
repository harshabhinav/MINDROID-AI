package ai.mindroid.app.screen

import ai.mindroid.agent.TaskRunner
import ai.mindroid.core.ai.TaskEvent

/** How a task's start and end are put into words; from resources, faked in tests. */
interface TaskTexts {
    /** Shown while the first step is being worked out. */
    fun starting(): String

    /** The last line of a task's reply: what was achieved, or why it stopped. */
    fun ending(event: TaskEvent): String

    /** Said when the user declines to start a task. */
    fun notStarted(): String
}

/** Everything a conversation needs to run multi-step tasks, for one constructor slot. */
data class TaskControl(
    /** Cheap check that a request chains several actions. */
    val looksLikeTask: (String) -> Boolean,
    /** "Act on screen" is on and screen reading is running. */
    val available: () -> Boolean,
    /** A runner whose sensitive steps are confirmed through [confirm]. */
    val newRunner: (confirm: suspend (String) -> Boolean) -> TaskRunner,
    val texts: TaskTexts,
    /** Progress over the app being operated, where the user is looking. */
    val notify: (String) -> Unit,
    /** Brings MINDROID back to this conversation, to ask about a sensitive step. */
    val bringToFront: (conversationId: Long) -> Unit,
    /** While a task runs, the accessibility button calls this to stop it. */
    val setStopHandler: ((() -> Boolean)?) -> Unit,
)
