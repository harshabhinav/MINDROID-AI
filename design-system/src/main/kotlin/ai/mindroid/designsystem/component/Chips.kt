package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.ContinuousMotion
import ai.mindroid.designsystem.motion.LocalMotionClock
import ai.mindroid.designsystem.motion.LocalReducedMotion
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** A tappable prompt suggestion. */
@Composable
fun SuggestionChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = MindroidIcons.Sparkle,
) {
    val colors = MindroidTheme.colors
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(interaction)
            .glassSurface(shape, rememberGlassFill(), rememberGlassStroke())
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.titanium),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = if (icon != null) 12.dp else 16.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(15.dp))
        }
        Text(
            text = text,
            style = MindroidTheme.typography.bodySmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class StatusTone { Positive, Neutral, Attention, Critical }

/**
 * Compact status indicator: a coloured dot and a short label. A [StatusTone.Positive] dot
 * breathes softly to signal a live, ready system.
 */
@Composable
fun StatusPill(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
    val colors = MindroidTheme.colors
    val dotColor = when (tone) {
        StatusTone.Positive -> colors.success
        StatusTone.Neutral -> colors.titanium
        StatusTone.Attention -> colors.warning
        StatusTone.Critical -> colors.error
    }
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val clickModifier = if (onClick != null) {
        Modifier
            .pressScale(interaction)
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.titanium),
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = onClick,
            )
    } else {
        Modifier.clip(shape)
    }
    Row(
        modifier = modifier
            .glassSurface(shape, rememberGlassFill(), rememberGlassStroke())
            .then(clickModifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        StatusDot(color = dotColor, breathing = tone == StatusTone.Positive)
        Text(
            text = text,
            style = MindroidTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, breathing: Boolean = false) {
    val animate = breathing && !LocalReducedMotion.current
    if (animate) ContinuousMotion()
    val clock = LocalMotionClock.current
    Canvas(modifier.size(14.dp)) {
        val t = if (animate) clock.seconds else 0f
        val pulse = if (animate) 0.5f + 0.5f * sin(t * 2f * PI.toFloat() / 2.4f) else 0.5f
        drawCircle(color.copy(alpha = 0.16f + 0.18f * pulse), radius = size.minDimension / 2f * (0.75f + 0.25f * pulse))
        drawCircle(color, radius = size.minDimension * 0.19f)
    }
}
