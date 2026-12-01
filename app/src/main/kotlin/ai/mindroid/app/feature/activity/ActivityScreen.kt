package ai.mindroid.app.feature.activity

import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.R
import ai.mindroid.app.feature.conversation.ConfirmDialog
import ai.mindroid.app.ui.TabScreen
import ai.mindroid.core.activity.ActivityEntry
import ai.mindroid.core.activity.ActivityKind
import ai.mindroid.core.activity.ActivityLog
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.designsystem.component.EmptyState
import ai.mindroid.designsystem.component.GhostButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.EntranceReveal
import ai.mindroid.designsystem.motion.ScrollReveal
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActivityUiState(
    val entries: List<ActivityEntry> = emptyList(),
    /** With history off nothing is recorded; the screen says so. */
    val recording: Boolean = true,
)

class ActivityViewModel(private val log: ActivityLog, settings: StateFlow<UserSettings>) : ViewModel() {

    val uiState: StateFlow<ActivityUiState> = combine(log.entries(), settings) { entries, current ->
        ActivityUiState(entries, recording = current.saveHistory)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityUiState())

    fun clear() {
        viewModelScope.launch { log.clear() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as MindroidApplication).container
                ActivityViewModel(container.storage.activity, container.settingsState)
            }
        }
    }
}

@Composable
fun ActivityRoute(viewModel: ActivityViewModel = viewModel(factory = ActivityViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ActivityScreen(state, onClear = viewModel::clear)
}

/** The transparent record of everything MINDROID did on the phone. */
@Composable
fun ActivityScreen(state: ActivityUiState = ActivityUiState(), onClear: () -> Unit = {}) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.activity_clear_title),
            body = stringResource(R.string.activity_clear_body),
            confirmLabel = stringResource(R.string.activity_clear),
            onConfirm = {
                confirmClear = false
                onClear()
            },
            onDismiss = { confirmClear = false },
        )
    }
    TabScreen(
        title = stringResource(R.string.activity_title),
        subtitle = stringResource(R.string.activity_subtitle),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = MindroidSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.recording) {
                Text(
                    text = stringResource(R.string.activity_not_recording),
                    style = MindroidTheme.typography.bodySmall,
                    color = MindroidTheme.colors.textSecondary,
                )
            }
            if (state.entries.isEmpty()) {
                EntranceReveal(index = 2) {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = MindroidSpacing.md, vertical = 8.dp),
                    ) {
                        EmptyState(
                            icon = MindroidIcons.Activity,
                            title = stringResource(R.string.activity_empty_title),
                            body = stringResource(R.string.activity_empty_body),
                        )
                    }
                }
            } else {
                state.entries.forEachIndexed { index, entry ->
                    ScrollReveal(delayMillis = (index * 40).coerceAtMost(240)) { ActivityCard(entry) }
                }
                GhostButton(text = stringResource(R.string.activity_clear), onClick = { confirmClear = true })
            }
        }
    }
}

@Composable
private fun ActivityCard(entry: ActivityEntry) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val icon = when (entry.kind) {
        ActivityKind.Command -> MindroidIcons.Bolt
        ActivityKind.ScreenAction -> MindroidIcons.ScanScreen
        ActivityKind.Task -> MindroidIcons.Layers
    }
    val kind = stringResource(
        when (entry.kind) {
            ActivityKind.Command -> R.string.activity_kind_command
            ActivityKind.ScreenAction -> R.string.activity_kind_screen
            ActivityKind.Task -> R.string.activity_kind_task
        },
    )
    GlassPanel(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, contentPadding = PaddingValues(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = if (entry.succeeded) colors.accent else colors.warning, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = kind + " · " + DateUtils.getRelativeTimeSpanString(entry.timestampMillis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                    style = typography.labelSmall,
                    color = colors.textTertiary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(if (entry.succeeded) R.string.activity_done else R.string.activity_not_done),
                    style = typography.labelSmall,
                    color = if (entry.succeeded) colors.accent else colors.warning,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(text = entry.title, style = typography.subtitle, color = colors.textPrimary)
            if (entry.detail.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(text = entry.detail, style = typography.bodySmall, color = colors.textSecondary)
            }
        }
    }
}
