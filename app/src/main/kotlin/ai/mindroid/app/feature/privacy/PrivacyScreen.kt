package ai.mindroid.app.feature.privacy

import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.R
import ai.mindroid.app.feature.conversation.ConfirmDialog
import ai.mindroid.app.feature.home.aiStatusLong
import ai.mindroid.app.feature.settings.RowDivider
import ai.mindroid.app.system.AppFacts
import ai.mindroid.app.system.PermissionReport
import ai.mindroid.app.system.PermissionState
import ai.mindroid.app.ui.SectionLabel
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.ConversationStats
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.designsystem.component.GhostButton
import ai.mindroid.designsystem.component.GlassIconButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.designsystem.component.StatusPill
import ai.mindroid.designsystem.component.StatusTone
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.EntranceReveal
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import ai.mindroid.storage.LocalStorage
import ai.mindroid.storage.StorageUsage
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PrivacySnapshot(
    val requestsInternet: Boolean?,
    val networkBytes: Long?,
    val usage: StorageUsage,
    val stats: ConversationStats,
    val permissions: PermissionReport,
)

class PrivacyViewModel(
    private val storage: LocalStorage,
    private val settings: SettingsRepository,
    private val facts: AppFacts,
    val aiStatus: StateFlow<LocalAiStatus>,
) : ViewModel() {

    private val snapshotState = MutableStateFlow<PrivacySnapshot?>(null)
    val snapshot: StateFlow<PrivacySnapshot?> = snapshotState.asStateFlow()

    val saveHistory: StateFlow<Boolean> = settings.settings.map { it.saveHistory }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Re-measures everything. Called on resume, so returning from system settings is reflected. */
    fun refresh() {
        viewModelScope.launch {
            snapshotState.value = withContext(Dispatchers.IO) {
                PrivacySnapshot(
                    requestsInternet = facts.requestsInternet,
                    networkBytes = facts.networkBytesSinceBoot(),
                    usage = storage.usage(),
                    stats = storage.conversations.stats(),
                    permissions = facts.permissions(),
                )
            }
        }
    }

    fun setSaveHistory(enabled: Boolean) {
        viewModelScope.launch { settings.setSaveHistory(enabled) }
    }

    fun deleteConversations() {
        viewModelScope.launch {
            storage.conversations.deleteAll()
            refresh()
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            storage.clearAll()
            refresh()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as MindroidApplication).container
                PrivacyViewModel(container.storage, container.storage.settings, container.facts, container.localAiStatus)
            }
        }
    }
}

@Composable
fun PrivacyRoute(onBack: () -> Unit, viewModel: PrivacyViewModel = viewModel(factory = PrivacyViewModel.Factory)) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val saveHistory by viewModel.saveHistory.collectAsStateWithLifecycle()
    val aiStatus by viewModel.aiStatus.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    PrivacyScreen(
        snapshot = snapshot,
        aiStatus = aiStatus,
        saveHistory = saveHistory,
        onBack = onBack,
        onSaveHistoryChange = viewModel::setSaveHistory,
        onDeleteConversations = viewModel::deleteConversations,
        onClearAll = viewModel::clearAllData,
    )
}

