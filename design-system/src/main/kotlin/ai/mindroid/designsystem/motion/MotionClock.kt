package ai.mindroid.designsystem.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * One shared time source for every continuous animation (orb, ambient light, status halos).
 *
 * Why not one infinite transition per element: independent animations each request frames at the
 * display's full refresh rate (120 Hz on many phones) and invalidate on unaligned frames. A single
 * clock lets the whole screen redraw once per tick, at a rate chosen for the content:
 *  - 30 fps for slow ambient motion (indistinguishable from 120 fps at these speeds),
 *  - 60 fps while something needs it (an active orb state, a press),
 *  - and no frame requests at all when nothing on screen subscribes.
 *
 * Read [seconds] only inside draw or graphicsLayer lambdas so ticks skip recomposition and layout.
 */
@Stable
class MotionClock internal constructor() {

    private val time = mutableFloatStateOf(0f)

    /** Seconds since the clock started, wrapped every [WrapSeconds] to keep shader maths precise. */
    val seconds: Float get() = time.floatValue

    /** Total frames published. Diagnostics only (the orb lab shows the live frame rate). */
    var publishedFrames: Long = 0L
        private set

    internal var subscribers by mutableIntStateOf(0)
    internal var highRateSubscribers by mutableIntStateOf(0)

    internal fun publish(seconds: Float) {
        time.floatValue = seconds
        publishedFrames++
    }

    companion object {
        const val WrapSeconds = 3600f
    }
}

val LocalMotionClock = staticCompositionLocalOf<MotionClock> {
    error("No MotionClock provided. Wrap content in MindroidTheme.")
}

/**
 * Declares that the calling composable shows continuous motion. The shared clock runs while at
 * least one such composable is in the composition, at 60 fps if any of them asks for [highRate].
 */
@Composable
fun ContinuousMotion(highRate: Boolean = false) {
    val clock = LocalMotionClock.current
    DisposableEffect(clock, highRate) {
        clock.subscribers++
        if (highRate) clock.highRateSubscribers++
        onDispose {
            clock.subscribers--
            if (highRate) clock.highRateSubscribers--
        }
    }
}

@Composable
internal fun rememberMotionClock(lowFps: Int = 30, highFps: Int = 60): MotionClock {
    val clock = remember { MotionClock() }
    LaunchedEffect(clock, lowFps, highFps) {
        snapshotFlow { clock.subscribers > 0 }
            .distinctUntilChanged()
            .collectLatest { active ->
                if (!active) return@collectLatest
                // Resume from the last published time so motion never jumps after a pause.
                val resumeOffsetNanos = (clock.seconds * 1_000_000_000.0).toLong()
                val origin = withFrameNanos { it } - resumeOffsetNanos
                while (true) {
                    val frameNanos = withFrameNanos { it }
                    val elapsed = (frameNanos - origin) / 1_000_000_000.0
                    clock.publish((elapsed % MotionClock.WrapSeconds).toFloat())
                    val fps = if (clock.highRateSubscribers > 0) highFps else lowFps
                    // Sleep instead of waking on every vsync, then align to the next frame.
                    val sleepMillis = 1000L / fps - FRAME_SLACK_MILLIS
                    if (sleepMillis > 0) delay(sleepMillis)
                }
            }
    }
    return clock
}

private const val FRAME_SLACK_MILLIS = 6L
