package ai.mindroid.storage

import ai.mindroid.core.ai.ChatFailure
import ai.mindroid.core.conversation.ChatMessage
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.core.conversation.ConversationRepository
import ai.mindroid.core.conversation.ConversationStats
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.storage.db.ConversationDao
import ai.mindroid.storage.db.ConversationEntity
import ai.mindroid.storage.db.ConversationSummaryRow
import ai.mindroid.storage.db.MessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomConversationRepository(
    private val dao: ConversationDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : ConversationRepository {

    override fun conversations(): Flow<List<Conversation>> =
        dao.observeSummaries().map { rows -> rows.map { it.toModel() } }

    override fun conversation(id: Long): Flow<Conversation?> =
        dao.observeSummary(id).map { it?.toModel() }

    override fun messages(conversationId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { rows -> rows.map { it.toModel() } }

    override suspend fun createConversation(title: String, persistent: Boolean): Long {
        val now = clock()
        return dao.insertConversation(
            ConversationEntity(title = title, createdAt = now, updatedAt = now, persistent = persistent),
        )
    }

    override suspend fun addMessage(conversationId: Long, role: Role, text: String, state: MessageState): Long {
        val now = clock()
        val id = dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role.name,
                text = text,
                createdAt = now,
                state = state.name,
                failure = null,
            ),
        )
        dao.touch(conversationId, now)
        return id
    }

    override suspend fun updateMessage(id: Long, text: String, state: MessageState, failure: ChatFailure?) {
        dao.updateMessage(id, text, state.name, failure?.name)
        dao.conversationOf(id)?.let { dao.touch(it, clock()) }
    }

    override suspend fun deleteMessage(id: Long) = dao.deleteMessage(id)

    override suspend fun deleteConversation(id: Long) = dao.deleteConversation(id)

    override suspend fun deleteAll() = dao.deleteAll()

    override suspend fun purgeTemporary() = dao.purgeTemporary()

    override suspend fun isPersistent(id: Long): Boolean = dao.isPersistent(id) ?: false

    override suspend fun stats(): ConversationStats =
        ConversationStats(conversations = dao.conversationCount(), messages = dao.messageCount())
}

private fun ConversationSummaryRow.toModel() = Conversation(
    id = id,
    title = title,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt,
    lastMessage = lastMessage,
    messageCount = messageCount,
)

private fun MessageEntity.toModel() = ChatMessage(
    id = id,
    conversationId = conversationId,
    role = Role.entries.firstOrNull { it.name == role } ?: Role.Assistant,
    text = text,
    createdAtMillis = createdAt,
    state = MessageState.entries.firstOrNull { it.name == state } ?: MessageState.Complete,
    failure = failure?.let { name -> ChatFailure.entries.firstOrNull { it.name == name } ?: ChatFailure.Unknown },
)
