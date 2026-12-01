package ai.mindroid.app.overlay

import ai.mindroid.app.R
import ai.mindroid.app.feature.conversation.ConversationUiState
import ai.mindroid.app.feature.conversation.ConversationViewModel
import ai.mindroid.app.feature.conversation.DecisionCard
import ai.mindroid.app.feature.conversation.ScreenActionCard
import ai.mindroid.app.feature.conversation.StopButton
import ai.mindroid.core.conversation.ChatMessage
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.settings.ThemeMode
import ai.mindroid.designsystem.component.GlassIconButton
import ai.mindroid.designsystem.component.PromptField
import ai.mindroid.designsystem.component.SuggestionChip
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.orb.AiOrb
import ai.mindroid.designsystem.orb.OrbState
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Everything the floating window shows: the orb, or the panel when it is open. */
@Composable
internal fun FloatingAssistantContent(assistant: FloatingAssistant, themeMode: ThemeMode) {
    val expanded by assistant.expanded.collectAsState()
    val session by assistant.session.collectAsState()
    val reading by assistant.reading.collectAsState()
    val problem by assistant.problem.collectAsState()
    val dark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }
    MindroidTheme(darkTheme = dark) {
        key(session) {
            val state = session?.viewModel?.uiState?.collectAsStateWithLifecycle()?.value
            val orbState = when {
                reading -> OrbState.Observing
                state?.transcript != null -> OrbState.Listening
                state?.generating == true -> OrbState.Thinking
                else -> OrbState.Idle
            }
            if (expanded) {
                FloatingPanel(assistant, session?.viewModel, state, orbState, reading, problem)
            } else {
                FloatingOrb(assistant, orbState)
            }
        }
    }
}

/** The orb at the screen edge: tap to open, drag to move. */
@Composable
private fun FloatingOrb(assistant: FloatingAssistant, orbState: OrbState) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = assistant::settle,
                    onDragCancel = assistant::settle,
                ) { change, amount ->
                    change.consume()
                    assistant.moveBy(amount.x, amount.y)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AiOrb(
            state = orbState,
            modifier = Modifier.size(64.dp),
            // Shown over every app: still while idle, so it costs no battery; it moves when working.
            animate = orbState != OrbState.Idle,
            onTap = assistant::expand,
            contentDescription = stringResource(R.string.cd_floating_orb),
        )
    }
}

/** The open panel: what was asked and answered, confirmations, and the prompt. */
@Composable
internal fun FloatingPanel(
    assistant: FloatingAssistant?,
    viewModel: ConversationViewModel?,
    state: ConversationUiState?,
    orbState: OrbState,
    reading: Boolean,
    problem: String?,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    // Solid, not glass: over other apps there is no MINDROID backdrop, and any app colour can be behind it.
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .shadow(16.dp, shape)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.glassStroke, shape)
            .padding(14.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AiOrb(state = orbState, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.floating_title), style = typography.subtitle, color = colors.textPrimary)
                    Text(
                        text = state?.screen?.appName?.let { stringResource(R.string.floating_looking_at, it) }
                            ?: stringResource(R.string.floating_hint),
                        style = typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
                if (state != null) {
                    GlassIconButton(MindroidIcons.OpenApp, stringResource(R.string.floating_open_app), { assistant?.openInApp() }, size = 36.dp, iconSize = 18.dp)
                    if (!state.generating) {
                        GlassIconButton(MindroidIcons.Refresh, stringResource(R.string.floating_new), { assistant?.newQuestion() }, size = 36.dp, iconSize = 18.dp)
                    }
                }
                GlassIconButton(MindroidIcons.Close, stringResource(R.string.floating_close), { assistant?.collapse() }, size = 36.dp, iconSize = 18.dp)
            }

            Spacer(Modifier.height(10.dp))
            when {
                reading -> Text(text = stringResource(R.string.floating_reading), style = typography.bodySmall, color = colors.textSecondary)
                state == null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val whatsOnScreen = stringResource(R.string.screen_question)
                    val summarise = stringResource(R.string.floating_quick_summary)
                    SuggestionChip(text = whatsOnScreen, onClick = { assistant?.submit(whatsOnScreen) })
                    SuggestionChip(text = summarise, onClick = { assistant?.submit(summarise) })
                }
                else -> Messages(state.messages)
            }
            problem?.let {
                Spacer(Modifier.height(8.dp))
                Text(text = it, style = typography.bodySmall, color = colors.warning)
            }

            state?.pendingAction?.let { pending ->
                ScreenActionCard(
                    pending,
                    onConfirm = {
                        // The app is already in front; get the panel out of the way, then act.
                        assistant?.collapse()
                        viewModel?.confirmScreenAction()
                    },
                    onCancel = { viewModel?.cancelScreenAction() },
                )
            }
            state?.pendingTask?.let { goal ->
                DecisionCard(
                    icon = MindroidIcons.Layers,
                    question = stringResource(R.string.task_confirm_title),
                    detail = goal,
                    note = stringResource(R.string.task_confirm_note),
                    confirmLabel = stringResource(R.string.task_start),
                    cancelLabel = stringResource(R.string.action_cancel),
                    onConfirm = {
                        assistant?.collapse()
                        viewModel?.startTask()
                    },
                    onCancel = { viewModel?.cancelTask() },
                )
            }
            state?.stepQuestion?.let { question ->
                DecisionCard(
                    icon = MindroidIcons.Shield,
                    question = stringResource(R.string.task_step_title),
                    detail = question,
                    note = stringResource(R.string.task_step_note),
                    confirmLabel = stringResource(R.string.task_step_continue),
                    cancelLabel = stringResource(R.string.task_step_stop),
                    onConfirm = {
                        assistant?.collapse()
                        viewModel?.answerStep(true)
                    },
                    onCancel = { viewModel?.answerStep(false) },
                )
            }
            if (state?.generating == true) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { StopButton { viewModel?.stop() } }
            }

            Spacer(Modifier.height(10.dp))
            // Touching the field lets the panel take the keyboard; sending gives focus back to the app.
            Box(
                Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        assistant?.setTyping(true)
                    }
                },
            ) {
                PromptField(
                    state = assistant?.prompt ?: androidx.compose.foundation.text.input.TextFieldState(),
                    onSubmit = { assistant?.submit(assistant.prompt.text.toString()) },
                    onMicClick = { viewModel?.toggleListening() },
                    showMic = state?.voiceAvailable == true,
                    placeholder = stringResource(R.string.floating_placeholder),
                    micContentDescription = stringResource(R.string.cd_microphone),
                    sendContentDescription = stringResource(R.string.cd_send),
                )
            }
        }
    }
}

/** The thread so far, compact: the newest at the bottom. */
@Composable
private fun Messages(messages: List<ChatMessage>) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp),
        reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(messages.takeLast(12).asReversed(), key = { it.id }) { message ->
            val mine = message.role == Role.User
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                Text(
                    text = message.text.ifEmpty { if (message.state == MessageState.Streaming) "…" else "" },
                    style = typography.body,
                    color = colors.textPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (mine) colors.accent.copy(alpha = 0.14f) else colors.glassFill)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
