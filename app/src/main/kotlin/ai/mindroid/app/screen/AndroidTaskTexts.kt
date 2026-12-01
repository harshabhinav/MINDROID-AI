package ai.mindroid.app.screen

import ai.mindroid.agent.TaskWords
import ai.mindroid.app.R
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.TaskEvent
import ai.mindroid.core.ai.TaskStopReason
import android.content.Context

/** Task wording from the app's string resources. */
class AndroidTaskTexts(context: Context, private val actionTexts: AndroidScreenActionTexts) : TaskTexts, TaskWords {
    private val context = context.applicationContext

    override fun starting(): String = context.getString(R.string.task_starting)

    override fun notStarted(): String = context.getString(R.string.task_not_started)

    override fun ending(event: TaskEvent): String = when (event) {
        is TaskEvent.Finished -> context.getString(R.string.task_finished, event.summary)
        is TaskEvent.Stopped -> when (event.reason) {
            TaskStopReason.UserStopped -> context.getString(R.string.task_stopped_user)
            TaskStopReason.Declined -> context.getString(R.string.task_stopped_declined, event.detail.orEmpty())
            TaskStopReason.StepLimit -> context.getString(R.string.task_stopped_limit)
            TaskStopReason.NoProgress -> context.getString(R.string.task_stopped_no_progress)
            TaskStopReason.Stuck -> context.getString(R.string.task_stopped_stuck)
            TaskStopReason.ScreenUnavailable -> context.getString(R.string.task_stopped_screen)
            TaskStopReason.ModelUnavailable -> context.getString(R.string.task_stopped_model)
            TaskStopReason.StepFailed -> context.getString(R.string.task_stopped_failed)
        }
        is TaskEvent.Step -> event.description
    }

    override fun planned(action: ScreenAction, label: String, appName: String?): String {
        val app = appName ?: context.getString(R.string.screen_act_the_app)
        val name = label.ifBlank { context.getString(R.string.screen_act_unnamed) }
        return when (action) {
            is ScreenAction.Tap -> context.getString(R.string.screen_confirm_tap, name, app)
            is ScreenAction.Type -> context.getString(R.string.screen_confirm_type, action.text, name)
            is ScreenAction.Scroll -> context.getString(if (action.down) R.string.screen_confirm_scroll_down else R.string.screen_confirm_scroll_up, app)
            ScreenAction.Back -> context.getString(R.string.screen_confirm_back, app)
            ScreenAction.Home -> context.getString(R.string.screen_confirm_home)
        }
    }

    override fun outcome(action: ScreenAction, label: String, appName: String?, result: ScreenActionResult): String =
        actionTexts.result(PendingScreenAction(action, label, appName), result)
}
