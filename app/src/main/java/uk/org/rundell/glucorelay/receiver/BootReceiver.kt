package uk.org.rundell.glucorelay.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restarts RelayForegroundService after a reboot. See docs/DESIGN.md §4.6.
 * TODO: start the service once it does something (currently a no-op stub).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // TODO: not yet implemented
    }
}
