package uk.org.rundell.glucorelay.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Reading::class, UploadQueueEntry::class],
    version = 2, // v2: added UploadQueueEntry.sentAtUtcMillis
    exportSchema = false,
)
abstract class GlucoRelayDatabase : RoomDatabase() {
    abstract fun readingDao(): ReadingDao
    abstract fun uploadQueueDao(): UploadQueueDao

    companion object {
        @Volatile private var instance: GlucoRelayDatabase? = null

        fun getInstance(context: Context): GlucoRelayDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GlucoRelayDatabase::class.java,
                    "glucorelay.db",
                )
                    // Pre-release, no real users/backend yet - acceptable to wipe local
                    // debug-trail data across schema changes rather than write migrations.
                    .fallbackToDestructiveMigration(true)
                    .build().also { instance = it }
            }
    }
}