@Composable
fun PrivacyScreen(
    snapshot: PrivacySnapshot?,
    aiStatus: LocalAiStatus,
    saveHistory: Boolean,
    onBack: () -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onDeleteConversations: () -> Unit,
    onClearAll: () -> Unit,
) {
    val colors = MindroidTheme.colors
    val context = LocalContext.current
    var confirmDeleteConversations by rememberSaveable { mutableStateOf(false) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }
    fun bytes(value: Long) = Formatter.formatShortFileSize(context, value)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = MindroidSpacing.xl),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(MindroidIcons.ArrowBack, stringResource(R.string.cd_back), onBack)
        }
        Column(Modifier.padding(horizontal = MindroidSpacing.screen)) {
            Text(stringResource(R.string.privacy_title), style = MindroidTheme.typography.display, color = colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.privacy_subtitle), style = MindroidTheme.typography.body, color = colors.textSecondary)
        }

        Spacer(Modifier.height(MindroidSpacing.xl))
        Panel(index = 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(MindroidIcons.Shield, contentDescription = null, tint = colors.accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.privacy_offline_title), style = MindroidTheme.typography.title, color = colors.textPrimary)
            }
            Spacer(Modifier.height(8.dp))
            FactRow(
                label = stringResource(R.string.settings_network),
                value = stringResource(
                    when (snapshot?.requestsInternet) {
                        true -> R.string.privacy_internet_models_only
                        false -> R.string.privacy_internet_none
                        null -> R.string.settings_unknown
                    },
                ),
            )
            RowDivider()
            FactRow(
                label = stringResource(R.string.privacy_traffic),
                value = snapshot?.networkBytes?.let { bytes(it) } ?: stringResource(R.string.settings_unknown),
            )
            RowDivider()
            FactRow(label = stringResource(R.string.privacy_processing), value = aiStatusLong(aiStatus))
        }

        Spacer(Modifier.height(MindroidSpacing.lg))
        SectionLabel(stringResource(R.string.privacy_storage))
        Panel(index = 2) {
            val usage = snapshot?.usage
            val stats = snapshot?.stats
            FactRow(
                label = stringResource(R.string.privacy_storage_conversations),
                value = if (usage != null && stats != null) {
                    pluralStringResource(R.plurals.privacy_conversations, stats.conversations, bytes(usage.conversationsBytes), stats.conversations)
                } else {
                    "…"
                },
            )
            RowDivider()
            FactRow(stringResource(R.string.privacy_storage_models), usage?.let { bytes(it.modelsBytes) } ?: "…")
            RowDivider()
            FactRow(stringResource(R.string.privacy_storage_cache), usage?.let { bytes(it.cacheBytes) } ?: "…")
            RowDivider()
            FactRow(stringResource(R.string.privacy_storage_total), usage?.let { bytes(it.totalBytes) } ?: "…")
        }

        Spacer(Modifier.height(MindroidSpacing.lg))
        SectionLabel(stringResource(R.string.privacy_permissions))
        Panel(index = 3) {
            val permissions = snapshot?.permissions
            PermissionRow(MindroidIcons.Mic, stringResource(R.string.privacy_permission_microphone), permissions?.microphone)
            RowDivider()
            PermissionRow(MindroidIcons.ScanScreen, stringResource(R.string.controls_screen), permissions?.screenControl)
            RowDivider()
            PermissionRow(MindroidIcons.Layers, stringResource(R.string.privacy_permission_overlay), permissions?.overlay)
            RowDivider()
            PermissionRow(MindroidIcons.Lock, stringResource(R.string.privacy_permission_internet), permissions?.internet)
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = stringResource(R.string.privacy_manage_permissions),
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            )
        }

        Spacer(Modifier.height(MindroidSpacing.lg))
        SectionLabel(stringResource(R.string.privacy_controls))
        Panel(index = 4) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_save_history), style = MindroidTheme.typography.subtitle.copy(fontSize = 15.sp), color = colors.textPrimary)
                    Text(stringResource(R.string.settings_save_history_body), style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = saveHistory,
                    onCheckedChange = onSaveHistoryChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = colors.textTertiary,
                        uncheckedTrackColor = colors.glassFill,
                        uncheckedBorderColor = colors.glassStroke,
                    ),
                )
            }
            RowDivider()
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = stringResource(R.string.history_delete_all),
                onClick = { confirmDeleteConversations = true },
                leadingIcon = MindroidIcons.Trash,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            GhostButton(
                text = stringResource(R.string.privacy_clear_all),
                onClick = { confirmClearAll = true },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }

    if (confirmDeleteConversations) {
        ConfirmDialog(
            title = stringResource(R.string.history_delete_all),
            body = stringResource(R.string.history_delete_all_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDeleteConversations = false
                onDeleteConversations()
            },
            onDismiss = { confirmDeleteConversations = false },
        )
    }
    if (confirmClearAll) {
        ConfirmDialog(
            title = stringResource(R.string.privacy_clear_all),
            body = stringResource(R.string.privacy_clear_all_body),
            confirmLabel = stringResource(R.string.privacy_clear_confirm),
            onConfirm = {
                confirmClearAll = false
                onClearAll()
            },
            onDismiss = { confirmClearAll = false },
        )
    }
}

@Composable
private fun Panel(index: Int, content: @Composable ColumnScope.() -> Unit) {
    EntranceReveal(index = index, modifier = Modifier.padding(horizontal = MindroidSpacing.screen)) {
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = MindroidSpacing.md, vertical = 12.dp),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    val colors = MindroidTheme.colors
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MindroidTheme.typography.bodySmall, color = colors.textTertiary, modifier = Modifier.weight(0.42f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = MindroidTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(0.58f))
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, label: String, state: PermissionState?) {
    val colors = MindroidTheme.colors
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, style = MindroidTheme.typography.subtitle.copy(fontSize = 15.sp), color = colors.textPrimary, modifier = Modifier.weight(1f))
        when (state) {
            PermissionState.NotRequested -> StatusPill(stringResource(R.string.privacy_not_requested), StatusTone.Neutral)
            PermissionState.Granted -> StatusPill(stringResource(R.string.privacy_granted), StatusTone.Positive)
            PermissionState.NotGranted -> StatusPill(stringResource(R.string.privacy_not_granted), StatusTone.Attention)
            null -> Unit
        }
    }
}
