package ai.mindroid.app.feature.settings

import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.R
import ai.mindroid.app.diagnostics.ProblemReport
import ai.mindroid.app.diagnostics.ProblemReports
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import ai.mindroid.accessibility.ScreenAssist
import ai.mindroid.app.feature.conversation.ConfirmDialog
import ai.mindroid.app.feature.home.aiStatusLong
import ai.mindroid.app.system.AppFacts
import ai.mindroid.app.ui.SectionLabel
import ai.mindroid.app.ui.TabScreen
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.models.ModelAsset
import ai.mindroid.core.settings.MotionPreference
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.core.settings.ThemeMode
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.pressScale
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.EntranceReveal
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository,
    val aiStatus: StateFlow<LocalAiStatus>,
    val facts: AppFacts,
    /** The offline speech model voice input uses, if one is installed. */
    val activeVoiceModel: StateFlow<ModelAsset?>,
    /** True while MINDROID's accessibility service (screen reading) is switched on. */
    val screenReading: StateFlow<Boolean> = ScreenAssist.enabled,
    private val problemReports: ProblemReports? = null,
) : ViewModel() {

    private val problemState = MutableStateFlow<ProblemReport?>(null)

    /** The last unexpected stop, if any. */
    val problem: StateFlow<ProblemReport?> = problemState.asStateFlow()

    init {
        viewModelScope.launch { problemState.value = withContext(Dispatchers.IO) { problemReports?.latest() } }
    }

    fun clearProblem() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { problemReports?.clear() }
            problemState.value = null
        }
    }


    val settings: StateFlow<UserSettings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setReducedMotion(reduced: Boolean) {
        viewModelScope.launch { repository.setMotion(if (reduced) MotionPreference.Reduced else MotionPreference.System) }
    }

    fun setSaveHistory(enabled: Boolean) {
        viewModelScope.launch { repository.setSaveHistory(enabled) }
    }

    fun setSpeakReplies(enabled: Boolean) {
        viewModelScope.launch { repository.setSpeakReplies(enabled) }
    }

    fun setActOnScreen(enabled: Boolean) {
        viewModelScope.launch { repository.setActOnScreen(enabled) }
    }

    fun setFloatingAssistant(enabled: Boolean) {
        viewModelScope.launch { repository.setFloatingAssistant(enabled) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as MindroidApplication).container
                val app = this[APPLICATION_KEY] as MindroidApplication
                SettingsViewModel(
                    repository = container.storage.settings,
                    aiStatus = container.localAiStatus,
                    facts = container.facts,
                    activeVoiceModel = container.activeVoiceModel,
                    problemReports = app.problemReports,
                )
            }
        }
    }
}

