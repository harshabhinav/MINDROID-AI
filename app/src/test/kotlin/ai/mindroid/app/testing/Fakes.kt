package ai.mindroid.app.testing

import ai.mindroid.core.ai.ChatEngine
import ai.mindroid.core.ai.ChatEvent
import ai.mindroid.core.ai.ChatFailure
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.conversation.ChatMessage
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.core.conversation.ConversationRepository
import ai.mindroid.core.conversation.ConversationStats
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.settings.MotionPreference
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.core.settings.ThemeMode
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.core.voice.SpeechOutput
import ai.mindroid.core.voice.SpeechRecognizer
import ai.mindroid.core.voice.VoiceEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeConversationRepository : ConversationRepository {
    private var nextId = 1L

    data class Row(val title: String, val persistent: Boolean)

    val conversationRows = MutableStateFlow<Map<Long, Row>>(emptyMap())
    val messageRows = MutableStateFlow<List<ChatMessage>>(emptyList())

    override fun conversations(): Flow<List<Conversation>> =
        combine(conversationRows, messageRows) { rows, messages ->
            rows.filterValues { it.persistent }.map { (id, row) -> summary(id, row, messages) }
        }

    override fun conversation(id: Long): Flow<Conversation?> =
        combine(conversationRows, messageRows) { rows, messages -> rows[id]?.let { summary(id, it, messages) } }

    override fun messages(conversationId: Long): Flow<List<ChatMessage>> =
        messageRows.map { messages -> messages.filter { it.conversationId == conversationId } }

    override suspend fun createConversation(title: String, persistent: Boolean): Long {
        val id = nextId++
        conversationRows.update { it + (id to Row(title, persistent)) }
        return id
    }

    override suspend fun addMessage(conversationId: Long, role: Role, text: String, state: MessageState): Long {
        val id = nextId++
        messageRows.update { it + ChatMessage(id, conversationId, role, text, 0L, state) }
        return id
    }

    override suspend fun updateMessage(id: Long, text: String, state: MessageState, failure: ChatFailure?) {
        messageRows.update { list -> list.map { if (it.id == id) it.copy(text = text, state = state, failure = failure) else it } }
    }

    override suspend fun deleteMessage(id: Long) {
        messageRows.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun deleteConversation(id: Long) {
        conversationRows.update { it - id }
        messageRows.update { list -> list.filterNot { it.conversationId == id } }
    }

    override suspend fun deleteAll() {
        conversationRows.value = emptyMap()
        messageRows.value = emptyList()
    }

    override suspend fun purgeTemporary() {
        conversationRows.value.filterValues { !it.persistent }.keys.forEach { deleteConversation(it) }
    }

    override suspend fun isPersistent(id: Long): Boolean = conversationRows.value[id]?.persistent ?: false

    override suspend fun stats() = ConversationStats(conversationRows.value.count { it.value.persistent }, messageRows.value.size)

    fun messagesOf(conversationId: Long) = messageRows.value.filter { it.conversationId == conversationId }

    private fun summary(id: Long, row: Row, messages: List<ChatMessage>): Conversation {
        val own = messages.filter { it.conversationId == id }
        return Conversation(id, row.title, 0L, 0L, own.lastOrNull { it.text.isNotEmpty() }?.text, own.size)
    }
}

class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state

    override suspend fun setThemeMode(mode: ThemeMode) = state.update { it.copy(themeMode = mode) }

    override suspend fun setMotion(preference: MotionPreference) = state.update { it.copy(motion = preference) }

    override suspend fun setSaveHistory(enabled: Boolean) = state.update { it.copy(saveHistory = enabled) }

    override suspend fun setVoiceModel(id: String) = state.update { it.copy(voiceModelId = id) }

    override suspend fun setLanguageModel(id: String) = state.update { it.copy(languageModelId = id) }

    override suspend fun setActOnScreen(enabled: Boolean) = state.update { it.copy(actOnScreen = enabled) }

    override suspend fun setFloatingAssistant(enabled: Boolean) = state.update { it.copy(floatingAssistant = enabled) }

    override suspend fun setSpeakReplies(enabled: Boolean) = state.update { it.copy(speakReplies = enabled) }

    override suspend fun reset() {
        state.value = UserSettings()
    }
}

/** Emits [tokens] one by one, [delayMillis] apart, then completes. */
class ScriptedChatEngine(private val tokens: List<String>, private val delayMillis: Long = 10L) : ChatEngine {
    var lastHistory: List<ChatMessage> = emptyList()
        private set

    var lastScreen: ScreenContext? = null
        private set

    override fun reply(history: List<ChatMessage>, screen: ScreenContext?): Flow<ChatEvent> = flow {
        lastHistory = history
        lastScreen = screen
        tokens.forEach {
            delay(delayMillis)
            emit(ChatEvent.Token(it))
        }
        emit(ChatEvent.Done)
    }
}

/** Plays back [events], one every [delayMillis], each time listening starts. */
class FakeSpeechRecognizer(
    var events: List<VoiceEvent> = emptyList(),
    private val delayMillis: Long = 10L,
) : SpeechRecognizer {
    var listens = 0
        private set

    override fun listen(): Flow<VoiceEvent> = flow {
        listens++
        events.forEach {
            delay(delayMillis)
            emit(it)
        }
    }
}

class FakeSpeechOutput : SpeechOutput {
    val spoken = mutableListOf<String>()
    var stops = 0
        private set

    override val speaking: StateFlow<Boolean> = MutableStateFlow(false)

    override fun speak(text: String) {
        spoken += text
    }

    override fun stop() {
        stops++
    }
}
