package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.theme.MindroidPalette
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private const val RING_TILT_DEGREES = -18f

/**
 * The MINDROID mark, the static form of the orb: a smoky glass sphere with an arctic-cyan
 * core and titanium rim, inside a brushed-titanium orbit. The orbit's far half is drawn behind
 * the sphere and its near half in front, so it wraps around in depth.
 */
@Composable
fun MindroidLogoMark(modifier: Modifier = Modifier) {
    val colors = MindroidTheme.colors
    Canvas(modifier.clearAndSetSemantics { }) {
        val c = center
        val r = size.minDimension * 0.27f
        val ringSize = Size(size.minDimension * 0.96f, size.minDimension * 0.3f)
        val ringTopLeft = Offset(c.x - ringSize.width / 2f, c.y - ringSize.height / 2f)
        val ringStroke = size.minDimension * 0.055f
        val ringBrush = Brush.horizontalGradient(
            listOf(MindroidPalette.MutedSteel, MindroidPalette.PlatinumWhite, MindroidPalette.TitaniumSilver),
            startX = ringTopLeft.x,
            endX = ringTopLeft.x + ringSize.width,
        )

        drawCircle(
            brush = Brush.radialGradient(
                listOf(colors.accent.copy(alpha = 0.3f), Color.Transparent),
                center = c,
                radius = r * 1.9f,
            ),
            radius = r * 1.9f,
            center = c,
        )
        rotate(RING_TILT_DEGREES, c) {
            drawArc(ringBrush, 180f, 180f, false, ringTopLeft, ringSize, alpha = 0.55f, style = Stroke(ringStroke, cap = StrokeCap.Round))
        }
        drawSphere(c, r, colors.accent)
        rotate(RING_TILT_DEGREES, c) {
            drawArc(ringBrush, 0f, 180f, false, ringTopLeft, ringSize, style = Stroke(ringStroke, cap = StrokeCap.Round))
            // A cyan spark travelling on the near side of the orbit.
            val angle = Math.toRadians(128.0)
            val spark = Offset(
                c.x + (ringSize.width / 2f) * cos(angle).toFloat(),
                c.y + (ringSize.height / 2f) * sin(angle).toFloat(),
            )
            drawCircle(colors.accent.copy(alpha = 0.35f), ringStroke * 2.2f, spark)
            drawCircle(MindroidPalette.PlatinumWhite, ringStroke * 0.9f, spark)
        }
    }
}

private fun DrawScope.drawSphere(c: Offset, r: Float, energy: Color) {
    // Smoky obsidian glass, lit from the upper left.
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(0xFF3A444D),
            0.55f to MindroidPalette.DeepGraphite,
            1f to MindroidPalette.ObsidianBlack,
            center = Offset(c.x - r * 0.35f, c.y - r * 0.4f),
            radius = r * 1.6f,
        ),
        radius = r,
        center = c,
    )
    // Arctic-cyan energy core.
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(0xFFE6FAFF),
            0.35f to energy,
            1f to Color.Transparent,
            center = c,
            radius = r * 0.66f,
        ),
        radius = r * 0.66f,
        center = c,
    )
    // Titanium rim.
    drawCircle(
        brush = Brush.radialGradient(
            0.74f to Color.Transparent,
            1f to MindroidPalette.TitaniumSilver.copy(alpha = 0.75f),
            center = c,
            radius = r,
        ),
        radius = r,
        center = c,
    )
    // Specular point.
    drawCircle(Color.White.copy(alpha = 0.85f), r * 0.09f, Offset(c.x - r * 0.4f, c.y - r * 0.44f))
}

/** "MINDROID AI" wordmark: Sora with wide tracking, brushed-metal letters and a cyan "AI". */
@Composable
fun MindroidWordmark(modifier: Modifier = Modifier) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val metal = remember(colors) { Brush.horizontalGradient(listOf(colors.textPrimary, colors.titanium)) }
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = "MINDROID AI" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "MINDROID", style = typography.wordmark.copy(brush = metal))
        Spacer(Modifier.width(6.dp))
        Text(
            text = "AI",
            style = typography.wordmark.copy(fontWeight = FontWeight.Light, letterSpacing = typography.wordmark.letterSpacing * 0.6f),
            color = colors.accent,
        )
    }
}
