package uk.org.rundell.glucorelay.ui.screens

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uk.org.rundell.glucorelay.GlucoRelayApp
import uk.org.rundell.glucorelay.settings.AppSettings
import kotlin.math.roundToInt

/**
 * Endpoint URL, API key, post interval (1-5 min), re-grant notification access.
 * See docs/DESIGN.md §4.4, §4.7.
 *
 * Fields are edited locally and only persisted when "Save settings" is tapped -
 * a toast confirms the save rather than writing on every keystroke.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenAbout: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as GlucoRelayApp).settings }
    val scope = rememberCoroutineScope()

    var endpointUrl by remember { mutableStateOf("") }
    var postIntervalMinutes by remember { mutableStateOf(AppSettings.DEFAULT_POST_INTERVAL_MINUTES) }
    var apiKey by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        endpointUrl = settings.endpointUrl.first()
        postIntervalMinutes = settings.postIntervalMinutes.first()
        apiKey = settings.getApiKey()
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(
                value = endpointUrl,
                onValueChange = { endpointUrl = it },
                label = { Text("Endpoint URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                        Text(if (apiKeyVisible) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Column {
                Text("Post interval: $postIntervalMinutes min")
                Text(
                    "Actual sync frequency also depends on how often your sensor " +
                        "produces a new reading, whichever is less frequent.",
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = postIntervalMinutes.toFloat(),
                        onValueChange = { postIntervalMinutes = it.roundToInt() },
                        valueRange = AppSettings.MIN_POST_INTERVAL_MINUTES.toFloat()..AppSettings.MAX_POST_INTERVAL_MINUTES.toFloat(),
                        steps = AppSettings.MAX_POST_INTERVAL_MINUTES - AppSettings.MIN_POST_INTERVAL_MINUTES - 1,
                    )
                }
            }

            Button(onClick = {
                scope.launch {
                    settings.setEndpointUrl(endpointUrl)
                    settings.setApiKey(apiKey)
                    settings.setPostIntervalMinutes(postIntervalMinutes)
                    Toast.makeText(context, "Settings saved", Toast.LENGTH_SHORT).show()
                }
            }) {
                Text("Save settings")
            }

            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }) {
                Text("Re-grant notification access")
            }

            OutlinedButton(onClick = onOpenAbout) {
                Text("About")
            }

            OutlinedButton(onClick = onBack) {
                Text("Back")
            }
        }
    }
}
