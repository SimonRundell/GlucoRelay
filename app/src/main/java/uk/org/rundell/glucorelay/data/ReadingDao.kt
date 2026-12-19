package uk.org.rundell.glucorelay.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingDao {
    @Insert
    suspend fun insert(reading: Reading): Long

    @Query("SELECT * FROM readings ORDER BY capturedAtUtcMillis DESC LIMIT 1")
    fun latest(): Flow<Reading?>

    @Query("SELECT * FROM readings WHERE id = :id")
    suspend fun getById(id: Long): Reading?

    @Query("DELETE FROM readings WHERE id NOT IN (SELECT id FROM readings ORDER BY capturedAtUtcMillis DESC LIMIT :keep)")
    suspend fun pruneOlderThan(keep: Int = RETENTION_LIMIT)

    /** Debug trail only (docs/DESIGN.md §4.3) - insert then cap at RETENTION_LIMIT rows. */
    @Transaction
    suspend fun insertAndPrune(reading: Reading): Long {
        val id = insert(reading)
        pruneOlderThan()
        return id
    }

    companion object {
        const val RETENTION_LIMIT = 500
    }
}
