package ai.mindroid.core.activity

import kotlinx.coroutines.flow.Flow

enum class ActivityKind {
    /** A phone command such as an alarm or opening an app. */
    Command,

    /** One confirmed action on another app's screen. */
    ScreenAction,

    /** A multi-step task. */
    Task,
}

/** Something MINDROID did on the phone, written for the user. */
data class ActivityEntry(
    val id: Long = 0,
    val timestampMillis: Long,
    val kind: ActivityKind,
    /** What was asked, e.g. "open YouTube and search lofi". */
    val title: String,
    /** What happened, one line per step. */
    val detail: String,
    val succeeded: Boolean,
)

/** What MINDROID did, newest first. Only kept while conversation history is on. */
interface ActivityLog {
    fun entries(): Flow<List<ActivityEntry>>

    suspend fun add(entry: ActivityEntry)

    suspend fun clear()

    suspend fun count(): Int
}
