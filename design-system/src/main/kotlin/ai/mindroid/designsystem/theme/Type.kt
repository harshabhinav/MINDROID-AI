package ai.mindroid.designsystem.theme

import ai.mindroid.designsystem.R
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Sora: geometric display face for headings and the wordmark.
 * Manrope: geometric-humanist text face, highly legible at small sizes.
 * Both ship as variable fonts (SIL OFL 1.1, licences in assets/licenses); each weight below
 * sets the font's `wght` axis.
 */
val SoraFontFamily = FontFamily(
    Font(R.font.sora, FontWeight.Light),
    Font(R.font.sora, FontWeight.Normal),
    Font(R.font.sora, FontWeight.Medium),
    Font(R.font.sora, FontWeight.SemiBold),
    Font(R.font.sora, FontWeight.Bold),
)

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope, FontWeight.Normal),
    Font(R.font.manrope, FontWeight.Medium),
    Font(R.font.manrope, FontWeight.SemiBold),
    Font(R.font.manrope, FontWeight.Bold),
)

/** MINDROID's type scale. Large expressive headings, quiet and readable supporting text. */
@Immutable
data class MindroidTypography(
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val subtitle: TextStyle,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val labelSmall: TextStyle,
    val overline: TextStyle,
    val wordmark: TextStyle,
)

val DefaultMindroidTypography = MindroidTypography(
    display = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.9).sp,
    ),
    headline = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 29.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    title = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
    ),
    subtitle = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    body = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    label = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
    overline = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.8.sp,
    ),
    wordmark = TextStyle(
        fontFamily = SoraFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 18.sp,
        letterSpacing = 3.4.sp,
    ),
)

/** Material 3 typography derived from the MINDROID scale, for stock components. */
internal fun MindroidTypography.toMaterialTypography(): Typography = Typography(
    displayLarge = display.copy(fontSize = 52.sp, lineHeight = 58.sp, letterSpacing = (-1.4).sp),
    displayMedium = display.copy(fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-1.1).sp),
    displaySmall = display,
    headlineLarge = headline.copy(fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = headline,
    headlineSmall = headline.copy(fontSize = 24.sp, lineHeight = 31.sp, letterSpacing = (-0.3).sp),
    titleLarge = title,
    titleMedium = subtitle,
    titleSmall = label,
    bodyLarge = body.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = body,
    bodySmall = bodySmall,
    labelLarge = label,
    labelMedium = labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = labelSmall,
)
