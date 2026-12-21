package uk.org.rundell.glucorelay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import uk.org.rundell.glucorelay.ui.StatusViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Home screen: last reading, queue depth, last-synced time. See docs/DESIGN.md §4.3-§4.6, §6. */
@Composable
fun StatusScreen(onOpenSettings: () -> Unit) {
    val viewModel: StatusViewModel = viewModel()
    val reading by viewModel.latestReading.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()
    val failedCount by viewModel.failedCount.collectAsState()
    val lastSyncedAt by viewModel.lastSyncedAtUtcMillis.collectAsState()

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.UK) }

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("GlucoRelay - Status", style = MaterialTheme.typography.headlineMedium)
            if (reading == null) {
                Text("Last reading: -- (no notification captured yet)")
            } else {
                val r = reading!!
                Text("Last reading: ${r.value} ${r.unit}" + (r.trend?.let { " $it" } ?: ""))
                Text("Captured at: ${timeFormat.format(Date(r.capturedAtUtcMillis))}")
            }

            Text(queueSummary(pendingCount, failedCount))
            Text("Last synced: ${lastSyncedAt?.let { timeFormat.format(Date(it)) } ?: "never"}")

            if (failedCount > 0) {
                OutlinedButton(onClick = { viewModel.retryFailedUploads() }) {
                    Text("Retry failed uploads")
                }
            }

            OutlinedButton(onClick = onOpenSettings) {
                Text("Settings")
            }
        }
    }
}

private fun queueSummary(pending: Int, failed: Int): String = when {
    pending == 0 && failed == 0 -> "Queue: empty"
    failed == 0 -> "Queue: $pending pending"
    pending == 0 -> "Queue: $failed failed"
    else -> "Queue: $pending pending, $failed failed"
}
