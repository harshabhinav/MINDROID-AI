package ai.mindroid.app.screen

import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenActor
import ai.mindroid.core.ai.ScreenContext

/** An action waiting for the user's go-ahead, with what the confirmation card shows. */
data class PendingScreenAction(
    val action: ScreenAction,
    /** The element's label as the user sees it; empty for scroll, back and home. */
    val label: String,
    val appName: String?,
    /** What the user asked, for the activity log. */
    val request: String = "",
)

/** The messages a screen action produces; worded by the app's resources, faked in tests. */
interface ScreenActionTexts {
    /** "Act on screen" is off. */
    fun disabled(): String

    fun cancelled(): String

    fun result(pending: PendingScreenAction, result: ScreenActionResult): String
}

/** Everything a screen conversation needs to act on the screen, gathered for one constructor slot. */
class ScreenControl(
    /** Plans one action for [request] on [screen], or null when it should be answered instead. */
    val plan: suspend (request: String, screen: ScreenContext) -> ScreenAction?,
    val actor: ScreenActor,
    /** Whether the user has switched on "Act on screen". */
    val allowed: () -> Boolean,
    /** Cheap check that a message asks for something to be done on screen. */
    val looksLikeAction: (String) -> Boolean,
    val texts: ScreenActionTexts,
    /** Shows the outcome over the other app, where the user now is. */
    val notify: (String) -> Unit,
)
