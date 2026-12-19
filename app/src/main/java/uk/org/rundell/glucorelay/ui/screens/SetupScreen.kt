package uk.org.rundell.glucorelay.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.org.rundell.glucorelay.notification.CamApsNotificationListener

/**
 * First-run setup: explain what the app does, grant notification access,
 * request battery-optimisation exemption, enter endpoint URL + API key.
 *
 * TODO (docs/DESIGN.md §4.7): endpoint URL + API key fields, saved via AppSettings
 * (DataStore + EncryptedSharedPreferences). Not needed yet to test the notification
 * listener (build-order step 2), so deferred.
 */
@Composable
fun SetupScreen(onSetupComplete: () -> Unit) {
    val context = LocalContext.current

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Set up GlucoRelay")
            Text(
                "GlucoRelay reads your glucose readings from CamAPS FX's notification " +
                    "and relays them to your own server. It never touches CamAPS FX itself.",
            )

            Button(onClick = {
                // Notification access is a special-access grant, not a runtime permission
                // dialog - this opens the system list where GlucoRelay can be enabled.
                // See docs/DESIGN.md §4.1.
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }) {
                Text("Grant notification access")
            }

            Button(onClick = {
                // Reliability measure so OEM battery management is less likely to kill
                // the listener/relay. See docs/DESIGN.md §4.6.
                val powerManager = context.getSystemService(PowerManager::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    powerManager?.isIgnoringBatteryOptimizations(context.packageName) != true
                ) {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}"),
                        ),
                    )
                }
            }) {
                Text("Ignore battery optimisation")
            }

            Text(
                "Diagnostics: check Logcat for tag \"${CamApsNotificationListener.CAMAPS_PACKAGE_PREFIX}\" " +
                    "or \"CamApsListener\" while CamAPS FX posts an update.",
            )

            Button(onClick = onSetupComplete) {
                Text("Continue")
            }
        }
    }
}
