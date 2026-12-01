package ai.mindroid.app.feature.conversation

import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.voice.VoiceListening
import ai.mindroid.app.voice.VoiceSession
import ai.mindroid.core.ai.ChatEngine
import ai.mindroid.core.ai.ChatEvent
import ai.mindroid.core.ai.ChatFailure
import ai.mindroid.core.ai.CommandAgent
import ai.mindroid.core.ai.ImageUnavailableReason
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.app.screen.PendingScreenAction
import ai.mindroid.app.screen.ScreenControl
import ai.mindroid.app.screen.TaskControl
import ai.mindroid.core.activity.ActivityEntry
import ai.mindroid.core.activity.ActivityKind
import ai.mindroid.core.ai.TaskEvent
import ai.mindroid.core.ai.TaskStopReason
import kotlinx.coroutines.CompletableDeferred
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.ChatMessage
import ai.mindroid.core.conversation.ConversationRepository
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.voice.SpeechOutput
import ai.mindroid.core.voice.SpeechRecognizer
import ai.mindroid.core.voice.VoiceFailure
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ConversationUiState(
    val title: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val generating: Boolean = false,
    val aiStatus: LocalAiStatus = LocalAiStatus.NoModelInstalled,
    /** True once the conversation has been deleted; the screen should close. */
    val deleted: Boolean = false,
    /** Words heard so far while dictating; null when the microphone is closed. */
    val transcript: String? = null,
    /** An offline speech model is installed, so the microphone can be offered. */
    val voiceAvailable: Boolean = false,
    /** Why the last attempt to listen failed, until the user tries again. */
    val voiceProblem: VoiceFailure? = null,
    /** The screen this conversation is about, if any. */
    val screen: ScreenSummary? = null,
    /** An action on the screen waiting for the user's confirmation. */
    val pendingAction: PendingScreenAction? = null,
    /** A multi-step task waiting to be started. */
    val pendingTask: String? = null,
    /** A sensitive step of a running task, waiting for the user's OK. */
    val stepQuestion: String? = null,
)

/** What the conversation header says about an attached screen. */
data class ScreenSummary(val appName: String?, val hasImage: Boolean, val imageUnavailable: ImageUnavailableReason?)

