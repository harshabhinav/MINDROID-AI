package ai.mindroid.designsystem.orb

import ai.mindroid.designsystem.R
import ai.mindroid.designsystem.motion.ContinuousMotion
import ai.mindroid.designsystem.motion.LocalMotionClock
import ai.mindroid.designsystem.motion.LocalReducedMotion
import ai.mindroid.designsystem.theme.MindroidTheme
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.sin

private const val SETTLE_MILLIS = 1800L
private const val FLOAT_PERIOD_SECONDS = 6.5f
private const val BREATH_PERIOD_SECONDS = 4.8f
private const val BREATH_AMOUNT = 0.016f
private val FloatDistance = 5.dp

/**
 * The MINDROID orb: a living 3D sphere with energy rings, orbiting particles and state-specific
 * effects. The body is an AGSL shader on Android 13+ and layered Canvas gradients below.
 *
 * Every frame runs in the draw phase only. Time comes from the shared motion clock (30 fps idle,
 * 60 fps while active or settling) and is read inside the Canvas, so animation never triggers
 * recomposition or layout.
 *
 * @param audioLevel microphone level 0..1, read every frame (drives the listening state).
 * @param progress task progress 0..1, or null for an indeterminate executing state.
 * @param onTap activates voice input.
 * @param onLongPress opens assistant controls.
 * @param animate false freezes the orb on its current frame and stops requesting frames
 *  (e.g. while it is scrolled out of view).
 */
@Composable
fun AiOrb(
    state: OrbState,
    modifier: Modifier = Modifier,
    audioLevel: () -> Float = { 0f },
    progress: () -> Float? = { null },
    onTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    animate: Boolean = true,
    renderer: OrbRenderer = OrbRenderer.Auto,
    contentDescription: String = stringResource(R.string.orb_content_description),
    stateDescription: String = orbStateLabel(state),
) {
    val reduced = LocalReducedMotion.current
    val clock = LocalMotionClock.current
    val isDark = MindroidTheme.colors.isDark
    val animator = remember(reduced) { OrbAnimator(particleCount = if (reduced) 20 else 44) }
    val shaderRenderer = remember(renderer) {
        if (renderer == OrbRenderer.Auto && Build.VERSION.SDK_INT >= 33) OrbShaderRenderer.createOrNull() else null
    }
    val scratch = remember { OrbScratch() }

    var pressed by remember { mutableStateOf(false) }
    var settling by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        settling = true
        delay(SETTLE_MILLIS)
        settling = false
    }
    if (animate) {
        ContinuousMotion(highRate = !reduced && (state != OrbState.Idle || pressed || settling))
    }

    val haptics = LocalHapticFeedback.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val tapLabel = stringResource(R.string.orb_action_talk)
    val longPressLabel = stringResource(R.string.orb_action_controls)

    Canvas(
        modifier = modifier
            .semantics {
                this.contentDescription = contentDescription
                this.stateDescription = stateDescription
                role = Role.Button
                if (onTap != null) {
                    onClick(label = tapLabel) {
                        onTap()
                        true
                    }
                }
                if (onLongPress != null) {
                    onLongClick(label = longPressLabel) {
                        onLongPress()
                        true
                    }
                }
            }
            .pointerInput(animator) {
                detectTapGestures(
                    onPress = { position ->
                        val radius = minOf(size.width, size.height) / 2f / ORB_EXTENT
                        animator.touchAt(
                            (position.x - size.width / 2f) / radius,
                            -(position.y - size.height / 2f) / radius,
                        )
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = {
                        currentOnTap?.let { action ->
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            action()
                        }
                    },
                    onLongPress = {
                        currentOnLongPress?.let { action ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            action()
                        }
                    },
                )
            },
    ) {
        animator.advance(clock.seconds, state, audioLevel(), progress(), pressed, reduced)

        val baseRadius = size.minDimension / 2f / ORB_EXTENT
        val time = animator.ambientTime
        val floatAmount = animator.floatAmount.value
        val floatOffset = sin(time * TWO_PI / FLOAT_PERIOD_SECONDS) * FloatDistance.toPx() * floatAmount
        val breath = 1f + BREATH_AMOUNT * sin(time * TWO_PI / BREATH_PERIOD_SECONDS) * floatAmount
        val radius = baseRadius * animator.scale.value * animator.press.value * breath
        val center = Offset(
            size.width / 2f + animator.shake.value * baseRadius * 0.6f,
            size.height / 2f + floatOffset,
        )

        drawOrbGlow(animator, center, radius, isDark)
        animator.particles.project(
            centerX = center.x,
            centerY = center.y,
            radiusPx = radius,
            clock = animator.particleClock,
            spread = animator.particleSpread.value * (1f + 0.22f * animator.audio * animator.listen.value),
            breatheTime = time,
        )
        drawParticles(animator, front = false)
        drawRings(animator, center, radius, front = false, scratch = scratch)
        // The renderer only exists on API 33+; the explicit check lets lint verify that.
        if (shaderRenderer != null && Build.VERSION.SDK_INT >= 33) {
            shaderRenderer.update(animator, center, radius)
            val half = radius * 1.16f
            drawRect(
                brush = shaderRenderer.brush,
                topLeft = Offset(center.x - half, center.y - half),
                size = Size(half * 2f, half * 2f),
            )
        } else {
            drawOrbBodyFallback(animator, center, radius, scratch.clipPath)
        }
        drawRings(animator, center, radius, front = true, scratch = scratch)
        drawParticles(animator, front = true)
        drawListeningWaves(animator, center, radius, scratch.wavePath)
        drawScanWaves(animator, center, radius)
        drawProgressRing(animator, center, radius)
        drawCompletionPulse(animator, center, radius)
    }
}

/** Whether the AGSL renderer is available on this device. */
@ChecksSdkIntAtLeast(api = 33)
fun isOrbShaderSupported(): Boolean = Build.VERSION.SDK_INT >= 33

@Composable
@ReadOnlyComposable
private fun orbStateLabel(state: OrbState): String = stringResource(
    when (state) {
        OrbState.Idle -> R.string.orb_state_idle
        OrbState.Listening -> R.string.orb_state_listening
        OrbState.Thinking -> R.string.orb_state_thinking
        OrbState.Observing -> R.string.orb_state_observing
        OrbState.Executing -> R.string.orb_state_executing
        OrbState.Completed -> R.string.orb_state_completed
        OrbState.Error -> R.string.orb_state_error
    },
)
