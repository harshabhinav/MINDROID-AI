package ai.mindroid.app.feature.home

import ai.mindroid.app.R
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.designsystem.component.StatusPill
import ai.mindroid.designsystem.component.StatusTone
import ai.mindroid.designsystem.component.glassSurface
import ai.mindroid.designsystem.component.rememberGlassFill
import ai.mindroid.designsystem.component.rememberGlassStroke
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Opened by long-pressing the orb. Shows what the assistant can do on this phone right now.
 * Every status is real; capabilities that don't exist yet say so.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantControlsSheet(
    state: HomeUiState,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Opens fully: the content is short, a half-open state would only add a step.
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        scrimColor = colors.scrim,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MindroidSpacing.screen)
                .padding(bottom = MindroidSpacing.xl),
        ) {
            Text(text = stringResource(R.string.controls_title), style = typography.title, color = colors.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(text = stringResource(R.string.controls_subtitle), style = typography.bodySmall, color = colors.textSecondary)
            Spacer(Modifier.height(18.dp))
            CapabilityRow(
                icon = MindroidIcons.Models,
                label = R.string.controls_local_ai,
                status = aiStatusLong(state.aiStatus),
                tone = state.aiStatus.tone(),
            )
            CapabilityRow(
                icon = MindroidIcons.Waveform,
                label = R.string.controls_voice,
                status = stringResource(if (state.voiceAvailable) R.string.voice_ready else R.string.controls_not_installed),
                tone = if (state.voiceAvailable) StatusTone.Positive else StatusTone.Attention,
            )
            CapabilityRow(
                icon = MindroidIcons.ScanScreen,
                label = R.string.controls_screen,
                status = stringResource(R.string.controls_not_available),
                tone = StatusTone.Neutral,
            )
            CapabilityRow(
                icon = MindroidIcons.Layers,
                label = R.string.controls_floating,
                status = stringResource(R.string.controls_not_available),
                tone = StatusTone.Neutral,
            )
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                text = stringResource(R.string.home_open_settings),
                onClick = onOpenSettings,
                leadingIcon = MindroidIcons.Settings,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CapabilityRow(icon: ImageVector, @StringRes label: Int, status: String, tone: StatusTone) {
    val colors = MindroidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .glassSurface(CircleShape, rememberGlassFill(), rememberGlassStroke()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(label),
            style = MindroidTheme.typography.subtitle.copy(fontSize = 15.sp),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        StatusPill(text = status, tone = tone)
    }
}
