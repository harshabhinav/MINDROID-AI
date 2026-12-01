package ai.mindroid.storage

import ai.mindroid.core.activity.ActivityLog
import ai.mindroid.core.conversation.ConversationRepository
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.storage.db.MindroidDatabase
import android.content.Context
import java.io.File

/** Bytes used on this phone, for the privacy dashboard. */
data class StorageUsage(
    val conversationsBytes: Long,
    val modelsBytes: Long,
    val cacheBytes: Long,
    /** Everything in MINDROID's private app storage. */
    val totalBytes: Long,
)

/** Entry point to everything MINDROID keeps on the phone. */
class LocalStorage(context: Context) {

    private val appContext = context.applicationContext
    private val database = MindroidDatabase.create(appContext)

    val conversations: ConversationRepository = RoomConversationRepository(database.conversationDao())
    val settings: SettingsRepository = DataStoreSettingsRepository(appContext)

    /** What MINDROID did on the phone (database version 2). */
    val activity: ActivityLog = RoomActivityLog(database.activityDao())

    /** Where downloaded model files live (Phase 4). */
    val modelsDirectory: File get() = File(appContext.filesDir, MODELS_DIR)

    /** Measures storage. Walks directories: call off the main thread. */
    fun usage(): StorageUsage {
        val databaseFile = appContext.getDatabasePath(MindroidDatabase.NAME)
        val conversationsBytes = listOf("", "-wal", "-shm").sumOf { suffix ->
            File(databaseFile.path + suffix).let { if (it.exists()) it.length() else 0L }
        }
        return StorageUsage(
            conversationsBytes = conversationsBytes,
            modelsBytes = sizeOf(modelsDirectory),
            cacheBytes = sizeOf(appContext.cacheDir),
            totalBytes = sizeOf(appContext.dataDir),
        )
    }

    /** Deletes conversations, resets settings and empties the cache. Models are kept. */
    suspend fun clearAll() {
        conversations.deleteAll()
        activity.clear()
        settings.reset()
        appContext.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun sizeOf(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private companion object {
        const val MODELS_DIR = "models"
    }
}
