package ai.mindroid.agent

import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenActor
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenReader
import ai.mindroid.core.ai.TaskEvent
import ai.mindroid.core.ai.TaskStopReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Which task steps must stop and ask the user. Anything that could send, pay, buy, delete, post
 * or call asks; so does a tap on a button with no name (an icon could be "Send"); and in payment
 * apps every step asks.
 */
object SafetyPolicy {
    private val sensitiveWords = listOf(
        "send", "pay", "payment", "buy", "purchase", "order", "checkout", "book", "delete", "remove",
        "uninstall", "transfer", "post", "publish", "share", "call", "confirm", "submit", "sign out",
        "log out", "logout", "reset", "erase", "allow", "accept", "install", "block", "report", "donate",
    )

    val paymentApps = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.mobikwik_new",
        "com.freecharge.android",
    )

    fun needsConfirmation(screen: ScreenContext, action: ScreenAction, label: String): Boolean {
        if (screen.packageName in paymentApps && action !is ScreenAction.Back) return true
        return when (action) {
            is ScreenAction.Tap -> label.isBlank() || isSensitive(label)
            is ScreenAction.Type, is ScreenAction.Scroll, ScreenAction.Back, ScreenAction.Home -> false
        }
    }

    internal fun isSensitive(label: String): Boolean {
        val text = label.lowercase()
        return sensitiveWords.any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(text) }
    }
}

/** How steps are put into words for the user; the app supplies localised text. */
interface TaskWords {
    /** The step about to happen, for a confirmation: "Tap “Send” in WhatsApp". */
    fun planned(action: ScreenAction, label: String, appName: String?): String

    /** What happened: "Tapped “Search”. The screen changed." */
    fun outcome(action: ScreenAction, label: String, appName: String?, result: ScreenActionResult): String
}

/**
 * Runs a multi-step task: read the screen, decide one step, ask first if it is sensitive, act,
 * check the result, repeat. Stops when the model says it is done or stuck, after [maxSteps], when
 * two steps in a row change nothing, when a step fails, or when the user declines or stops it
 * (cancelling the collector).
 */
class TaskRunner(
    private val decide: suspend (goal: String, screen: ScreenContext, done: List<String>) -> TaskDecision,
    private val reader: ScreenReader,
    private val actor: ScreenActor,
    private val phone: ActionExecutor,
    /** Asks the user about a sensitive step; true to go ahead. */
    private val confirm: suspend (description: String) -> Boolean,
    private val words: TaskWords,
    private val maxSteps: Int = MAX_STEPS,
) {

    fun run(goal: String): Flow<TaskEvent> = flow {
        val done = mutableListOf<String>()
        var unchanged = 0
        for (number in 1..maxSteps) {
            val screen = reader.read()
            if (screen == null) {
                emit(TaskEvent.Stopped(TaskStopReason.ScreenUnavailable))
                return@flow
            }
            val decision = try {
                decide(goal, screen, done)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                emit(TaskEvent.Stopped(TaskStopReason.ModelUnavailable))
                return@flow
            }
            when (decision) {
                is TaskDecision.Done -> {
                    emit(TaskEvent.Finished(decision.summary))
                    return@flow
                }
                TaskDecision.Stuck -> {
                    emit(TaskEvent.Stopped(TaskStopReason.Stuck))
                    return@flow
                }
                is TaskDecision.Phone -> {
                    val result = phone.execute(decision.action)
                    done += result.message
                    emit(TaskEvent.Step(number, result.message, result.succeeded))
                    if (!result.succeeded) {
                        emit(TaskEvent.Stopped(TaskStopReason.StepFailed, result.message))
                        return@flow
                    }
                    unchanged = 0
                    delay(APP_OPEN_SETTLE_MILLIS)
                }
                is TaskDecision.Act -> {
                    val label = labelOf(screen, decision.action)
                    if (SafetyPolicy.needsConfirmation(screen, decision.action, label) &&
                        !confirm(words.planned(decision.action, label, screen.appName))
                    ) {
                        emit(TaskEvent.Stopped(TaskStopReason.Declined, words.planned(decision.action, label, screen.appName)))
                        return@flow
                    }
                    val result = actor.perform(screen, decision.action)
                    val text = words.outcome(decision.action, label, screen.appName, result)
                    val succeeded = result is ScreenActionResult.Done || result is ScreenActionResult.Typed
                    done += text
                    emit(TaskEvent.Step(number, text, succeeded))
                    if (!succeeded) {
                        emit(TaskEvent.Stopped(TaskStopReason.StepFailed, text))
                        return@flow
                    }
                    val changed = (result as? ScreenActionResult.Done)?.changed ?: (result as ScreenActionResult.Typed).confirmed
                    unchanged = if (changed) 0 else unchanged + 1
                    if (unchanged >= MAX_UNCHANGED) {
                        emit(TaskEvent.Stopped(TaskStopReason.NoProgress))
                        return@flow
                    }
                }
            }
        }
        emit(TaskEvent.Stopped(TaskStopReason.StepLimit))
    }

    private fun labelOf(screen: ScreenContext, action: ScreenAction): String = when (action) {
        is ScreenAction.Tap -> screen.elements.firstOrNull { it.id == action.elementId }?.label.orEmpty()
        is ScreenAction.Type -> screen.elements.firstOrNull { it.id == action.elementId }?.label.orEmpty()
        else -> ""
    }

    companion object {
        const val MAX_STEPS = 10
        const val MAX_UNCHANGED = 2
        const val APP_OPEN_SETTLE_MILLIS = 1_500L
    }
}
