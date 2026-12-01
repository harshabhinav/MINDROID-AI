package ai.mindroid.app.feature.home

import ai.mindroid.app.R
import ai.mindroid.app.feature.history.ConversationRow
import ai.mindroid.app.ui.SectionLabel
import ai.mindroid.app.ui.rememberMicrophoneAction
import ai.mindroid.app.ui.rememberOpenAppSettings
import ai.mindroid.app.ui.sharedOrb
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.designsystem.component.FloatingNavigationBarClearance
import ai.mindroid.designsystem.component.GhostButton
import ai.mindroid.designsystem.component.GlassIconButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.MindroidLogoMark
import ai.mindroid.designsystem.component.MindroidWordmark
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.designsystem.component.PromptField
import ai.mindroid.designsystem.component.StatusDot
import ai.mindroid.designsystem.component.StatusPill
import ai.mindroid.designsystem.component.SuggestionChip
import ai.mindroid.designsystem.component.glassSurface
import ai.mindroid.designsystem.component.pressScale
import ai.mindroid.designsystem.component.rememberGlassFill
import ai.mindroid.designsystem.component.rememberGlassStroke
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.EntranceReveal
import ai.mindroid.designsystem.motion.RevealText
import ai.mindroid.designsystem.motion.ScrollReveal
import ai.mindroid.designsystem.orb.AiOrb
import ai.mindroid.designsystem.orb.OrbState
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun HomeRoute(
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showControls by rememberSaveable { mutableStateOf(false) }
    val openConversation by rememberUpdatedState(onOpenConversation)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.OpenConversation -> openConversation(event.id)
            }
        }
    }

    val microphone = rememberMicrophoneAction(
        onGranted = viewModel::toggleListening,
        onDenied = viewModel::microphoneDenied,
    )
    HomeScreen(
        state = state,
        prompt = viewModel.prompt,
        audioLevel = { viewModel.voice.level.value },
        onSubmit = viewModel::submit,
        onVoice = { if (state.voiceAvailable) microphone() else viewModel.requestVoice() },
        onOpenAppSettings = rememberOpenAppSettings(),
        onSuggestion = viewModel::applySuggestion,
        onTemplate = viewModel::applyTemplate,
        onDismissNotice = viewModel::dismissNotice,
        onOpenModels = onOpenModels,
        onOpenSettings = onOpenSettings,
        onOpenControls = { showControls = true },
        onOpenConversation = onOpenConversation,
        onOpenHistory = onOpenHistory,
    )

    if (showControls) {
        AssistantControlsSheet(
            state = state,
            onDismiss = { showControls = false },
            onOpenSettings = {
                showControls = false
                onOpenSettings()
            },
        )
    }
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    prompt: TextFieldState,
    onSubmit: () -> Unit,
    onVoice: () -> Unit,
    audioLevel: () -> Float = { 0f },
    onOpenAppSettings: () -> Unit = {},
    onSuggestion: (String) -> Unit,
    onTemplate: (String) -> Unit,
    onDismissNotice: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenControls: () -> Unit,
    onOpenConversation: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val focusRequester = remember { FocusRequester() }

    // The staggered entrance plays once per session, not every time the tab is revisited.
    var entrancePlayed by rememberSaveable { mutableStateOf(false) }
    val play = remember { !entrancePlayed }
    LaunchedEffect(Unit) { entrancePlayed = true }

    BoxWithConstraints(modifier.fillMaxSize()) {
        // The orb takes whatever height remains once the prompt is guaranteed to be visible
        // above the navigation bar, within a range that keeps it legible on small phones.
        val orbSize = (maxHeight - 500.dp).coerceIn(232.dp, 360.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .imePadding(),
        ) {
            EntranceReveal(index = 0, play = play) {
                HomeTopBar(aiStatus = state.aiStatus, onOpenModels = onOpenModels, onOpenSettings = onOpenSettings)
            }
            EntranceReveal(index = 1, play = play) {
                GreetingBlock(daypart = state.daypart, date = state.date)
            }
            EntranceReveal(index = 2, play = play) {
                OrbBlock(state, orbSize, audioLevel, onVoice, onOpenControls)
            }
            Spacer(Modifier.height(14.dp))
            RevealText(
                text = stringResource(R.string.home_prompt_title),
                style = typography.headline,
                color = colors.textPrimary,
                startDelayMillis = 320,
                play = play,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MindroidSpacing.screen),
            )
            Spacer(Modifier.height(18.dp))
            EntranceReveal(index = 6, play = play) {
                SuggestionRow(suggestions = state.suggestions, onSuggestion = onSuggestion)
            }
            Spacer(Modifier.height(14.dp))
            EntranceReveal(index = 7, play = play, modifier = Modifier.padding(horizontal = MindroidSpacing.screen)) {
                PromptField(
                    state = prompt,
                    onSubmit = onSubmit,
                    onMicClick = onVoice,
                    placeholder = stringResource(R.string.home_input_placeholder),
                    micContentDescription = stringResource(R.string.cd_microphone),
                    sendContentDescription = stringResource(R.string.cd_send),
                    focusRequester = focusRequester,
                )
            }
            NoticeArea(
                notice = state.notice,
                onOpenModels = onOpenModels,
                onOpenAppSettings = onOpenAppSettings,
                onDismiss = onDismissNotice,
            )
            Spacer(Modifier.height(36.dp))
            QuickActionsSection(
                onAction = { template ->
                    onTemplate(template)
                    focusRequester.requestFocus()
                },
            )
            if (state.recentConversations.isNotEmpty()) {
                Spacer(Modifier.height(32.dp))
                RecentConversations(state.recentConversations, onOpenConversation, onOpenHistory)
            }
            Spacer(Modifier.height(FloatingNavigationBarClearance + 8.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun HomeTopBar(aiStatus: LocalAiStatus, onOpenModels: () -> Unit, onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = MindroidSpacing.screen, end = 14.dp, top = 10.dp)
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MindroidLogoMark(Modifier.size(30.dp))
        Spacer(Modifier.width(10.dp))
        MindroidWordmark()
        Spacer(Modifier.weight(1f))
        StatusPill(
            text = aiStatusShort(aiStatus),
            tone = aiStatus.tone(),
            onClick = onOpenModels,
            onClickLabel = stringResource(R.string.home_open_models),
        )
        Spacer(Modifier.width(8.dp))
        GlassIconButton(
            icon = MindroidIcons.Settings,
            contentDescription = stringResource(R.string.home_open_settings),
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun GreetingBlock(daypart: Daypart, date: LocalDate) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val locale = LocalConfiguration.current.locales[0]
    val dateText = remember(date, locale) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        DateTimeFormatter.ofPattern(pattern, locale).format(date).uppercase(locale)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = MindroidSpacing.screen)
            .padding(top = 14.dp),
    ) {
        Text(text = dateText, style = typography.overline, color = colors.accent)
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(daypart.greetingRes()),
            style = typography.title.copy(fontSize = 26.sp, lineHeight = 32.sp),
            color = colors.textPrimary,
        )
    }
}

