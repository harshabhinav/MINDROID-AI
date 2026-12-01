package ai.mindroid.designsystem.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * The MINDROID motion language: spring physics for anything the user touches, emphasized
 * easing for anything that enters, and short, quiet exits.
 */
object MindroidMotion {
    const val DurationShort = 160
    const val DurationMedium = 300
    const val DurationLong = 480

    /** Delay between consecutive elements in a staggered entrance. */
    const val StaggerStepMillis = 55

    /** Content arriving on screen: fast start, long gentle settle. */
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Content leaving the screen. */
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Layout and state changes: no visible overshoot. */
    fun <T> gentle(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 320f)

    /** Selection indicators and toggles: quick, slight settle. */
    fun <T> responsive(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 520f)

    /** Entrances: soft, with a whisper of overshoot. */
    fun <T> entrance(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 210f)
}
