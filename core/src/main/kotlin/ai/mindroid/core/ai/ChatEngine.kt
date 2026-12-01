package ai.mindroid.core.ai

import ai.mindroid.core.conversation.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Produces assistant replies from the conversation so far. */
interface ChatEngine {
    /**
     * Streams the reply. Collect cancellation stops generation. With [screen], the model answers
     * about what was on the phone's screen.
     */
    fun reply(history: List<ChatMessage>, screen: ScreenContext? = null): Flow<ChatEvent>
}

sealed interface ChatEvent {
    /** A piece of generated text, appended in order. */
    data class Token(val text: String) : ChatEvent

    data object Done : ChatEvent

    data class Failed(val failure: ChatFailure) : ChatEvent
}

enum class ChatFailure {
    /** No on-device language model is installed. */
    NoModelInstalled,

    /** A model is installed but could not be loaded. */
    ModelLoadFailed,

    /** The phone ran out of memory while generating. */
    OutOfMemory,

    Unknown,
}

/**
 * The engine in use while no model is installed: it says so and never invents a reply.
 * Replaced by the on-device llama.cpp engine in Phase 4.
 */
class NoModelChatEngine : ChatEngine {
    override fun reply(history: List<ChatMessage>, screen: ScreenContext?): Flow<ChatEvent> =
        flowOf(ChatEvent.Failed(ChatFailure.NoModelInstalled))
}