@Composable
private fun OrbBlock(
    state: HomeUiState,
    orbSize: Dp,
    audioLevel: () -> Float,
    onVoice: () -> Unit,
    onOpenControls: () -> Unit,
) {
    // The orb stops requesting frames while it is scrolled out of view.
    var onScreen by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AiOrb(
            state = state.orbState,
            // Trim must wrap the fixed size: inside it, the size would override the trimmed height.
            modifier = Modifier
                .trimVertical(top = 0.07f, bottom = 0.17f)
                .onGloballyPositioned { onScreen = it.boundsInWindow().height > 1f }
                .sharedOrb()
                .size(orbSize),
            audioLevel = audioLevel,
            onTap = onVoice,
            onLongPress = onOpenControls,
            animate = onScreen,
        )
        AssistantStateLabel(state.orbState)
        Spacer(Modifier.height(6.dp))
        if (state.transcript != null) {
            Transcript(state.transcript)
        } else {
            VoiceIndicator(state.voiceAvailable)
        }
    }
}

/** Live words while listening. Real recognition output, never a placeholder. */
@Composable
private fun Transcript(text: String) {
    Text(
        text = text.ifEmpty { stringResource(R.string.voice_listening_hint) },
        style = MindroidTheme.typography.body,
        color = if (text.isEmpty()) MindroidTheme.colors.textTertiary else MindroidTheme.colors.textPrimary,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .padding(horizontal = 32.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * The orb's canvas reserves room for rings and particles above and below the sphere. Trimming
 * part of that from the layout (not the drawing) keeps the labels close to the orb; more is
 * trimmed below, where only faint particles live.
 */
private fun Modifier.trimVertical(top: Float, bottom: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val trimTop = (placeable.height * top).roundToInt()
    val trimBottom = (placeable.height * bottom).roundToInt()
    layout(placeable.width, placeable.height - trimTop - trimBottom) {
        placeable.place(0, -trimTop)
    }
}

@Composable
private fun AssistantStateLabel(orbState: OrbState) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color = orbState.accent(colors), breathing = orbState != OrbState.Idle && orbState != OrbState.Error)
        Spacer(Modifier.width(6.dp))
        AnimatedContent(
            targetState = orbState,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically { it / 2 }) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically { -it / 2 })
            },
            label = "assistantState",
        ) { current ->
            Text(text = stringResource(current.labelRes()), style = typography.label, color = colors.textSecondary)
        }
    }
}

