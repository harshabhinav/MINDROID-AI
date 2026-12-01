package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A calm, centred empty state: haloed glass icon, title and an honest explanation. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(colors.accent.copy(alpha = 0.14f), Color.Transparent),
                            radius = size.minDimension,
                        ),
                        radius = size.minDimension,
                    )
                }
                .glassSurface(CircleShape, rememberGlassFill(strong = true), rememberGlassStroke()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(text = title, style = typography.title, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text = body, style = typography.body, color = colors.textSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            action()
        }
    }
}
