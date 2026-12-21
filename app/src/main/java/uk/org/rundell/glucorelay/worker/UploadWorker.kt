package uk.org.rundell.glucorelay.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.flow.first
import uk.org.rundell.glucorelay.GlucoRelayApp
import uk.org.rundell.glucorelay.data.UploadQueueDao
import uk.org.rundell.glucorelay.data.UploadQueueEntry
import uk.org.rundell.glucorelay.data.UploadStatus
import uk.org.rundell.glucorelay.network.GlucoRelayApiClient
import uk.org.rundell.glucorelay.network.GlucoseReadingRequest
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Uploads one queued reading. See docs/DESIGN.md §4.5:
 *  - 2xx -> SENT
 *  - 4xx (except 429) -> FAILED, surfaced in diagnostics, not retried
 *  - 5xx / 429 / timeout -> left PENDING, retried via WorkManager backoff
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val queueEntryId = inputData.getLong(KEY_QUEUE_ENTRY_ID, -1L)
        if (queueEntryId == -1L) return Result.failure()
        val isManualRetry = inputData.getBoolean(KEY_IS_MANUAL_RETRY, false)

        val app = applicationContext as GlucoRelayApp
        val uploadQueueDao = app.database.uploadQueueDao()
        val readingDao = app.database.readingDao()

        val queueEntry = uploadQueueDao.getById(queueEntryId) ?: return Result.failure()
        val reading = readingDao.getById(queueEntry.readingId)
        if (reading == null) {
            uploadQueueDao.update(queueEntry.copy(status = UploadStatus.FAILED, lastError = "reading no longer exists"))
            return Result.failure()
        }

        val endpointUrl = app.settings.endpointUrl.first()
        if (endpointUrl.isBlank()) {
            uploadQueueDao.update(queueEntry.copy(status = UploadStatus.FAILED, lastError = "no endpoint URL configured"))
            return Result.failure()
        }

        val deviceId = app.settings.getOrCreateDeviceId()
        val apiKey = app.settings.getApiKey()
        val request = GlucoseReadingRequest(
            deviceId = deviceId,
            capturedAt = Instant.ofEpochMilli(reading.capturedAtUtcMillis).toString(),
            value = reading.value,
            unit = reading.unit,
            trend = reading.trend,
            clientReadingId = "$deviceId-${reading.id}",
        )

        return try {
            val response = GlucoRelayApiClient.service.postReading(
                url = endpointUrl,
                authorization = apiKey.takeIf { it.isNotBlank() }?.let { "Bearer $it" },
                reading = request,
            )
            handleResponse(uploadQueueDao, queueEntry, response.isSuccessful, response.code(), isManualRetry)
        } catch (e: IOException) {
            Log.w(TAG, "upload failed, will retry", e)
            uploadQueueDao.update(
                queueEntry.copy(attempts = queueEntry.attempts + 1, lastError = e.message ?: "IOException"),
            )
            Result.retry()
        }
    }

    private suspend fun handleResponse(
        dao: UploadQueueDao,
        entry: UploadQueueEntry,
        isSuccessful: Boolean,
        code: Int,
        isManualRetry: Boolean,
    ): Result {
        val attempts = entry.attempts + 1
        return when {
            isSuccessful -> {
                dao.update(
                    entry.copy(
                        status = UploadStatus.SENT,
                        attempts = attempts,
                        lastError = null,
                        sentAtUtcMillis = System.currentTimeMillis(),
                    ),
                )
                Result.success()
            }
            code == 429 || code in 500..599 -> {
                dao.update(entry.copy(attempts = attempts, lastError = "HTTP $code"))
                Result.retry()
            }
            isManualRetry -> {
                // A user-triggered retry that still fails isn't worth surfacing as FAILED again -
                // it already was, and the user just acknowledged that. Drop it instead of
                // leaving the diagnostics queue stuck in the same state forever.
                dao.delete(entry)
                Result.failure()
            }
            else -> {
                dao.update(entry.copy(status = UploadStatus.FAILED, attempts = attempts, lastError = "HTTP $code"))
                Result.failure()
            }
        }
    }

    companion object {
        private const val TAG = "UploadWorker"
        private const val KEY_QUEUE_ENTRY_ID = "queueEntryId"
        private const val KEY_IS_MANUAL_RETRY = "isManualRetry"

        fun enqueue(context: Context, queueEntryId: Long, isManualRetry: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<UploadWorker>()
                .setInputData(workDataOf(KEY_QUEUE_ENTRY_ID to queueEntryId, KEY_IS_MANUAL_RETRY to isManualRetry))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("upload-$queueEntryId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
