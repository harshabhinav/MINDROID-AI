package ai.mindroid.app.feature.conversation

import ai.mindroid.app.R
import ai.mindroid.app.feature.home.aiStatusShort
import ai.mindroid.app.ui.rememberMicrophoneAction
import ai.mindroid.app.ui.rememberOpenAppSettings
import ai.mindroid.app.ui.sharedOrb
import ai.mindroid.core.ai.ChatFailure
import ai.mindroid.core.conversation.ChatMessage
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.voice.VoiceFailure
import ai.mindroid.core.ai.ImageUnavailableReason
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.app.screen.PendingScreenAction
import androidx.activity.compose.LocalActivity
import ai.mindroid.designsystem.component.GhostButton
import ai.mindroid.designsystem.component.GlassIconButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.designsystem.component.PromptField
import ai.mindroid.designsystem.component.glassSurface
import ai.mindroid.designsystem.component.pressScale
import ai.mindroid.designsystem.component.rememberGlassFill
import ai.mindroid.designsystem.component.rememberGlassStroke
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.orb.AiOrb
import ai.mindroid.designsystem.orb.OrbState
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.util.Date

@Composable
fun ConversationRoute(
    conversationId: Long,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    viewModel: ConversationViewModel = viewModel(factory = ConversationViewModel.factory(conversationId)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    val microphone = rememberMicrophoneAction(onGranted = viewModel::toggleListening, onDenied = viewModel::microphoneDenied)
    val openAppSettings = rememberOpenAppSettings()
    val activity = LocalActivity.current
    ConversationScreen(
        state = state,
        prompt = viewModel.prompt,
        audioLevel = { viewModel.voice.level.value },
        onMic = microphone,
        onOpenAppSettings = openAppSettings,
        onConfirmScreenAction = {
            // Step aside so the app the action is for is in front, then act on it.
            activity?.moveTaskToBack(true)
            viewModel.confirmScreenAction()
        },
        onCancelScreenAction = viewModel::cancelScreenAction,
        onStartTask = {
            activity?.moveTaskToBack(true)
            viewModel.startTask()
        },
        onCancelTask = viewModel::cancelTask,
        onAnswerStep = { proceed ->
            if (proceed) activity?.moveTaskToBack(true)
            viewModel.answerStep(proceed)
        },
        onBack = onBack,
        onSend = viewModel::send,
        onStop = viewModel::stop,
        onRegenerate = viewModel::regenerate,
        onDelete = viewModel::deleteConversation,
        onOpenModels = onOpenModels,
    )
}

@Composable
fun ConversationScreen(
    state: ConversationUiState,
    prompt: TextFieldState,
    onBack: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onRegenerate: (Long) -> Unit,
    onDelete: () -> Unit,
    onOpenModels: () -> Unit,
    audioLevel: () -> Float = { 0f },
    onMic: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onConfirmScreenAction: () -> Unit = {},
    onCancelScreenAction: () -> Unit = {},
    onStartTask: () -> Unit = {},
    onCancelTask: () -> Unit = {},
    onAnswerStep: (Boolean) -> Unit = {},
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val lastAssistantId = state.messages.lastOrNull { it.role == Role.Assistant }?.id

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
    ) {
        ConversationTopBar(
            title = state.title,
            subtitle = aiStatusShort(state.aiStatus),
            orbState = when {
                state.transcript != null -> OrbState.Listening
                state.generating -> OrbState.Thinking
                else -> OrbState.Idle
            },
            audioLevel = audioLevel,
            onBack = onBack,
            onDelete = { confirmDelete = true },
        )
        state.screen?.let { ScreenBanner(it) }
        // Reverse layout keeps the newest message anchored above the composer while
        // streaming text grows.
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = MindroidSpacing.screen, vertical = MindroidSpacing.md),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(state.messages.asReversed(), key = { it.id }) { message ->
                if (message.role == Role.User) {
                    UserMessage(message)
                } else {
                    AssistantMessage(
                        message = message,
                        isLatest = message.id == lastAssistantId,
                        canRegenerate = !state.generating,
                        onRegenerate = { onRegenerate(message.id) },
                        onOpenModels = onOpenModels,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = state.generating,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            StopButton(onStop)
        }
        state.transcript?.let { heard ->
            Text(
                text = heard.ifEmpty { stringResource(R.string.voice_listening_hint) },
                style = MindroidTheme.typography.body,
                color = if (heard.isEmpty()) MindroidTheme.colors.textTertiary else MindroidTheme.colors.textPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MindroidSpacing.screen + 8.dp, vertical = 4.dp),
            )
        }
        if (state.transcript == null) {
            state.voiceProblem?.let { problem -> VoiceProblem(problem, onOpenAppSettings, onOpenModels) }
        }
        state.pendingAction?.let { ScreenActionCard(it, onConfirmScreenAction, onCancelScreenAction) }
        state.pendingTask?.let { goal ->
            DecisionCard(
                icon = MindroidIcons.Layers,
                question = stringResource(R.string.task_confirm_title),
                detail = goal,
                note = stringResource(R.string.task_confirm_note),
                confirmLabel = stringResource(R.string.task_start),
                cancelLabel = stringResource(R.string.action_cancel),
                onConfirm = onStartTask,
                onCancel = onCancelTask,
            )
        }
        state.stepQuestion?.let { question ->
            DecisionCard(
                icon = MindroidIcons.Shield,
                question = stringResource(R.string.task_step_title),
                detail = question,
                note = stringResource(R.string.task_step_note),
                confirmLabel = stringResource(R.string.task_step_continue),
                cancelLabel = stringResource(R.string.task_step_stop),
                onConfirm = { onAnswerStep(true) },
                onCancel = { onAnswerStep(false) },
            )
        }
        PromptField(
            state = prompt,
            onSubmit = onSend,
            onMicClick = onMic,
            showMic = state.voiceAvailable,
            placeholder = stringResource(R.string.conversation_placeholder),
            micContentDescription = stringResource(R.string.cd_microphone),
            sendContentDescription = stringResource(R.string.cd_send),
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = MindroidSpacing.screen, vertical = 12.dp),
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.conversation_delete_title),
            body = stringResource(R.string.conversation_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun ConversationTopBar(
    title: String,
    subtitle: String,
    orbState: OrbState,
    audioLevel: () -> Float,
    onBack: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MindroidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(MindroidIcons.ArrowBack, stringResource(R.string.cd_back), onBack)
        Spacer(Modifier.width(6.dp))
        AiOrb(state = orbState, modifier = Modifier.size(46.dp).sharedOrb(), audioLevel = audioLevel)
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MindroidTheme.typography.subtitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = subtitle, style = MindroidTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1)
        }
        GlassIconButton(MindroidIcons.Trash, stringResource(R.string.conversation_delete_title), onDelete)
    }
}

