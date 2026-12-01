package ai.mindroid.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/**
 * The official MINDROID palette: OBSIDIAN × TITANIUM × ARCTIC CYAN.
 *
 * Obsidian and graphite are the ground, titanium and platinum are the materials, and arctic
 * cyan is reserved for energy, focus and the AI itself. The identity contains no purple,
 * violet, lavender or magenta.
 */
object MindroidPalette {
    val ObsidianBlack = Color(0xFF090B0E)
    val DeepGraphite = Color(0xFF15191E)
    val ElevatedGraphite = Color(0xFF20252B)
    val TitaniumSilver = Color(0xFFBFC7CE)
    val PlatinumWhite = Color(0xFFF2F4F5)
    val ArcticCyan = Color(0xFF53DDF2)
    val MutedSteel = Color(0xFF68737E)
}

/**
 * Semantic colour roles. Components read roles, never raw values, so the dark (signature)
 * and light themes stay interchangeable.
 */
@Immutable
data class MindroidColors(
    val isDark: Boolean,
    /** Obsidian base of every screen. */
    val background: Color,
    /** Deep graphite: opaque raised surfaces such as sheets and dialogs. */
    val surface: Color,
    /** Elevated graphite: selected and raised controls. */
    val surfaceElevated: Color,
    /** Translucent glass fills, from subtle to strong. */
    val glassFill: Color,
    val glassFillStrong: Color,
    /** Glass edges: the lit (titanium) top edge and the shaded bottom edge. */
    val glassStroke: Color,
    val glassStrokeSubtle: Color,
    /** Arctic cyan: AI energy, focus and active states. Used with restraint. */
    val accent: Color,
    val onAccent: Color,
    /** Titanium silver: metal details, icons and secondary emphasis. */
    val titanium: Color,
    /** Platinum white: the brightest metal highlight. */
    val platinum: Color,
    /** Muted steel: tertiary details and quiet dividers. */
    val steel: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    /** Semantic status colours (no purple family). */
    val success: Color,
    val warning: Color,
    val error: Color,
    /** Ambient light pools drifting behind content: cool steel and a trace of cyan. */
    val ambientSteel: Color,
    val ambientCyan: Color,
    val scrim: Color,
)

val DarkMindroidColors = MindroidColors(
    isDark = true,
    background = MindroidPalette.ObsidianBlack,
    surface = MindroidPalette.DeepGraphite,
    surfaceElevated = MindroidPalette.ElevatedGraphite,
    glassFill = MindroidPalette.PlatinumWhite.copy(alpha = 0.04f),
    glassFillStrong = MindroidPalette.PlatinumWhite.copy(alpha = 0.075f),
    glassStroke = MindroidPalette.TitaniumSilver.copy(alpha = 0.24f),
    glassStrokeSubtle = MindroidPalette.TitaniumSilver.copy(alpha = 0.05f),
    accent = MindroidPalette.ArcticCyan,
    onAccent = MindroidPalette.ObsidianBlack,
    titanium = MindroidPalette.TitaniumSilver,
    platinum = MindroidPalette.PlatinumWhite,
    steel = MindroidPalette.MutedSteel,
    textPrimary = MindroidPalette.PlatinumWhite,
    textSecondary = Color(0xFFAEB7BF),
    textTertiary = MindroidPalette.MutedSteel,
    success = Color(0xFF4FE0B6),
    warning = Color(0xFFE9B062),
    error = Color(0xFFEF7A7A),
    ambientSteel = Color(0xFF3A4652),
    ambientCyan = Color(0xFF1B8FA5),
    scrim = MindroidPalette.ObsidianBlack.copy(alpha = 0.8f),
)

val LightMindroidColors = MindroidColors(
    isDark = false,
    background = MindroidPalette.PlatinumWhite,
    surface = Color.White,
    surfaceElevated = Color(0xFFE4E8EB),
    glassFill = Color.White.copy(alpha = 0.65f),
    glassFillStrong = Color.White.copy(alpha = 0.86f),
    glassStroke = Color.White,
    glassStrokeSubtle = MindroidPalette.ObsidianBlack.copy(alpha = 0.09f),
    // Arctic cyan deepened for contrast on light surfaces.
    accent = Color(0xFF0B8CA3),
    onAccent = Color.White,
    titanium = MindroidPalette.MutedSteel,
    platinum = Color.White,
    steel = Color(0xFF9AA3AC),
    textPrimary = MindroidPalette.ObsidianBlack,
    textSecondary = Color(0xFF3E464E),
    textTertiary = MindroidPalette.MutedSteel,
    success = Color(0xFF12A57E),
    warning = Color(0xFFB97A12),
    error = Color(0xFFC9454B),
    ambientSteel = MindroidPalette.TitaniumSilver,
    ambientCyan = Color(0xFF9FE8F5),
    scrim = MindroidPalette.ObsidianBlack.copy(alpha = 0.6f),
)

/** Maps MINDROID roles onto Material 3 so stock components (sheets, sliders, switches) match. */
internal fun MindroidColors.toMaterialColorScheme(): ColorScheme {
    val container = accent.copy(alpha = if (isDark) 0.18f else 0.12f).compositeOver(surface)
    val surfaceLow = glassFill.compositeOver(surface)
    val surfaceHigh = glassFillStrong.compositeOver(surface)
    return if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = container,
            onPrimaryContainer = accent,
            secondary = titanium,
            onSecondary = background,
            tertiary = accent,
            onTertiary = onAccent,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = background,
            surfaceContainerLow = surface,
            surfaceContainer = surfaceLow,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceElevated,
            outline = glassStroke,
            outlineVariant = glassStrokeSubtle,
            error = error,
            onError = background,
            scrim = scrim,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = container,
            onPrimaryContainer = accent,
            secondary = titanium,
            onSecondary = Color.White,
            tertiary = accent,
            onTertiary = onAccent,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surface,
            surfaceContainer = surfaceLow,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceElevated,
            outline = glassStrokeSubtle,
            outlineVariant = glassStrokeSubtle,
            error = error,
            onError = Color.White,
            scrim = scrim,
        )
    }
}
