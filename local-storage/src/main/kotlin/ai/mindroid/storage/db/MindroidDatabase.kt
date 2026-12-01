package ai.mindroid.storage.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local database. Version 2 (Phase 7) adds the activity log; every upgrade keeps the user's
 * conversations through an explicit migration, never a destructive rebuild.
 */
@Database(
    entities = [ConversationEntity::class, MessageEntity::class, ActivityEntity::class],
    version = 2,
    exportSchema = false,
)
internal abstract class MindroidDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao

    abstract fun activityDao(): ActivityDao

    companion object {
        const val NAME = "mindroid.db"

        /** Must match the SQL Room generates for [ActivityEntity] (checked against the generated code). */
        const val CREATE_ACTIVITY_TABLE =
            "CREATE TABLE IF NOT EXISTS `activity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`timestamp` INTEGER NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`detail` TEXT NOT NULL, `succeeded` INTEGER NOT NULL)"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_ACTIVITY_TABLE)
            }
        }

        fun create(context: Context): MindroidDatabase =
            Room.databaseBuilder(context.applicationContext, MindroidDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
