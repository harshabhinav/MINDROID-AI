package ai.mindroid.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** 4 dp spacing grid. */
object MindroidSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp

    /** Horizontal inset of screen content. */
    val screen = 20.dp
}

object MindroidRadius {
    val sm = 12.dp
    val md = 18.dp
    val lg = 24.dp
    val xl = 32.dp
}

internal val MindroidMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(MindroidRadius.sm),
    medium = RoundedCornerShape(MindroidRadius.md),
    large = RoundedCornerShape(MindroidRadius.lg),
    extraLarge = RoundedCornerShape(MindroidRadius.xl),
)