@Composable
private fun UserMessage(message: ChatMessage) {
    val colors = MindroidTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp))
                .background(colors.surfaceElevated)
                .padding(horizontal = 16.dp, vertical = 11.dp),
        ) {
            SelectionContainer {
                Text(text = message.text, style = MindroidTheme.typography.body.copy(fontSize = 16.sp), color = colors.textPrimary)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = rememberTime(message.createdAtMillis),
            style = MindroidTheme.typography.labelSmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(end = 4.dp),
        )
    }
}

@Composable
private fun AssistantMessage(
    message: ChatMessage,
    isLatest: Boolean,
    canRegenerate: Boolean,
    onRegenerate: () -> Unit,
    onOpenModels: () -> Unit,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = "MINDROID", style = typography.labelSmall.copy(letterSpacing = 1.4.sp), color = colors.titanium)
            Spacer(Modifier.width(8.dp))
            Text(text = rememberTime(message.createdAtMillis), style = typography.labelSmall, color = colors.textTertiary)
        }
        Spacer(Modifier.height(8.dp))
        when {
            message.state == MessageState.Failed -> FailureNotice(
                failure = message.failure ?: ChatFailure.Unknown,
                onOpenModels = onOpenModels,
                onRetry = onRegenerate,
                canRetry = canRegenerate,
            )
            message.state == MessageState.Streaming && message.text.isEmpty() -> Text(
                text = stringResource(R.string.conversation_generating),
                style = typography.body,
                color = colors.textTertiary,
            )
            else -> SelectionContainer {
                Text(text = message.text, style = typography.body.copy(fontSize = 16.sp, lineHeight = 25.sp), color = colors.textPrimary)
            }
        }
        if (message.state == MessageState.Stopped) {
            Spacer(Modifier.height(6.dp))
            Text(text = stringResource(R.string.conversation_stopped), style = typography.labelSmall, color = colors.textTertiary)
        }
        val finished = message.state == MessageState.Complete || message.state == MessageState.Stopped
        if (finished && message.text.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MessageAction(MindroidIcons.Copy, stringResource(R.string.action_copy)) {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("MINDROID", message.text))) }
                }
                if (isLatest && canRegenerate) {
                    MessageAction(MindroidIcons.Refresh, stringResource(R.string.action_regenerate), onRegenerate)
                }
            }
        }
    }
}

