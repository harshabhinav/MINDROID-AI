package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.theme.MindroidPalette
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Circular glass button for secondary, icon-only actions. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    tint: Color = MindroidTheme.colors.textSecondary,
) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interaction, 0.9f)
            .glassSurface(CircleShape, rememberGlassFill(), rememberGlassStroke())
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.titanium),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Circular arctic-cyan button: the single action that hands work to the AI (send). */
@Composable
fun AccentIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val fill = remember(colors) {
        Brush.verticalGradient(listOf(lerp(colors.accent, colors.platinum, 0.25f), colors.accent))
    }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interaction, 0.88f)
            .clip(CircleShape)
            .background(fill)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.onAccent),
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = colors.onAccent, modifier = Modifier.size(20.dp))
    }
}

/**
 * Pill-shaped primary button in brushed titanium: platinum-to-titanium metal with obsidian
 * text on the dark theme, polished graphite with platinum text on the light theme.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false,
) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val metal = remember(colors) {
        if (colors.isDark) {
            Brush.verticalGradient(listOf(colors.platinum, colors.titanium))
        } else {
            Brush.verticalGradient(listOf(MindroidPalette.ElevatedGraphite, colors.textPrimary))
        }
    }
    val content = if (colors.isDark) colors.background else colors.platinum
    Row(
        modifier = modifier
            .pressScale(interaction)
            .clip(shape)
            .background(metal)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = content),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (compact) 16.dp else 22.dp, vertical = if (compact) 9.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        }
        Text(text = text, style = MindroidTheme.typography.label, color = content)
    }
}

/** Text-only button for low-emphasis actions such as "Dismiss". */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.titanium),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(text = text, style = MindroidTheme.typography.label, color = colors.textSecondary)
    }
}
