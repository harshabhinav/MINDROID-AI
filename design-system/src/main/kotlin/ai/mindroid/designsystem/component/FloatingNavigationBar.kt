package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.motion.MindroidMotion
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

@Immutable
data class NavigationItem(val label: String, val icon: ImageVector)

/**
 * Floating glass navigation. The selection indicator is a single lit pill that springs between
 * tabs rather than each tab fading its own background.
 */
@Composable
fun FloatingNavigationBar(
    items: List<NavigationItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val shape = RoundedCornerShape(30.dp)
    // Denser than ordinary glass: content scrolls underneath and labels must stay legible.
    val fill = remember(colors) {
        Brush.verticalGradient(
            listOf(
                colors.surface.copy(alpha = 0.95f),
                colors.background.copy(alpha = 0.97f),
            ),
        )
    }
    val indicatorFill = remember(colors) {
        Brush.verticalGradient(listOf(colors.surfaceElevated, colors.surfaceElevated.copy(alpha = 0.65f)))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .glassSurface(shape, fill, rememberGlassStroke())
            .clip(shape)
            .padding(6.dp),
    ) {
        val slotWidth = maxWidth / items.size
        val indicatorOffset by animateDpAsState(
            targetValue = slotWidth * selectedIndex.coerceAtLeast(0),
            animationSpec = MindroidMotion.responsive(),
            label = "navIndicator",
        )
        if (selectedIndex >= 0) {
            Box(
                Modifier
                    .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .padding(horizontal = 3.dp)
                    .glassSurface(RoundedCornerShape(24.dp), indicatorFill, rememberGlassStroke())
                    .drawBehind {
                        // A small arctic-cyan status light under the selected tab.
                        val lightWidth = 16.dp.toPx()
                        val lightHeight = 2.dp.toPx()
                        val top = size.height - 6.dp.toPx()
                        drawRoundRect(
                            color = colors.accent.copy(alpha = 0.22f),
                            topLeft = Offset((size.width - lightWidth * 1.8f) / 2f, top - lightHeight),
                            size = Size(lightWidth * 1.8f, lightHeight * 3f),
                            cornerRadius = CornerRadius(lightHeight * 1.5f),
                        )
                        drawRoundRect(
                            color = colors.accent,
                            topLeft = Offset((size.width - lightWidth) / 2f, top),
                            size = Size(lightWidth, lightHeight),
                            cornerRadius = CornerRadius(lightHeight / 2f),
                        )
                    },
            )
        }
        Row(Modifier.fillMaxSize().selectableGroup()) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val tint by animateColorAsState(
                    targetValue = if (selected) colors.textPrimary else colors.textTertiary,
                    label = "navTint",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressScale(interaction, 0.9f)
                        .clip(RoundedCornerShape(24.dp))
                        .selectable(
                            selected = selected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(text = item.label, style = typography.labelSmall, color = tint, maxLines = 1)
                }
            }
        }
    }
}

/** Height the floating bar occupies, including its outer margin; add to scrolling content. */
val FloatingNavigationBarClearance = 68.dp + 12.dp * 2