@Composable
private fun FailureNotice(failure: ChatFailure, onOpenModels: () -> Unit, onRetry: () -> Unit, canRetry: Boolean) {
    val colors = MindroidTheme.colors
    val (title, body) = when (failure) {
        ChatFailure.NoModelInstalled -> R.string.notice_model_title to R.string.notice_model_body
        ChatFailure.OutOfMemory -> R.string.conversation_memory_title to R.string.conversation_memory_body
        ChatFailure.ModelLoadFailed -> R.string.conversation_load_failed_title to R.string.conversation_load_failed_body
        ChatFailure.Unknown -> R.string.conversation_failed_title to R.string.conversation_failed_body
    }
    // Every failure except a one-off generation error is fixed on the Models screen.
    val offerModels = failure != ChatFailure.Unknown
    GlassPanel(Modifier.fillMaxWidth(), strong = true) {
        Column {
            Text(text = stringResource(title), style = MindroidTheme.typography.subtitle, color = colors.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(text = stringResource(body), style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (offerModels) {
                    PrimaryButton(
                        text = stringResource(R.string.notice_view_models),
                        onClick = onOpenModels,
                        leadingIcon = MindroidIcons.Models,
                        compact = true,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (canRetry) GhostButton(text = stringResource(R.string.action_try_again), onClick = onRetry)
            }
        }
    }
}

@Composable
private fun MessageAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .pressScale(interaction)
            .glassSurface(shape, rememberGlassFill(), rememberGlassStroke())
            .clip(shape)
            .clickable(interaction, ripple(color = colors.titanium), role = SemanticsRole.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MindroidTheme.typography.labelSmall, color = colors.textSecondary)
    }
}

@Composable
internal fun StopButton(onStop: () -> Unit) {
    val colors = MindroidTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .padding(top = 4.dp)
            .pressScale(interaction)
            .glassSurface(shape, rememberGlassFill(strong = true), rememberGlassStroke())
            .clip(shape)
            .clickable(interaction, ripple(color = colors.titanium), role = SemanticsRole.Button, onClick = onStop)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MindroidIcons.Stop, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text = stringResource(R.string.action_stop), style = MindroidTheme.typography.label, color = colors.textPrimary)
    }
}

/** Material dialog dressed in MINDROID materials. */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MindroidTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(title, style = MindroidTheme.typography.title) },
        text = { Text(body, style = MindroidTheme.typography.body) },
        confirmButton = { PrimaryButton(text = confirmLabel, onClick = onConfirm, compact = true) },
        dismissButton = { GhostButton(text = stringResource(R.string.action_cancel), onClick = onDismiss) },
    )
}

@Composable
private fun rememberTime(millis: Long): String {
    val context = LocalContext.current
    return remember(millis) { android.text.format.DateFormat.getTimeFormat(context).format(Date(millis)) }
}

