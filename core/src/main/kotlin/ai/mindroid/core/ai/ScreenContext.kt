package ai.mindroid.core.ai

/** A screenshot reduced for the vision model: packed RGB, three bytes per pixel, row by row. */
class ScreenImage(val width: Int, val height: Int, val rgb: ByteArray) {
    init {
        require(rgb.size == width * height * 3) { "Expected ${width * height * 3} bytes, got ${rgb.size}" }
    }
}

/** What MINDROID can do with an on-screen element. */
enum class ElementUse { Tap, Type, Scroll }

/** An element MINDROID could act on, numbered as in the outline ("#7"). */
data class ScreenElement(
    val id: Int,
    /** The text the user sees for it, or its description; may be empty for icon-only buttons. */
    val label: String,
    val uses: Set<ElementUse>,
)

/**
 * What was on the phone's screen when the user asked about it. Held in memory only, never saved:
 * the [outline] comes from Android's accessibility tree, the [image] (when the phone allows a
 * screenshot) is downscaled before it reaches the model.
 */
data class ScreenContext(
    /** Name of the app in the foreground, when known. */
    val appName: String?,
    /** Text and controls on screen, one per line, indented by nesting; actionable ones numbered. */
    val outline: String,
    val image: ScreenImage?,
    /** Why there is no image, for an honest note to the model and the user. */
    val imageUnavailableReason: ImageUnavailableReason? = null,
    val capturedAtMillis: Long,
    /** Package of the app on screen, so actions only run on that app. */
    val packageName: String? = null,
    /** Identifies this capture; element ids are only meaningful within it. */
    val snapshotId: Long = 0,
    val elements: List<ScreenElement> = emptyList(),
)

enum class ImageUnavailableReason {
    /** Screenshots through accessibility need Android 11. */
    AndroidVersion,
    /** The app marks its screen as secure (banking, passwords). */
    SecureWindow,
    Failed,
}

/** One action on the screen the user is looking at. */
sealed interface ScreenAction {
    data class Tap(val elementId: Int) : ScreenAction
    data class Type(val elementId: Int, val text: String) : ScreenAction
    data class Scroll(val down: Boolean) : ScreenAction
    data object Back : ScreenAction
    data object Home : ScreenAction
}

/** How an action went, checked by reading the screen again afterwards. */
sealed interface ScreenActionResult {
    /** Done; [changed] says whether the screen visibly changed. [after] is the new screen. */
    data class Done(val changed: Boolean, val after: ScreenContext?) : ScreenActionResult

    /** Text was typed and the field now shows it ([confirmed]) or not. */
    data class Typed(val confirmed: Boolean, val after: ScreenContext?) : ScreenActionResult

    /** The element is no longer on screen (the app moved on). */
    data object ElementGone : ScreenActionResult

    /** The app on screen is not the one the action was planned for. */
    data object WrongApp : ScreenActionResult

    /** Refused for safety: password fields, or MINDROID itself. */
    data object NotAllowed : ScreenActionResult

    /** The accessibility service is off. */
    data object ServiceOff : ScreenActionResult

    data object Failed : ScreenActionResult
}

/** Carries out screen actions through the accessibility service. */
fun interface ScreenActor {
    suspend fun perform(screen: ScreenContext, action: ScreenAction): ScreenActionResult
}
