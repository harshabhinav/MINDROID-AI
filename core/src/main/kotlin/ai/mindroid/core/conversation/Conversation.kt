package ai.mindroid.core.conversation

import ai.mindroid.core.ai.ChatFailure
import kotlinx.coroutines.flow.Flow

data class Conversation(
    val id: Long,
    val title: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    /** Text of the newest non-empty message, for previews. */
    val lastMessage: String?,
    val messageCount: Int,
)

enum class Role { User, Assistant }

enum class MessageState {
    Complete,

    /** Tokens are still arriving from the local model. */
    Streaming,

    /** The user stopped generation; the text is what had arrived. */
    Stopped,

    /** No reply could be produced; see [ChatMessage.failure]. */
    Failed,
}

data class ChatMessage(
    val id: Long,
    val conversationId: Long,
    val role: Role,
    val text: String,
    val createdAtMillis: Long,
    val state: MessageState,
    val failure: ChatFailure? = null,
)

data class ConversationStats(val conversations: Int, val messages: Int)

/** Local conversation history. Nothing here ever leaves the device. */
interface ConversationRepository {
    /** Saved conversations, newest first. Temporary (history-off) conversations are excluded. */
    fun conversations(): Flow<List<Conversation>>

    fun conversation(id: Long): Flow<Conversation?>

    fun messages(conversationId: Long): Flow<List<ChatMessage>>

    /** @param persistent false when history is off: the conversation is deleted once closed. */
    suspend fun createConversation(title: String, persistent: Boolean): Long

    suspend fun addMessage(conversationId: Long, role: Role, text: String, state: MessageState): Long

    suspend fun updateMessage(id: Long, text: String, state: MessageState, failure: ChatFailure? = null)

    suspend fun deleteMessage(id: Long)

    suspend fun deleteConversation(id: Long)

    suspend fun deleteAll()

    /** Removes conversations created while history was off. */
    suspend fun purgeTemporary()

    suspend fun isPersistent(id: Long): Boolean

    suspend fun stats(): ConversationStats
}