/** Asks the user to confirm one action on the other app's screen. */
@Composable
internal fun ScreenActionCard(pending: PendingScreenAction, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val colors = MindroidTheme.colors
    val app = pending.appName ?: stringResource(R.string.screen_act_the_app)
    val label = pending.label.ifBlank { stringResource(R.string.screen_act_unnamed) }
    val question = when (val action = pending.action) {
        is ScreenAction.Tap -> stringResource(R.string.screen_confirm_tap, label, app)
        is ScreenAction.Type -> stringResource(R.string.screen_confirm_type, action.text, label)
        is ScreenAction.Scroll -> stringResource(if (action.down) R.string.screen_confirm_scroll_down else R.string.screen_confirm_scroll_up, app)
        ScreenAction.Back -> stringResource(R.string.screen_confirm_back, app)
        ScreenAction.Home -> stringResource(R.string.screen_confirm_home)
    }
    DecisionCard(
        icon = MindroidIcons.ScanScreen,
        question = question,
        detail = null,
        note = stringResource(R.string.screen_confirm_note),
        confirmLabel = stringResource(R.string.screen_confirm_do),
        cancelLabel = stringResource(R.string.action_cancel),
        onConfirm = onConfirm,
        onCancel = onCancel,
    )
}

/** A question MINDROID needs answered before acting, with what it means and two choices. */
@Composable
internal fun DecisionCard(
    icon: ImageVector,
    question: String,
    detail: String?,
    note: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MindroidTheme.colors
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MindroidSpacing.screen, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        strong = true,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(text = question, style = MindroidTheme.typography.subtitle, color = colors.textPrimary)
            }
            if (detail != null) {
                Spacer(Modifier.height(6.dp))
                Text(text = detail, style = MindroidTheme.typography.body, color = colors.textPrimary)
            }
            Spacer(Modifier.height(6.dp))
            Text(text = note, style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(text = confirmLabel, onClick = onConfirm, compact = true)
                Spacer(Modifier.width(4.dp))
                GhostButton(text = cancelLabel, onClick = onCancel)
            }
        }
    }
}

/** Says which screen this conversation is about, and whether the model sees a screenshot. */
@Composable
private fun ScreenBanner(screen: ScreenSummary) {
    val colors = MindroidTheme.colors
    val detail = when {
        screen.hasImage -> R.string.screen_banner_with_image
        screen.imageUnavailable == ImageUnavailableReason.SecureWindow -> R.string.screen_banner_secure
        screen.imageUnavailable == ImageUnavailableReason.AndroidVersion -> R.string.screen_banner_old_android
        else -> R.string.screen_banner_text_only
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MindroidSpacing.screen, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.accent.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MindroidIcons.ScanScreen, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = screen.appName?.let { stringResource(R.string.screen_banner_app, it) } ?: stringResource(R.string.screen_banner),
                style = MindroidTheme.typography.label,
                color = colors.textPrimary,
            )
            Text(text = stringResource(detail), style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}

/** One line under the messages explaining why listening failed, with the way out when there is one. */
@Composable
private fun VoiceProblem(problem: VoiceFailure, onOpenAppSettings: () -> Unit, onOpenModels: () -> Unit) {
    val (message, action) = when (problem) {
        VoiceFailure.PermissionDenied -> R.string.voice_problem_denied to onOpenAppSettings
        VoiceFailure.MicrophoneUnavailable -> R.string.notice_mic_busy_body to null
        VoiceFailure.ModelLoadFailed -> R.string.voice_failed_body to onOpenModels
        VoiceFailure.NoModel -> R.string.notice_voice_body to onOpenModels
        VoiceFailure.NothingHeard -> R.string.voice_problem_nothing_heard to null
    }
    Text(
        text = stringResource(message),
        style = MindroidTheme.typography.bodySmall,
        color = if (problem == VoiceFailure.NothingHeard) MindroidTheme.colors.textSecondary else MindroidTheme.colors.warning,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
            .padding(horizontal = MindroidSpacing.screen + 8.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}
