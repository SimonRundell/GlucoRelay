package uk.org.rundell.glucorelay.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Append-only local debug trail of parsed readings. See docs/DESIGN.md §4.3. */
@Entity(tableName = "readings")
data class Reading(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val capturedAtUtcMillis: Long,
    val value: Double,
    val unit: String,
    val trend: String?,
    val rawText: String,
)
