package uk.org.rundell.glucorelay.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uk.org.rundell.glucorelay.GlucoRelayApp
import uk.org.rundell.glucorelay.data.Reading
import uk.org.rundell.glucorelay.data.UploadQueueEntry
import uk.org.rundell.glucorelay.worker.UploadWorker

/**
 * Listens for CamAPS FX's glucose notification. See docs/DESIGN.md §4.1-§4.5.
 *
 * Every parsed reading is persisted to the `readings` table (an append-only, capped
 * debug trail). Separately, the post-interval throttle (§4.4) decides whether enough
 * time has passed since the last upload to also enqueue it for delivery - most
 * readings are logged locally only and never queued, by design.
 */
class CamApsNotificationListener : NotificationListenerService() {

    private val parser: NotificationParser = CamApsNotificationParser()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!sbn.packageName.startsWith(CAMAPS_PACKAGE_PREFIX)) return

        val reading = parser.parse(this, sbn)
        if (reading == null) {
            Log.w(TAG, "could not parse a reading from ${sbn.packageName} (id=${sbn.id})")
            return
        }

        Log.d(TAG, "parsed reading: value=${reading.value} unit=${reading.unit} " +
            "trend=${reading.trend} raw=\"${reading.rawText}\"")

        val app = application as GlucoRelayApp
        scope.launch {
            val readingId = app.database.readingDao().insertAndPrune(
                Reading(
                    capturedAtUtcMillis = System.currentTimeMillis(),
                    value = reading.value,
                    unit = reading.unit,
                    trend = reading.trend,
                    rawText = reading.rawText,
                ),
            )
            maybeEnqueueUpload(app, readingId)
        }
    }

    /** Post-interval throttle: docs/DESIGN.md §4.4. */
    private suspend fun maybeEnqueueUpload(app: GlucoRelayApp, readingId: Long) {
        val now = System.currentTimeMillis()
        val intervalMillis = app.settings.postIntervalMinutes.first() * 60_000L
        val lastPostedAt = app.settings.getLastPostedAtUtcMillis()

        if (now - lastPostedAt < intervalMillis) {
            Log.d(TAG, "within post interval, not queuing (last posted ${now - lastPostedAt}ms ago)")
            return
        }

        val queueEntryId = app.database.uploadQueueDao().insert(UploadQueueEntry(readingId = readingId))
        app.settings.setLastPostedAtUtcMillis(now)
        UploadWorker.enqueue(app, queueEntryId)
        Log.d(TAG, "queued reading $readingId for upload (queue entry $queueEntryId)")
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        Log.d(TAG, "listener connected")
    }

    override fun onListenerDisconnected() {
        Log.w(TAG, "listener disconnected")
    }

    companion object {
        private const val TAG = "CamApsListener"
        const val CAMAPS_PACKAGE_PREFIX = "com.camdiab"
    }
}
