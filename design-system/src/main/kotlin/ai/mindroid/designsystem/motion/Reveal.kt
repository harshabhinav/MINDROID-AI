package ai.mindroid.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val ENTRANCE_BASE_DELAY_MILLIS = 70L

/**
 * Staggered entrance: content rises, scales up from 96.5 % and fades in, [index] steps after
 * the first element. With [play] false (or reduced motion) it appears without travel.
 */
@Composable
fun EntranceReveal(
    index: Int,
    modifier: Modifier = Modifier,
    play: Boolean = true,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    // Previews render a single static frame, so they show the settled state.
    val animate = play && !LocalInspectionMode.current
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value >= 1f) return@LaunchedEffect
        if (reduced) {
            progress.animateTo(1f, tween(MindroidMotion.DurationMedium))
        } else {
            delay(ENTRANCE_BASE_DELAY_MILLIS + index * MindroidMotion.StaggerStepMillis.toLong())
            progress.animateTo(1f, MindroidMotion.entrance())
        }
    }
    Box(
        modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            if (!reduced) {
                translationY = (1f - p) * 24.dp.toPx()
                val s = 0.965f + 0.035f * p
                scaleX = s
                scaleY = s
            }
        },
    ) {
        content()
    }
}

/**
 * Reveals content with a short rise and a slight 3D tilt the first time it scrolls into view.
 * Remembers across configuration changes so returning to a screen doesn't replay it.
 */
@Composable
fun ScrollReveal(
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    content: @Composable () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val inPreview = LocalInspectionMode.current
    var revealed by rememberSaveable { mutableStateOf(inPreview) }
    val progress = remember { Animatable(if (revealed) 1f else 0f) }
    LaunchedEffect(revealed) {
        if (!revealed || progress.value >= 1f) return@LaunchedEffect
        delay(delayMillis.toLong())
        if (reduced) {
            progress.animateTo(1f, tween(MindroidMotion.DurationMedium))
        } else {
            progress.animateTo(1f, MindroidMotion.entrance())
        }
    }
    Box(
        modifier
            .onGloballyPositioned { coordinates ->
                if (!revealed && coordinates.positionInWindow().y < windowHeight * 0.95f) {
                    revealed = true
                }
            }
            .graphicsLayer {
                val p = progress.value
                alpha = p.coerceIn(0f, 1f)
                if (!reduced) {
                    translationY = (1f - p) * 36.dp.toPx()
                    rotationX = (1f - p) * 10f
                    cameraDistance = 14f * density
                }
            },
    ) {
        content()
    }
}

/**
 * Text whose words rise into place one after another. Read by screen readers as a single
 * heading, not word by word.
 */
@Composable
fun RevealText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    startDelayMillis: Int = 0,
    play: Boolean = true,
) {
    val reduced = LocalReducedMotion.current
    val animate = play && !reduced && !LocalInspectionMode.current
    val words = remember(text) { text.split(' ').filter { it.isNotEmpty() } }
    val wordGap = with(LocalDensity.current) { (style.fontSize * 0.27f).toDp() }
    FlowRow(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = text
            heading()
        },
        horizontalArrangement = Arrangement.spacedBy(wordGap, Alignment.CenterHorizontally),
    ) {
        words.forEachIndexed { index, word ->
            val progress = remember(text, index) { Animatable(if (animate) 0f else 1f) }
            LaunchedEffect(progress) {
                if (progress.value >= 1f) return@LaunchedEffect
                delay(startDelayMillis + index * 75L)
                progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 170f))
            }
            Text(
                text = word,
                style = style,
                color = color,
                modifier = Modifier.graphicsLayer {
                    val p = progress.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * size.height * 0.55f
                },
            )
        }
    }
}
