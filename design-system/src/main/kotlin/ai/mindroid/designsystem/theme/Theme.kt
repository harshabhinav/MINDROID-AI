package ai.mindroid.designsystem.theme

import ai.mindroid.designsystem.motion.LocalMotionClock
import ai.mindroid.designsystem.motion.LocalReducedMotion
import ai.mindroid.designsystem.motion.rememberMotionClock
import ai.mindroid.designsystem.motion.rememberSystemReducedMotion
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalMindroidColors = staticCompositionLocalOf { DarkMindroidColors }
private val LocalMindroidTypography = staticCompositionLocalOf { DefaultMindroidTypography }

/**
 * Root of the MINDROID visual system: colours, type, Material 3 mapping, reduced-motion
 * preference and the shared [ai.mindroid.designsystem.motion.MotionClock].
 *
 * Dark is the signature theme and the default.
 */
@Composable
fun MindroidTheme(
    darkTheme: Boolean = true,
    reducedMotion: Boolean = rememberSystemReducedMotion(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkMindroidColors else LightMindroidColors
    val typography = DefaultMindroidTypography
    val materialColors = remember(colors) { colors.toMaterialColorScheme() }
    val materialTypography = remember(typography) { typography.toMaterialTypography() }
    val motionClock = rememberMotionClock()

    CompositionLocalProvider(
        LocalMindroidColors provides colors,
        LocalMindroidTypography provides typography,
        LocalReducedMotion provides reducedMotion,
        LocalMotionClock provides motionClock,
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = materialTypography,
            shapes = MindroidMaterialShapes,
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.textPrimary, content = content)
        }
    }
}

object MindroidTheme {
    val colors: MindroidColors
        @Composable @ReadOnlyComposable get() = LocalMindroidColors.current

    val typography: MindroidTypography
        @Composable @ReadOnlyComposable get() = LocalMindroidTypography.current
}
