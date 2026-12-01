package ai.mindroid.app.feature.home

import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.voice.VoiceListening
import ai.mindroid.app.voice.VoiceSession
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.core.conversation.ConversationRepository
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.core.voice.SpeechRecognizer
import ai.mindroid.core.voice.VoiceFailure
import ai.mindroid.designsystem.orb.OrbState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDateTime

sealed interface HomeEvent {
    data class OpenConversation(val id: Long) : HomeEvent
}

class HomeViewModel(
    private val aiStatus: StateFlow<LocalAiStatus>,
    private val voiceAvailable: StateFlow<Boolean>,
    private val conversations: ConversationRepository,
    private val settings: SettingsRepository,
    recognizer: SpeechRecognizer,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    /** Prompt text. Held here so suggestions and templates can be applied from the screen. */
    val prompt = TextFieldState()

    /** Offline voice input. Its level drives the listening orb. */
    val voice = VoiceSession(viewModelScope, recognizer)

    private val notice = MutableStateFlow<HomeNotice?>(null)
    private val feedbackOrb = MutableStateFlow<OrbState?>(null)
    private var feedbackJob: Job? = null
    private var submitting = false

    private val eventChannel = Channel<HomeEvent>(Channel.BUFFERED)
    val events: Flow<HomeEvent> = eventChannel.receiveAsFlow()

    private val recent: Flow<List<Conversation>> = conversations.conversations().map { it.take(RECENT_COUNT) }

    val uiState: StateFlow<HomeUiState> =
        combine(
            combine(aiStatus, voiceAvailable, ::Pair),
            notice,
            feedbackOrb,
            recent,
            voice.state,
        ) { (ai, voiceReady), currentNotice, orb, recentConversations, listening ->
            buildState(ai, voiceReady, currentNotice, orb, recentConversations, listening)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = buildState(aiStatus.value, voiceAvailable.value, null, null, emptyList(), VoiceListening.Idle),
        )

    init {
        // Turn recognition failures into honest notices.
        viewModelScope.launch {
            voice.state.collect { state ->
                if (state is VoiceListening.Failed) {
                    when (state.reason) {
                        VoiceFailure.NoModel -> showUnavailable(HomeNotice.VoiceRequired)
                        VoiceFailure.PermissionDenied -> showUnavailable(HomeNotice.MicrophoneDenied)
                        VoiceFailure.MicrophoneUnavailable -> showUnavailable(HomeNotice.MicrophoneUnavailable)
                        VoiceFailure.ModelLoadFailed -> showUnavailable(HomeNotice.VoiceModelFailed)
                        VoiceFailure.NothingHeard -> Unit
                    }
                    voice.clearFailure()
                }
            }
        }
    }

    /** Starts or stops listening. Call only once microphone access is granted. */
    fun toggleListening() {
        notice.value = null
        voice.toggle { text ->
            prompt.setTextAndPlaceCursorAtEnd(text)
            submit()
        }
    }

    fun microphoneDenied() {
        showUnavailable(HomeNotice.MicrophoneDenied)
    }

    fun applySuggestion(text: String) {
        prompt.setTextAndPlaceCursorAtEnd(text)
    }

    fun applyTemplate(template: String) {
        if (template.isNotEmpty()) prompt.setTextAndPlaceCursorAtEnd(template)
    }

    /** Starts a conversation with the prompt and opens it. The conversation answers it. */
    fun submit() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty() || submitting) return
        submitting = true
        viewModelScope.launch {
            try {
                val persistent = settings.settings.first().saveHistory
                val id = conversations.createConversation(title = text.take(TITLE_LENGTH), persistent = persistent)
                conversations.addMessage(id, Role.User, text, MessageState.Complete)
                prompt.clearText()
                notice.value = null
                eventChannel.send(HomeEvent.OpenConversation(id))
            } finally {
                submitting = false
            }
        }
    }

    fun requestVoice() {
        if (!voiceAvailable.value) showUnavailable(HomeNotice.VoiceRequired)
    }

    fun dismissNotice() {
        notice.value = null
    }

    private fun showUnavailable(kind: HomeNotice) {
        notice.value = kind
        feedbackJob?.cancel()
        feedbackJob = viewModelScope.launch {
            // A brief, gentle error pulse on the orb, then back to idle.
            feedbackOrb.value = OrbState.Error
            delay(ERROR_FEEDBACK_MILLIS)
            feedbackOrb.value = null
        }
    }

    private fun buildState(
        ai: LocalAiStatus,
        voiceReady: Boolean,
        currentNotice: HomeNotice?,
        orb: OrbState?,
        recentConversations: List<Conversation>,
        listening: VoiceListening,
    ): HomeUiState {
        val now = LocalDateTime.now(clock)
        val daypart = Daypart.at(now.hour)
        return HomeUiState(
            daypart = daypart,
            date = now.toLocalDate(),
            aiStatus = ai,
            voiceAvailable = voiceReady,
            orbState = when {
                listening is VoiceListening.Listening -> OrbState.Listening
                else -> orb ?: OrbState.Idle
            },
            suggestions = SuggestionCatalog.forDay(daypart, now.dayOfYear),
            notice = currentNotice,
            recentConversations = recentConversations,
            transcript = (listening as? VoiceListening.Listening)?.partial,
        )
    }

    companion object {
        const val ERROR_FEEDBACK_MILLIS = 1600L
        private const val RECENT_COUNT = 3
        private const val TITLE_LENGTH = 60

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as MindroidApplication).container
                HomeViewModel(
                    aiStatus = container.localAiStatus,
                    voiceAvailable = container.voiceAvailable,
                    conversations = container.storage.conversations,
                    settings = container.storage.settings,
                    recognizer = container.speechRecognizer,
                )
            }
        }
    }
}
