package uk.org.rundell.glucorelay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import uk.org.rundell.glucorelay.ui.GlucoRelayNavHost
import uk.org.rundell.glucorelay.ui.theme.GlucoRelayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GlucoRelayTheme {
                GlucoRelayNavHost()
            }
        }
    }
}