@Composable
fun SettingsRoute(
    onOpenOrbLab: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenModels: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val aiStatus by viewModel.aiStatus.collectAsStateWithLifecycle()
    val voiceModel by viewModel.activeVoiceModel.collectAsStateWithLifecycle()
    val screenReading by viewModel.screenReading.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScreen(
        settings = settings,
        aiStatus = aiStatus,
        versionName = viewModel.facts.versionName,
        requestsInternet = viewModel.facts.requestsInternet,
        debuggable = viewModel.facts.isDebuggable,
        onThemeChange = viewModel::setTheme,
        onReducedMotionChange = viewModel::setReducedMotion,
        onSaveHistoryChange = viewModel::setSaveHistory,
        onOpenPrivacy = onOpenPrivacy,
        onOpenModels = onOpenModels,
        onOpenOrbLab = onOpenOrbLab,
        voiceModelName = voiceModel?.name,
        onSpeakRepliesChange = viewModel::setSpeakReplies,
        screenReadingOn = screenReading,
        onActOnScreenChange = viewModel::setActOnScreen,
        onFloatingAssistantChange = viewModel::setFloatingAssistant,
        problem = problem,
        onCopyProblem = { report ->
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("MINDROID problem report", report.details))
            // Android 13+ confirms copies itself.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.problem_copied, Toast.LENGTH_SHORT).show()
            }
        },
        onClearProblem = viewModel::clearProblem,
        onOpenAccessibilitySettings = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
    )
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    aiStatus: LocalAiStatus,
    versionName: String?,
    requestsInternet: Boolean?,
    debuggable: Boolean,
    onThemeChange: (ThemeMode) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenOrbLab: () -> Unit,
    voiceModelName: String? = null,
    onSpeakRepliesChange: (Boolean) -> Unit = {},
    screenReadingOn: Boolean = false,
    onOpenAccessibilitySettings: () -> Unit = {},
    onActOnScreenChange: (Boolean) -> Unit = {},
    onFloatingAssistantChange: (Boolean) -> Unit = {},
    problem: ProblemReport? = null,
    onCopyProblem: (ProblemReport) -> Unit = {},
    onClearProblem: () -> Unit = {},
) {
    var explainFloating by rememberSaveable { mutableStateOf(false) }
    if (explainFloating) {
        ConfirmDialog(
            title = stringResource(R.string.floating_setup_title),
            body = stringResource(R.string.floating_setup_body),
            confirmLabel = stringResource(R.string.floating_setup_confirm),
            onConfirm = {
                explainFloating = false
                onFloatingAssistantChange(true)
                // The orb is drawn by the screen-reading service, so it needs that switched on.
                if (!screenReadingOn) onOpenAccessibilitySettings()
            },
            onDismiss = { explainFloating = false },
        )
    }
    var explainScreenReading by rememberSaveable { mutableStateOf(false) }
    var explainActing by rememberSaveable { mutableStateOf(false) }
    if (explainActing) {
        ConfirmDialog(
            title = stringResource(R.string.act_setup_title),
            body = stringResource(R.string.act_setup_body),
            confirmLabel = stringResource(R.string.act_setup_confirm),
            onConfirm = {
                explainActing = false
                onActOnScreenChange(true)
            },
            onDismiss = { explainActing = false },
        )
    }
    if (explainScreenReading) {
        ConfirmDialog(
            title = stringResource(R.string.screen_setup_title),
            body = stringResource(R.string.screen_setup_body),
            confirmLabel = stringResource(R.string.screen_setup_confirm),
            onConfirm = {
                explainScreenReading = false
                onOpenAccessibilitySettings()
            },
            onDismiss = { explainScreenReading = false },
        )
    }
    TabScreen(
        title = stringResource(R.string.settings_title),
        subtitle = stringResource(R.string.settings_subtitle),
    ) {
        SettingsSection(R.string.settings_appearance, index = 2) {
            Text(
                text = stringResource(R.string.settings_theme),
                style = MindroidTheme.typography.subtitle.copy(fontSize = 15.sp),
                color = MindroidTheme.colors.textPrimary,
                modifier = Modifier.padding(top = 10.dp, bottom = 10.dp),
            )
            ThemeSelector(settings.themeMode, onThemeChange)
            Spacer(Modifier.height(12.dp))
        }
        SettingsSection(R.string.settings_motion, index = 3) {
            SwitchRow(
                icon = MindroidIcons.Waveform,
                title = stringResource(R.string.settings_reduce_motion),
                body = stringResource(R.string.settings_reduce_motion_body),
                checked = settings.motion == MotionPreference.Reduced,
                onCheckedChange = onReducedMotionChange,
            )
        }
        SettingsSection(R.string.settings_privacy, index = 4) {
            SwitchRow(
                icon = MindroidIcons.History,
                title = stringResource(R.string.settings_save_history),
                body = stringResource(R.string.settings_save_history_body),
                checked = settings.saveHistory,
                onCheckedChange = onSaveHistoryChange,
            )
            RowDivider()
            SettingsRow(
                icon = MindroidIcons.Shield,
                title = stringResource(R.string.privacy_title),
                value = stringResource(R.string.settings_privacy_dashboard_body),
                onClick = onOpenPrivacy,
            )
        }
        SettingsSection(R.string.settings_assistant, index = 5) {
            SettingsRow(MindroidIcons.Models, stringResource(R.string.settings_models), aiStatusLong(aiStatus), onClick = onOpenModels)
            RowDivider()
            SettingsRow(
                icon = MindroidIcons.Mic,
                title = stringResource(R.string.settings_voice),
                value = voiceModelName ?: stringResource(R.string.settings_voice_none),
                onClick = onOpenModels,
            )
            RowDivider()
            SwitchRow(
                icon = MindroidIcons.Chat,
                title = stringResource(R.string.settings_speak_replies),
                body = stringResource(R.string.settings_speak_replies_body),
                checked = settings.speakReplies,
                onCheckedChange = onSpeakRepliesChange,
            )
            RowDivider()
            SettingsRow(
                icon = MindroidIcons.ScanScreen,
                title = stringResource(R.string.controls_screen),
                value = stringResource(if (screenReadingOn) R.string.screen_setting_on else R.string.screen_setting_off),
                onClick = { if (screenReadingOn) onOpenAccessibilitySettings() else explainScreenReading = true },
            )
            RowDivider()
            SwitchRow(
                icon = MindroidIcons.Bolt,
                title = stringResource(R.string.settings_act_on_screen),
                body = stringResource(R.string.settings_act_on_screen_body),
                checked = settings.actOnScreen,
                // Turning it on explains first; turning it off is immediate.
                onCheckedChange = { on -> if (on) explainActing = true else onActOnScreenChange(false) },
            )
            RowDivider()
            SwitchRow(
                icon = MindroidIcons.Layers,
                title = stringResource(R.string.controls_floating),
                body = stringResource(if (settings.floatingAssistant && !screenReadingOn) R.string.floating_needs_screen else R.string.settings_floating_body),
                checked = settings.floatingAssistant,
                onCheckedChange = { on -> if (on) explainFloating = true else onFloatingAssistantChange(false) },
            )
        }
        SettingsSection(R.string.settings_about, index = 6) {
            SettingsRow(MindroidIcons.Info, stringResource(R.string.settings_version), versionName ?: stringResource(R.string.settings_unknown))
            RowDivider()
            SettingsRow(
                icon = MindroidIcons.Lock,
                title = stringResource(R.string.settings_network),
                value = stringResource(
                    when (requestsInternet) {
                        true -> R.string.settings_network_declared
                        false -> R.string.settings_network_none
                        null -> R.string.settings_unknown
                    },
                ),
            )
            RowDivider()
            SettingsRow(MindroidIcons.Sparkle, stringResource(R.string.settings_fonts), stringResource(R.string.settings_fonts_body))
            RowDivider()
            SettingsRow(MindroidIcons.Chip, stringResource(R.string.settings_engines), stringResource(R.string.settings_engines_body))
            RowDivider()
            SettingsRow(
                icon = MindroidIcons.Shield,
                title = stringResource(R.string.problem_title),
                value = problem?.let {
                    stringResource(
                        R.string.problem_value,
                        it.summary,
                        DateUtils.getRelativeTimeSpanString(it.timeMillis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                    )
                } ?: stringResource(R.string.problem_none),
                onClick = problem?.let { report -> { onCopyProblem(report) } },
            )
            if (problem != null) {
                RowDivider()
                SettingsRow(MindroidIcons.Trash, stringResource(R.string.problem_clear), stringResource(R.string.problem_clear_body), onClick = onClearProblem)
            }
        }
        if (debuggable) {
            SettingsSection(R.string.settings_developer, index = 7) {
                SettingsRow(
                    icon = MindroidIcons.Flask,
                    title = stringResource(R.string.settings_orb_lab),
                    value = stringResource(R.string.settings_orb_lab_body),
                    onClick = onOpenOrbLab,
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(title: Int, index: Int, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(MindroidSpacing.lg))
    SectionLabel(stringResource(title))
    EntranceReveal(index = index, modifier = Modifier.padding(horizontal = MindroidSpacing.screen)) {
        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = MindroidSpacing.md, vertical = 4.dp),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun ThemeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val colors = MindroidTheme.colors
    val options = listOf(
        ThemeMode.System to R.string.settings_theme_system,
        ThemeMode.Dark to R.string.settings_theme_dark,
        ThemeMode.Light to R.string.settings_theme_light,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.glassFill)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (mode, label) ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    // Ink at low alpha reads as a raised segment on both dark and light glass.
                    .background(if (isSelected) colors.textPrimary.copy(alpha = 0.12f) else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(mode) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(label),
                    style = MindroidTheme.typography.label,
                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MindroidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MindroidTheme.typography.subtitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(text = body, style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textTertiary,
                uncheckedTrackColor = colors.glassFill,
                uncheckedBorderColor = colors.glassStroke,
            ),
        )
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val clickable = if (onClick != null) {
        Modifier
            .pressScale(interaction, 0.98f)
            .clickable(interaction, ripple(color = colors.titanium), role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickable)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MindroidTheme.typography.subtitle.copy(fontSize = 15.sp), color = colors.textPrimary)
            Spacer(Modifier.height(2.dp))
            Text(text = value, style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
        }
        if (onClick != null) {
            Icon(MindroidIcons.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun RowDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 34.dp)
            .height(1.dp)
            .background(MindroidTheme.colors.glassStrokeSubtle),
    )
}
