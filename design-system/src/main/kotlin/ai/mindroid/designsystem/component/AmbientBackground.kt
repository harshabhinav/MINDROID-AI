package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.motion.ContinuousMotion
import ai.mindroid.designsystem.motion.LocalMotionClock
import ai.mindroid.designsystem.motion.LocalReducedMotion
import ai.mindroid.designsystem.motion.MotionClock
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Obsidian base with slow, drifting pools of cool steel light and a restrained trace of
 * arctic cyan, like light falling across a dark machined surface.
 *
 * GPU cost is deliberately tiny: each light pool is drawn once into its own layer, and the
 * animation only changes layer transforms (translate/scale), read from the shared [MotionClock].
 * Nothing is re-rasterised per frame, and nothing moves at all under reduced motion.
 *
 * @param intensity read in the draw phase, so animating it never recomposes the background.
 */
@Composable
fun AmbientBackground(
    modifier: Modifier = Modifier,
    intensity: () -> Float = { 1f },
) {
    val colors = MindroidTheme.colors
    val reduced = LocalReducedMotion.current
    val clock = LocalMotionClock.current
    if (!reduced) ContinuousMotion()

    val baseWash = remember(colors) {
        Brush.verticalGradient(
            0f to colors.background,
            0.55f to colors.background,
            1f to colors.surface,
        )
    }
    Box(modifier.fillMaxSize().background(baseWash)) {
        LightPool(colors.ambientSteel, 0.42f, Offset(0.1f, 0.1f), 0.95f, Offset(0.07f, 0.05f), 23f, 0f, clock, reduced, intensity)
        LightPool(colors.ambientSteel, 0.3f, Offset(0.96f, 0.46f), 1.05f, Offset(0.06f, 0.07f), 29f, 1.7f, clock, reduced, intensity)
        LightPool(colors.ambientCyan, 0.1f, Offset(0.08f, 0.86f), 0.8f, Offset(0.05f, 0.03f), 31f, 3.1f, clock, reduced, intensity)
        LightPool(colors.ambientCyan, 0.07f, Offset(0.82f, 0.18f), 0.6f, Offset(0.04f, 0.03f), 37f, 4.4f, clock, reduced, intensity)
        Vignette(colors.background)
    }
}

@Composable
private fun BoxScope.LightPool(
    color: Color,
    alpha: Float,
    anchor: Offset,
    radiusFraction: Float,
    drift: Offset,
    periodSeconds: Float,
    phase: Float,
    clock: MotionClock,
    reduced: Boolean,
    intensity: () -> Float,
) {
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer {
                // Single draw op per layer: modulate alpha per op instead of an offscreen pass.
                compositingStrategy = CompositingStrategy.ModulateAlpha
                this.alpha = intensity().coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(anchor.x, anchor.y)
                if (!reduced) {
                    val w = 2f * PI.toFloat() / periodSeconds
                    val t = clock.seconds
                    translationX = size.width * drift.x * sin(t * w + phase)
                    translationY = size.height * drift.y * cos(t * w * 0.77f + phase)
                    val s = 1f + 0.07f * sin(t * w * 1.31f + phase * 2f)
                    scaleX = s
                    scaleY = s
                }
            }
            .drawBehind {
                val center = Offset(size.width * anchor.x, size.height * anchor.y)
                val radius = size.width * radiusFraction
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to color.copy(alpha = alpha),
                        0.45f to color.copy(alpha = alpha * 0.42f),
                        1f to Color.Transparent,
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            },
    )
}

@Composable
private fun BoxScope.Vignette(edge: Color) {
    Box(
        Modifier
            .matchParentSize()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0.55f to Color.Transparent,
                        1f to edge.copy(alpha = 0.7f),
                        center = Offset(size.width / 2f, size.height * 0.42f),
                        radius = size.maxDimension * 0.78f,
                    ),
                )
            },
    )
}
