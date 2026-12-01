package ai.mindroid.storage.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ConversationDao {

    @Query(
        """
        SELECT c.id, c.title, c.createdAt, c.updatedAt,
            (SELECT m.text FROM messages m WHERE m.conversationId = c.id AND m.text != ''
                ORDER BY m.id DESC LIMIT 1) AS lastMessage,
            (SELECT COUNT(*) FROM messages m WHERE m.conversationId = c.id) AS messageCount
        FROM conversations c
        WHERE c.persistent = 1
        ORDER BY c.updatedAt DESC
        """,
    )
    fun observeSummaries(): Flow<List<ConversationSummaryRow>>

    @Query(
        """
        SELECT c.id, c.title, c.createdAt, c.updatedAt,
            (SELECT m.text FROM messages m WHERE m.conversationId = c.id AND m.text != ''
                ORDER BY m.id DESC LIMIT 1) AS lastMessage,
            (SELECT COUNT(*) FROM messages m WHERE m.conversationId = c.id) AS messageCount
        FROM conversations c
        WHERE c.id = :id
        """,
    )
    fun observeSummary(id: Long): Flow<ConversationSummaryRow?>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY id")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Insert
    suspend fun insertConversation(entity: ConversationEntity): Long

    @Insert
    suspend fun insertMessage(entity: MessageEntity): Long

    @Query("UPDATE messages SET text = :text, state = :state, failure = :failure WHERE id = :id")
    suspend fun updateMessage(id: Long, text: String, state: String, failure: String?)

    @Query("UPDATE conversations SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("SELECT conversationId FROM messages WHERE id = :messageId")
    suspend fun conversationOf(messageId: Long): Long?

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)

    // Messages are removed explicitly as well, so deletion never depends on the SQLite
    // foreign-key pragma being enabled.
    @Query("DELETE FROM messages WHERE conversationId = :id")
    suspend fun deleteMessagesOf(id: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationRow(id: Long)

    @Transaction
    suspend fun deleteConversation(id: Long) {
        deleteMessagesOf(id)
        deleteConversationRow(id)
    }

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    @Transaction
    suspend fun deleteAll() {
        deleteAllMessages()
        deleteAllConversations()
    }

    @Query("DELETE FROM messages WHERE conversationId IN (SELECT id FROM conversations WHERE persistent = 0)")
    suspend fun deleteTemporaryMessages()

    @Query("DELETE FROM conversations WHERE persistent = 0")
    suspend fun deleteTemporaryConversations()

    @Transaction
    suspend fun purgeTemporary() {
        deleteTemporaryMessages()
        deleteTemporaryConversations()
    }

    @Query("SELECT persistent FROM conversations WHERE id = :id")
    suspend fun isPersistent(id: Long): Boolean?

    @Query("SELECT COUNT(*) FROM conversations WHERE persistent = 1")
    suspend fun conversationCount(): Int

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun messageCount(): Int
}
