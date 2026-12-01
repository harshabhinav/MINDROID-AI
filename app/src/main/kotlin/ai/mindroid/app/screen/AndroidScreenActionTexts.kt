package ai.mindroid.app.screen

import ai.mindroid.app.R
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import android.content.Context

/** Screen-action messages from the app's string resources. */
class AndroidScreenActionTexts(context: Context) : ScreenActionTexts {
    private val context = context.applicationContext

    override fun disabled(): String = context.getString(R.string.screen_act_disabled)

    override fun cancelled(): String = context.getString(R.string.screen_act_cancelled)

    override fun result(pending: PendingScreenAction, result: ScreenActionResult): String {
        val label = pending.label.ifBlank { context.getString(R.string.screen_act_unnamed) }
        val app = pending.appName ?: context.getString(R.string.screen_act_the_app)
        return when (result) {
            is ScreenActionResult.Done -> done(pending.action, label, result.changed)
            is ScreenActionResult.Typed -> {
                val typed = (pending.action as? ScreenAction.Type)?.text.orEmpty()
                context.getString(if (result.confirmed) R.string.screen_act_typed else R.string.screen_act_typed_unconfirmed, typed, label)
            }
            ScreenActionResult.ElementGone -> context.getString(R.string.screen_act_gone, label)
            ScreenActionResult.WrongApp -> context.getString(R.string.screen_act_wrong_app, app)
            ScreenActionResult.NotAllowed -> context.getString(R.string.screen_act_not_allowed)
            ScreenActionResult.ServiceOff -> context.getString(R.string.screen_act_service_off)
            ScreenActionResult.Failed -> context.getString(R.string.screen_act_failed)
        }
    }

    private fun done(action: ScreenAction, label: String, changed: Boolean): String = when (action) {
        is ScreenAction.Tap -> context.getString(if (changed) R.string.screen_act_tapped else R.string.screen_act_tapped_no_change, label)
        is ScreenAction.Scroll -> context.getString(
            when {
                !changed -> R.string.screen_act_scroll_no_change
                action.down -> R.string.screen_act_scrolled_down
                else -> R.string.screen_act_scrolled_up
            },
        )
        ScreenAction.Back -> context.getString(R.string.screen_act_went_back)
        ScreenAction.Home -> context.getString(R.string.screen_act_went_home)
        is ScreenAction.Type -> context.getString(R.string.screen_act_typed, action.text, label)
    }
}
