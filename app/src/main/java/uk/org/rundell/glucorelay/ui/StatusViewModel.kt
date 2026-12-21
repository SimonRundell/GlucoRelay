package uk.org.rundell.glucorelay.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import uk.org.rundell.glucorelay.GlucoRelayApp
import uk.org.rundell.glucorelay.data.Reading
import uk.org.rundell.glucorelay.data.UploadStatus
import uk.org.rundell.glucorelay.worker.UploadWorker

/** Backs StatusScreen with real data (docs/DESIGN.md §4.3, §4.5, §6). */
class StatusViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as GlucoRelayApp
    private val readingDao = app.database.readingDao()
    private val uploadQueueDao = app.database.uploadQueueDao()

    val latestReading: StateFlow<Reading?> = readingDao.latest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val pendingCount: StateFlow<Int> = uploadQueueDao.pendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val failedCount: StateFlow<Int> = uploadQueueDao.failedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val lastSyncedAtUtcMillis: StateFlow<Long?> = uploadQueueDao.lastSentAtUtcMillis()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Re-attempts every FAILED queue entry once; any that fail again are dropped rather than re-stuck. */
    fun retryFailedUploads() {
        viewModelScope.launch {
            uploadQueueDao.failed().forEach { entry ->
                uploadQueueDao.update(entry.copy(status = UploadStatus.PENDING, lastError = null))
                UploadWorker.enqueue(getApplication(), entry.id, isManualRetry = true)
            }
        }
    }
}