@Composable
private fun VoiceIndicator(voiceAvailable: Boolean) {
    val colors = MindroidTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = MindroidIcons.Waveform,
            contentDescription = null,
            tint = if (voiceAvailable) colors.accent else colors.textTertiary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(if (voiceAvailable) R.string.voice_ready else R.string.voice_not_installed),
            style = MindroidTheme.typography.bodySmall,
            color = colors.textTertiary,
        )
    }
}

@Composable
private fun SuggestionRow(suggestions: List<Suggestion>, onSuggestion: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = MindroidSpacing.screen),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(suggestions, key = { it.name }) { suggestion ->
            val text = stringResource(suggestion.label)
            SuggestionChip(text = text, onClick = { onSuggestion(text) }, modifier = Modifier.animateItem())
        }
    }
}

@Composable
private fun NoticeArea(
    notice: HomeNotice?,
    onOpenModels: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedContent(
        targetState = notice,
        transitionSpec = {
            (fadeIn(tween(260, delayMillis = 90)) + slideInVertically(tween(360)) { -it / 5 }) togetherWith
                fadeOut(tween(140)) using SizeTransform(clip = false)
        },
        label = "notice",
    ) { current ->
        if (current == null) {
            Spacer(Modifier.fillMaxWidth())
        } else {
            NoticeCard(
                notice = current,
                onOpenModels = onOpenModels,
                onOpenAppSettings = onOpenAppSettings,
                onDismiss = onDismiss,
                modifier = Modifier
                    .padding(horizontal = MindroidSpacing.screen)
                    .padding(top = 14.dp),
            )
        }
    }
}

