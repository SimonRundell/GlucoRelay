package uk.org.rundell.glucorelay.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UploadQueueDao {
    @Insert
    suspend fun insert(entry: UploadQueueEntry): Long

    @Update
    suspend fun update(entry: UploadQueueEntry)

    @Delete
    suspend fun delete(entry: UploadQueueEntry)

    @Query("SELECT * FROM upload_queue WHERE status = 'PENDING'")
    suspend fun pending(): List<UploadQueueEntry>

    @Query("SELECT * FROM upload_queue WHERE status = 'FAILED'")
    suspend fun failed(): List<UploadQueueEntry>

    @Query("SELECT * FROM upload_queue WHERE id = :id")
    suspend fun getById(id: Long): UploadQueueEntry?

    @Query("SELECT COUNT(*) FROM upload_queue WHERE status = 'PENDING'")
    fun pendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM upload_queue WHERE status = 'FAILED'")
    fun failedCount(): Flow<Int>

    @Query("SELECT MAX(sentAtUtcMillis) FROM upload_queue WHERE status = 'SENT'")
    fun lastSentAtUtcMillis(): Flow<Long?>
}
