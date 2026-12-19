package uk.org.rundell.glucorelay.service

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Keep-alive foreground service showing a persistent low-priority status notification
 * ("GlucoRelay - last reading X at HH:MM, synced"). See docs/DESIGN.md §4.6.
 *
 * TODO: build the status notification (POST_NOTIFICATIONS, Android 13+), call
 * startForeground() with foregroundServiceType dataSync, and observe the readings/
 * upload_queue Room tables to keep the notification text current.
 */
class RelayForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
