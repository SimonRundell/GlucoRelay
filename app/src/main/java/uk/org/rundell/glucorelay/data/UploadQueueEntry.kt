package uk.org.rundell.glucorelay.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class UploadStatus { PENDING, SENT, FAILED }

/** Durable upload queue so a network blip never silently drops a reading. See docs/DESIGN.md §4.3. */
@Entity(tableName = "upload_queue")
data class UploadQueueEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val readingId: Long,
    val status: UploadStatus = UploadStatus.PENDING,
    val attempts: Int = 0,
    val lastError: String? = null,
    val sentAtUtcMillis: Long? = null,
)