class ConversationViewModel(
    private val conversationId: Long,
    private val repository: ConversationRepository,
    private val engine: ChatEngine,
    private val agent: CommandAgent,
    aiStatus: StateFlow<LocalAiStatus>,
    private val cleanupScope: CoroutineScope,
    recognizer: SpeechRecognizer,
    private val speech: SpeechOutput,
    private val speakReplies: () -> Boolean,
    voiceAvailable: StateFlow<Boolean>,
    /** The screen this conversation is about, if it was started from the accessibility button. */
    screen: ScreenContext? = null,
    private val forgetScreen: () -> Unit = {},
    /** Remembers the screen after an action, so later questions see the new screen. */
    private val rememberScreen: (ScreenContext) -> Unit = {},
    private val screenControl: ScreenControl? = null,
    private val taskControl: TaskControl? = null,
    /** Adds to the activity log (the container skips it while history is off). */
    private val recordActivity: suspend (ActivityEntry) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val prompt = TextFieldState()

    /** Dictation. Its level drives the header orb while listening. */
    val voice = VoiceSession(viewModelScope, recognizer)

    private val generating = MutableStateFlow(false)
    private val deleted = MutableStateFlow(false)
    private val voiceProblem = MutableStateFlow<VoiceFailure?>(null)
    private val currentScreen = MutableStateFlow(screen)
    private val pendingAction = MutableStateFlow<PendingScreenAction?>(null)
    private val pendingTask = MutableStateFlow<String?>(null)
    private val stepQuestion = MutableStateFlow<String?>(null)
    private var stepAnswer: CompletableDeferred<Boolean>? = null
    private var generation: Job? = null

    val uiState: StateFlow<ConversationUiState> = combine(
        repository.conversation(conversationId),
        repository.messages(conversationId),
        combine(generating, deleted, voice.state, voiceProblem, combine(pendingAction, currentScreen, pendingTask, stepQuestion, ::Prompts)) {
                isGenerating, isDeleted, listening, problem, prompts ->
            Flags(isGenerating, isDeleted, listening, problem, prompts)
        },
        aiStatus,
        voiceAvailable,
    ) { conversation, messages, flags, status, voiceReady ->
        ConversationUiState(
            title = conversation?.title.orEmpty(),
            messages = messages,
            generating = flags.generating,
            aiStatus = status,
            deleted = flags.deleted,
            transcript = (flags.listening as? VoiceListening.Listening)?.partial,
            voiceAvailable = voiceReady,
            voiceProblem = flags.voiceProblem,
            screen = flags.prompts.screen?.let { ScreenSummary(it.appName, it.image != null, it.imageUnavailableReason) },
            pendingAction = flags.prompts.action,
            pendingTask = flags.prompts.task,
            stepQuestion = flags.prompts.stepQuestion,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationUiState(aiStatus = aiStatus.value))

    /** Starts or stops dictation. Call only once microphone access is granted. */
    fun toggleListening() {
        voiceProblem.value = null
        voice.toggle { text ->
            prompt.setTextAndPlaceCursorAtEnd(text)
            send()
        }
    }

    fun microphoneDenied() {
        voiceProblem.value = VoiceFailure.PermissionDenied
    }

    init {
        viewModelScope.launch {
            voice.state.collect { state ->
                if (state is VoiceListening.Failed) {
                    voiceProblem.value = state.reason
                    voice.clearFailure()
                }
            }
        }
        // A conversation started from Home arrives with an unanswered message: answer it.
        viewModelScope.launch {
            if (repository.messages(conversationId).first().lastOrNull()?.role == Role.User) generate()
        }
    }

    fun send() {
        val text = prompt.text.toString().trim()
        if (text.isEmpty() || generating.value) return
        prompt.clearText()
        viewModelScope.launch {
            repository.addMessage(conversationId, Role.User, text, MessageState.Complete)
            generate()
        }
    }

    fun stop() {
        generation?.cancel()
    }

    /** Replaces an assistant reply (failed or not) with a fresh attempt. */
    fun regenerate(messageId: Long) {
        if (generating.value) return
        viewModelScope.launch {
            repository.deleteMessage(messageId)
            generate()
        }
    }

    fun deleteConversation() {
        viewModelScope.launch {
            generation?.cancelAndJoin()
            repository.deleteConversation(conversationId)
            deleted.value = true
        }
    }

    private fun generate() {
        if (generation?.isActive == true) return
        generation = viewModelScope.launch {
            generating.value = true
            val history = repository.messages(conversationId).first().filter { it.isContext() }
            val request = history.lastOrNull()?.takeIf { it.role == Role.User }?.text
            // On a screen conversation, "tap Subscribe" becomes one action, run only after the user confirms.
            // "Open YouTube and search lofi" becomes a multi-step task, started only after the user agrees.
            if (request != null && proposeTask(request)) {
                generating.value = false
                return@launch
            }
            if (request != null && proposeScreenAction(request)) {
                generating.value = false
                return@launch
            }
            // A phone command ("turn on the flashlight") is carried out; anything else is answered.
            val command = try {
                history.lastOrNull()?.takeIf { it.role == Role.User }?.let { agent.handle(it.text) }
            } catch (cancelled: CancellationException) {
                generating.value = false
                throw cancelled
            }
            if (command != null) {
                withContext(NonCancellable) {
                    repository.addMessage(conversationId, Role.Assistant, command.text, MessageState.Complete)
                    generating.value = false
                    recordActivity(ActivityEntry(timestampMillis = clock(), kind = ActivityKind.Command, title = request.orEmpty(), detail = command.text, succeeded = command.succeeded))
                }
                if (speakReplies()) speech.speak(command.text)
                return@launch
            }
            val replyId = repository.addMessage(conversationId, Role.Assistant, "", MessageState.Streaming)
            val text = StringBuilder()
            var state = MessageState.Complete
            var failure: ChatFailure? = null
            var tokens = 0
            try {
                engine.reply(history, currentScreen.value).collect { event ->
                    when (event) {
                        is ChatEvent.Token -> {
                            text.append(event.text)
                            // Persist in small batches: smooth on screen, light on storage.
                            if (++tokens % FLUSH_EVERY_TOKENS == 0) {
                                repository.updateMessage(replyId, text.toString(), MessageState.Streaming)
                            }
                        }
                        ChatEvent.Done -> Unit
                        is ChatEvent.Failed -> {
                            state = MessageState.Failed
                            failure = event.failure
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                state = MessageState.Stopped
                throw cancelled
            } finally {
                withContext(NonCancellable) {
                    repository.updateMessage(replyId, text.toString(), state, failure)
                    generating.value = false
                }
            }
            if (state == MessageState.Complete && text.isNotBlank() && speakReplies()) speech.speak(text.toString())
        }
    }

    /**
     * Plans an action on the screen if [request] asks for one. Returns true when the request was
     * handled here: a confirmation is pending, or the user was told screen actions are off.
     */
    private suspend fun proposeScreenAction(request: String): Boolean {
        val control = screenControl ?: return false
        val shown = currentScreen.value ?: return false
        if (!control.looksLikeAction(request)) return false
        if (!control.allowed()) {
            withContext(NonCancellable) { repository.addMessage(conversationId, Role.Assistant, control.texts.disabled(), MessageState.Complete) }
            return true
        }
        val action = try {
            control.plan(request, shown)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            null
        } ?: return false
        val label = when (action) {
            is ScreenAction.Tap -> shown.elements.firstOrNull { it.id == action.elementId }?.label.orEmpty()
            is ScreenAction.Type -> shown.elements.firstOrNull { it.id == action.elementId }?.label.orEmpty()
            else -> ""
        }
        pendingAction.value = PendingScreenAction(action, label, shown.appName, request)
        return true
    }

    /**
     * Carries out the pending action. The screen calls this after stepping aside, so the app the
     * action is for is in front again.
     */
    fun confirmScreenAction() {
        val pending = pendingAction.value ?: return
        val control = screenControl ?: return
        val shown = currentScreen.value ?: return
        pendingAction.value = null
        generation = viewModelScope.launch {
            generating.value = true
            try {
                val result = control.actor.perform(shown, pending.action)
                val text = control.texts.result(pending, result)
                withContext(NonCancellable) { repository.addMessage(conversationId, Role.Assistant, text, MessageState.Complete) }
                control.notify(text)
                withContext(NonCancellable) {
                    val succeeded = result is ScreenActionResult.Done || (result is ScreenActionResult.Typed && result.confirmed)
                    recordActivity(ActivityEntry(timestampMillis = clock(), kind = ActivityKind.ScreenAction, title = pending.request, detail = text, succeeded = succeeded))
                }
                val after = when (result) {
                    is ScreenActionResult.Done -> result.after
                    is ScreenActionResult.Typed -> result.after
                    else -> null
                }
                if (after != null) {
                    currentScreen.value = after
                    rememberScreen(after)
                }
            } finally {
                generating.value = false
            }
        }
    }

    private fun proposeTask(request: String): Boolean {
        val control = taskControl ?: return false
        if (!control.looksLikeTask(request) || !control.available()) return false
        pendingTask.value = request
        return true
    }

    /**
     * Runs the agreed task. The screen calls this after stepping aside. Progress is written into
     * one reply as it happens; a sensitive step brings MINDROID back to ask.
     */
    fun startTask() {
        val control = taskControl ?: return
        val goal = pendingTask.value ?: return
        pendingTask.value = null
        generation = viewModelScope.launch {
            generating.value = true
            val replyId = repository.addMessage(conversationId, Role.Assistant, control.texts.starting(), MessageState.Streaming)
            val lines = mutableListOf<String>()
            var ending: TaskEvent = TaskEvent.Stopped(TaskStopReason.UserStopped)
            control.setStopHandler {
                generation?.cancel()
                true
            }
            try {
                control.newRunner(::askAboutStep).run(goal).collect { event ->
                    if (event is TaskEvent.Step) {
                        lines += (if (event.succeeded) "✓ " else "✗ ") + event.description
                        repository.updateMessage(replyId, lines.joinToString("\n"), MessageState.Streaming)
                        control.notify(event.description)
                    } else {
                        ending = event
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    control.setStopHandler(null)
                    stepAnswer?.cancel()
                    stepAnswer = null
                    stepQuestion.value = null
                    val last = control.texts.ending(ending)
                    val all = (lines + last).joinToString("\n")
                    repository.updateMessage(replyId, all, MessageState.Complete)
                    control.notify(last)
                    recordActivity(
                        ActivityEntry(timestampMillis = clock(), kind = ActivityKind.Task, title = goal, detail = all, succeeded = ending is TaskEvent.Finished),
                    )
                    generating.value = false
                }
            }
        }
    }

    /** Pauses the task on a sensitive step until the user answers in MINDROID. */
    private suspend fun askAboutStep(description: String): Boolean {
        val answer = CompletableDeferred<Boolean>()
        stepAnswer = answer
        stepQuestion.value = description
        taskControl?.bringToFront(conversationId)
        return try {
            answer.await()
        } finally {
            stepQuestion.value = null
            stepAnswer = null
        }
    }

    /** The user's answer about a paused step. The screen steps aside first when continuing. */
    fun answerStep(proceed: Boolean) {
        stepAnswer?.complete(proceed)
    }

    fun cancelTask() {
        val control = taskControl ?: return
        if (pendingTask.value == null) return
        pendingTask.value = null
        viewModelScope.launch {
            repository.addMessage(conversationId, Role.Assistant, control.texts.notStarted(), MessageState.Complete)
        }
    }

    fun cancelScreenAction() {
        val control = screenControl ?: return
        if (pendingAction.value == null) return
        pendingAction.value = null
        viewModelScope.launch {
            repository.addMessage(conversationId, Role.Assistant, control.texts.cancelled(), MessageState.Complete)
        }
    }

    override fun onCleared() {
        speech.stop()
        forgetScreen()
        // With history off, a conversation exists only while it is open.
        cleanupScope.launch {
            if (!repository.isPersistent(conversationId)) repository.deleteConversation(conversationId)
        }
    }

    companion object {
        private const val FLUSH_EVERY_TOKENS = 4

        /**
         * @param bringToFront overrides how a paused task asks about a sensitive step; the
         *   floating panel opens itself instead of switching to the app.
         */
        fun factory(conversationId: Long, bringToFront: ((Long) -> Unit)? = null) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as MindroidApplication).container
                ConversationViewModel(
                    conversationId = conversationId,
                    repository = container.storage.conversations,
                    engine = container.chatEngine,
                    agent = container.commandAgent,
                    aiStatus = container.localAiStatus,
                    cleanupScope = container.applicationScope,
                    recognizer = container.speechRecognizer,
                    speech = container.speechOutput,
                    speakReplies = { container.settingsState.value.speakReplies },
                    voiceAvailable = container.voiceAvailable,
                    screen = container.screenContexts[conversationId],
                    forgetScreen = { container.screenContexts.forget(conversationId) },
                    rememberScreen = { container.screenContexts[conversationId] = it },
                    screenControl = container.screenControl,
                    taskControl = bringToFront?.let { container.taskControl.copy(bringToFront = it) } ?: container.taskControl,
                    recordActivity = container::recordActivity,
                )
            }
        }
    }
}

private data class Flags(
    val generating: Boolean,
    val deleted: Boolean,
    val listening: VoiceListening,
    val voiceProblem: VoiceFailure?,
    val prompts: Prompts,
)

/** What the conversation is waiting on the user for. */
private data class Prompts(
    val action: PendingScreenAction?,
    val screen: ScreenContext?,
    val task: String?,
    val stepQuestion: String?,
)

/** Messages the model should see: the user's words and finished (or stopped) replies. */
private fun ChatMessage.isContext(): Boolean =
    role == Role.User || (state != MessageState.Failed && text.isNotBlank())