@Composable
private fun NoticeCard(
    notice: HomeNotice,
    onOpenModels: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val (icon, title, body) = when (notice) {
        HomeNotice.VoiceRequired -> Triple(MindroidIcons.Mic, R.string.notice_voice_title, R.string.notice_voice_body)
        HomeNotice.MicrophoneDenied -> Triple(MindroidIcons.Mic, R.string.notice_mic_denied_title, R.string.notice_mic_denied_body)
        HomeNotice.MicrophoneUnavailable -> Triple(MindroidIcons.Mic, R.string.notice_mic_busy_title, R.string.notice_mic_busy_body)
        HomeNotice.VoiceModelFailed -> Triple(MindroidIcons.Mic, R.string.voice_failed_title, R.string.voice_failed_body)
    }
    GlassPanel(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        strong = true,
    ) {
        Row {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.warning.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = colors.warning, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(text = stringResource(title), style = typography.subtitle, color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(text = stringResource(body), style = typography.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (notice) {
                        HomeNotice.VoiceRequired -> PrimaryButton(
                            text = stringResource(R.string.notice_get_voice),
                            onClick = onOpenModels,
                            leadingIcon = MindroidIcons.Download,
                            compact = true,
                        )
                        HomeNotice.MicrophoneDenied -> PrimaryButton(
                            text = stringResource(R.string.notice_open_settings),
                            onClick = onOpenAppSettings,
                            leadingIcon = MindroidIcons.Settings,
                            compact = true,
                        )
                        HomeNotice.VoiceModelFailed -> PrimaryButton(
                            text = stringResource(R.string.notice_view_models),
                            onClick = onOpenModels,
                            compact = true,
                        )
                        HomeNotice.MicrophoneUnavailable -> Unit
                    }
                    Spacer(Modifier.width(4.dp))
                    GhostButton(text = stringResource(R.string.notice_dismiss), onClick = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun RecentConversations(
    conversations: List<Conversation>,
    onOpenConversation: (Long) -> Unit,
    onSeeAll: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel(stringResource(R.string.home_recent), Modifier.weight(1f))
            GhostButton(text = stringResource(R.string.home_see_all), onClick = onSeeAll)
        }
        Column(
            modifier = Modifier.padding(horizontal = MindroidSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            conversations.forEachIndexed { index, conversation ->
                ScrollReveal(delayMillis = index * 60) {
                    ConversationRow(conversation = conversation, onClick = { onOpenConversation(conversation.id) })
                }
            }
        }
    }
}

private enum class QuickAction(
    @StringRes val title: Int,
    @StringRes val hint: Int,
    @StringRes val template: Int?,
    val icon: ImageVector,
) {
    OpenApp(R.string.qa_open_app, R.string.qa_open_app_hint, R.string.template_open_app, MindroidIcons.OpenApp),
    UnderstandScreen(
        R.string.qa_understand_screen,
        R.string.qa_understand_screen_hint,
        R.string.template_understand_screen,
        MindroidIcons.ScanScreen,
    ),
    Find(R.string.qa_find, R.string.qa_find_hint, R.string.template_find, MindroidIcons.Search),
    Execute(R.string.qa_execute, R.string.qa_execute_hint, null, MindroidIcons.Bolt),
}

/**
 * Quick actions start a command rather than run one: each fills the prompt with a template
 * and focuses it, so nothing executes without the user's words.
 */
@Composable
private fun QuickActionsSection(onAction: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.home_quick_actions))
        QuickAction.entries.chunked(2).forEachIndexed { rowIndex, pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(horizontal = MindroidSpacing.screen),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEachIndexed { columnIndex, action ->
                    val template = action.template?.let { stringResource(it) }.orEmpty()
                    ScrollReveal(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        delayMillis = (rowIndex * 2 + columnIndex) * 70,
                    ) {
                        QuickActionTile(action = action, onClick = { onAction(template) }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            if (rowIndex == 0) Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun QuickActionTile(action: QuickAction, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(22.dp)
    val iconFill = remember(colors) {
        Brush.linearGradient(listOf(colors.surfaceElevated, colors.surface))
    }
    GlassPanel(
        modifier = modifier
            .pressScale(interaction, 0.96f)
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.titanium),
                role = Role.Button,
                onClick = onClick,
            ),
        shape = shape,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconFill)
                    .glassSurface(CircleShape, rememberGlassFill(), rememberGlassStroke()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(action.icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(action.title),
                style = typography.subtitle.copy(fontSize = 15.sp),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(3.dp))
            Text(text = stringResource(action.hint), style = typography.bodySmall, color = colors.textTertiary)
        }
    }
}
