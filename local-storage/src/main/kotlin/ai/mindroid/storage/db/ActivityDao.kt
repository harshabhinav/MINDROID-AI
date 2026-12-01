package ai.mindroid.storage.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** One entry of the activity log (database version 2). */
@Entity(tableName = "activity")
internal data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val kind: String,
    val title: String,
    val detail: String,
    val succeeded: Boolean,
)

@Dao
internal interface ActivityDao {
    @Query("SELECT * FROM activity ORDER BY timestamp DESC, id DESC LIMIT 500")
    fun recent(): Flow<List<ActivityEntity>>

    @Insert
    suspend fun insert(entry: ActivityEntity)

    @Query("DELETE FROM activity")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM activity")
    suspend fun count(): Int
}
