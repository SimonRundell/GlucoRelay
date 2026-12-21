package uk.org.rundell.glucorelay.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import uk.org.rundell.glucorelay.BuildConfig
import uk.org.rundell.glucorelay.R

/**
 * App identity, authorship, licence, and the medical disclaimer - all in one
 * place so they're always reachable, not just mentioned in the repo's docs.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // painterResource() can't load the adaptive-icon mipmap directly (it only
            // supports plain VectorDrawable/raster assets - see ic_launcher.xml's
            // <adaptive-icon> root), so the background colour + foreground droplet are
            // recreated here the same way public/favicon.svg does for the web dashboard.
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(color = Color(0xFF1F5FBF), shape = RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "GlucoRelay logo",
                    modifier = Modifier.size(72.dp),
                )
            }

            Text("GlucoRelay", style = MaterialTheme.typography.headlineMedium)
            Text("Version ${BuildConfig.VERSION_NAME}")
            Text("By Simon Rundell (simon@rundell.org.uk), CodeMonkey Design")

            Text("Medical disclaimer", style = MaterialTheme.typography.titleLarge)
            Text(
                "GlucoRelay is an observational data relay only. It is not a certified " +
                    "medical device and must never be used to make treatment, dosing, or any " +
                    "other diabetes management decision. Always consult your diabetes care team " +
                    "or another qualified medical professional before acting on any data shown in " +
                    "this app. The author accepts no responsibility for actions taken on the basis " +
                    "of information displayed here.",
            )

            Text("Licence", style = MaterialTheme.typography.titleLarge)
            Text(
                "Released under Creative Commons Attribution-NonCommercial-ShareAlike 4.0 " +
                    "International (CC BY-NC-SA 4.0): you may share and adapt this app with " +
                    "attribution, for non-commercial purposes only, and any adaptation must be " +
                    "shared under the same licence.",
            )
            Text("Full terms: https://creativecommons.org/licenses/by-nc-sa/4.0/")

            OutlinedButton(onClick = onBack) {
                Text("Back")
            }
        }
    }
}
