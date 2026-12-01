package ai.mindroid.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Tactile press feedback: the element sinks quickly while pressed and springs back with a small
 * overshoot on release. Driven by [interactionSource], so it composes with any clickable.
 *
 * Implemented as a Modifier.Node: no recomposition per frame, only a layer property update.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.95f,
): Modifier = this then PressScaleElement(interactionSource, pressedScale)

private data class PressScaleElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float,
) : ModifierNodeElement<PressScaleNode>() {
    override fun create() = PressScaleNode(interactionSource, pressedScale)
    override fun update(node: PressScaleNode) = node.update(interactionSource, pressedScale)
}

private class PressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float,
) : Modifier.Node(), LayoutModifierNode {

    private val scale = Animatable(1f)
    private var collectJob: Job? = null

    override fun onAttach() = collectInteractions()

    fun update(source: InteractionSource, scaleWhenPressed: Float) {
        pressedScale = scaleWhenPressed
        if (source != interactionSource) {
            interactionSource = source
            collectJob?.cancel()
            collectInteractions()
        }
    }

    private fun collectInteractions() {
        collectJob = coroutineScope.launch {
            val activePresses = mutableListOf<PressInteraction.Press>()
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> activePresses += interaction
                    is PressInteraction.Release -> activePresses -= interaction.press
                    is PressInteraction.Cancel -> activePresses -= interaction.press
                }
                val pressed = activePresses.isNotEmpty()
                launch {
                    scale.animateTo(
                        targetValue = if (pressed) pressedScale else 1f,
                        animationSpec = if (pressed) {
                            spring(dampingRatio = 0.9f, stiffness = 1400f)
                        } else {
                            spring(dampingRatio = 0.42f, stiffness = 520f)
                        },
                    )
                }
            }
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val current = scale.value
                scaleX = current
                scaleY = current
            }
        }
    }
}
