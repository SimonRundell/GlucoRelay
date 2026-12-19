package uk.org.rundell.glucorelay.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import uk.org.rundell.glucorelay.data.Reading
import uk.org.rundell.glucorelay.data.UploadQueueEntry
import uk.org.rundell.glucorelay.settings.AppSettings
import uk.org.rundell.glucorelay.worker.UploadWorker
import kotlin.math.roundToInt

private const val TEST_READING_VALUE = 5.5
private const val TEST_READING_URL = "https://httpbin.org/post"

/**
 * Endpoint URL, API key, post interval (1-5 min), re-grant notification access.
 * See docs/DESIGN.md §4.4, §4.7.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as GlucoRelayApp).settings }
    val scope = rememberCoroutineScope()

    var endpointUrl by remember { mutableStateOf("") }
    var postIntervalMinutes by remember { mutableStateOf(AppSettings.DEFAULT_POST_INTERVAL_MINUTES) }
    var apiKey by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var testReadingStatus by remember { mutableStateOf("") }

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
            OutlinedTextField(
                value = endpointUrl,
                onValueChange = {
                    endpointUrl = it
                    scope.launch { settings.setEndpointUrl(it) }
                },
                label = { Text("Endpoint URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    settings.setApiKey(it)
                },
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
                    "Effective cadence is max(this, your sensor's own update interval) - " +
                        "see docs/DESIGN.md §4.4.",
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = postIntervalMinutes.toFloat(),
                        onValueChange = { postIntervalMinutes = it.roundToInt() },
                        onValueChangeFinished = {
                            scope.launch { settings.setPostIntervalMinutes(postIntervalMinutes) }
                        },
                        valueRange = AppSettings.MIN_POST_INTERVAL_MINUTES.toFloat()..AppSettings.MAX_POST_INTERVAL_MINUTES.toFloat(),
                        steps = AppSettings.MAX_POST_INTERVAL_MINUTES - AppSettings.MIN_POST_INTERVAL_MINUTES - 1,
                    )
                }
            }

            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }) {
                Text("Re-grant notification access")
            }

            Column {
                TextButton(onClick = {
                    val app = context.applicationContext as GlucoRelayApp
                    scope.launch {
                        val readingId = app.database.readingDao().insertAndPrune(
                            Reading(
                                capturedAtUtcMillis = System.currentTimeMillis(),
                                value = TEST_READING_VALUE,
                                unit = "mmol/L",
                                trend = null,
                                rawText = "TEST - synthetic diagnostic value, not a real CamAPS FX reading",
                            ),
                        )
                        val queueEntryId = app.database.uploadQueueDao().insert(UploadQueueEntry(readingId = readingId))
                        UploadWorker.enqueue(app, queueEntryId, overrideUrl = TEST_READING_URL)
                        testReadingStatus = "Queued synthetic test reading ($TEST_READING_VALUE mmol/L) to $TEST_READING_URL - check Logcat tag UploadWorker"
                    }
                }) {
                    Text("Send test reading (diagnostic)")
                }
                Text(
                    "Sends one fake value ($TEST_READING_VALUE mmol/L, clearly tagged as synthetic) " +
                        "to a scratch test endpoint - never your real configured endpoint above, and " +
                        "no real captured reading is ever sent by this button.",
                )
                if (testReadingStatus.isNotEmpty()) {
                    Text(testReadingStatus)
                }
            }

            TextButton(onClick = onBack) {
                Text("Back")
            }
        }
    }
}
