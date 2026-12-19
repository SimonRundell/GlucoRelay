package uk.org.rundell.glucorelay

import android.app.Application
import uk.org.rundell.glucorelay.data.GlucoRelayDatabase
import uk.org.rundell.glucorelay.settings.AppSettings

/**
 * Application entry point. TODO: initialise the WorkManager configuration here once
 * that's implemented (docs/DESIGN.md build order, steps 6-7).
 */
class GlucoRelayApp : Application() {

    val database: GlucoRelayDatabase by lazy { GlucoRelayDatabase.getInstance(this) }
    val settings: AppSettings by lazy { AppSettings(this) }

    override fun onCreate() {
        super.onCreate()
    }
}
