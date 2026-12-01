package ai.mindroid.storage

import ai.mindroid.core.activity.ActivityEntry
import ai.mindroid.core.activity.ActivityKind
import ai.mindroid.core.activity.ActivityLog
import ai.mindroid.storage.db.ActivityDao
import ai.mindroid.storage.db.ActivityEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomActivityLog(private val dao: ActivityDao) : ActivityLog {

    override fun entries(): Flow<List<ActivityEntry>> = dao.recent().map { rows -> rows.map { it.toEntry() } }

    override suspend fun add(entry: ActivityEntry) = dao.insert(
        ActivityEntity(
            timestamp = entry.timestampMillis,
            kind = entry.kind.name,
            title = entry.title,
            detail = entry.detail,
            succeeded = entry.succeeded,
        ),
    )

    override suspend fun clear() = dao.deleteAll()

    override suspend fun count(): Int = dao.count()

    private fun ActivityEntity.toEntry() = ActivityEntry(
        id = id,
        timestampMillis = timestamp,
        kind = ActivityKind.entries.firstOrNull { it.name == kind } ?: ActivityKind.Command,
        title = title,
        detail = detail,
        succeeded = succeeded,
    )
}
