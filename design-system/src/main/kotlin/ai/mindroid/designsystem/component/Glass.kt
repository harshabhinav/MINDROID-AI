package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.theme.MindroidRadius
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a glass surface: a translucent fill plus an edge that is lit along the top and fades
 * toward the bottom, as if light falls from above. The border is inset so it is never clipped.
 */
fun Modifier.glassSurface(
    shape: Shape,
    fill: Brush,
    stroke: Brush,
    strokeWidth: Dp = 1.dp,
): Modifier = drawWithCache {
    val strokePx = strokeWidth.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    val borderOutline = shape.createOutline(
        Size(size.width - strokePx, size.height - strokePx),
        layoutDirection,
        this,
    )
    onDrawBehind {
        drawOutline(outline, fill)
        translate(strokePx / 2f, strokePx / 2f) {
            drawOutline(borderOutline, stroke, style = Stroke(width = strokePx))
        }
    }
}

/** Glass fill for the current theme. [strong] is used for elements that carry text input. */
@Composable
fun rememberGlassFill(strong: Boolean = false): Brush {
    val colors = MindroidTheme.colors
    return remember(colors, strong) {
        val top = if (strong) colors.glassFillStrong else colors.glassFill
        Brush.verticalGradient(listOf(top, top.copy(alpha = top.alpha * 0.6f)))
    }
}

/** The lit-edge stroke for the current theme. */
@Composable
fun rememberGlassStroke(): Brush {
    val colors = MindroidTheme.colors
    return remember(colors) {
        Brush.verticalGradient(
            0f to colors.glassStroke,
            0.45f to colors.glassStrokeSubtle,
            1f to colors.glassStrokeSubtle.copy(alpha = colors.glassStrokeSubtle.alpha * 1.8f),
        )
    }
}

/** A glass panel. On the light theme it also casts a soft, neutral graphite shadow. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MindroidRadius.lg),
    strong: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(MindroidSpacing.md),
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MindroidTheme.colors
    val elevation = if (colors.isDark) Modifier else Modifier.shadow(
        elevation = 16.dp,
        shape = shape,
        ambientColor = colors.textPrimary.copy(alpha = 0.06f),
        spotColor = colors.textPrimary.copy(alpha = 0.12f),
    )
    Box(
        modifier = modifier
            .then(elevation)
            .glassSurface(shape, rememberGlassFill(strong), rememberGlassStroke())
            .clip(shape)
            .padding(contentPadding),
        content = content,
    )
}
