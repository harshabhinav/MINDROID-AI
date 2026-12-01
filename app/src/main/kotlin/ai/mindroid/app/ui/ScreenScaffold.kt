package ai.mindroid.app.ui

import ai.mindroid.designsystem.component.FloatingNavigationBarClearance
import ai.mindroid.designsystem.motion.EntranceReveal
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Shared layout for tab screens: status-bar aware, scrollable, with a large expressive title
 * and room at the bottom so content clears the floating navigation bar.
 */
@Composable
fun TabScreen(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(top = 28.dp),
    ) {
        ScreenHeader(title = title, subtitle = subtitle)
        Spacer(Modifier.height(MindroidSpacing.xl))
        content()
        Spacer(Modifier.height(FloatingNavigationBarClearance + MindroidSpacing.md))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    Column(modifier.fillMaxWidth().padding(horizontal = MindroidSpacing.screen)) {
        EntranceReveal(index = 0) {
            Text(
                text = title,
                style = typography.display,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(Modifier.height(MindroidSpacing.xs))
        EntranceReveal(index = 1) {
            Text(text = subtitle, style = typography.body, color = colors.textSecondary)
        }
    }
}

/** Small uppercase section label above a group of content. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MindroidTheme.typography.overline,
        color = MindroidTheme.colors.titanium,
        modifier = modifier
            .padding(horizontal = MindroidSpacing.screen)
            .padding(bottom = MindroidSpacing.sm)
            .semantics { heading() },
    )
}
