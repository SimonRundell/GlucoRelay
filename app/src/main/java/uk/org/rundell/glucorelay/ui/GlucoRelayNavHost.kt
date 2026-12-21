package uk.org.rundell.glucorelay.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import uk.org.rundell.glucorelay.ui.screens.AboutScreen
import uk.org.rundell.glucorelay.ui.screens.SettingsScreen
import uk.org.rundell.glucorelay.ui.screens.SetupScreen
import uk.org.rundell.glucorelay.ui.screens.StatusScreen

/** Screen routes, per docs/DESIGN.md §6. */
object GlucoRelayRoute {
    const val SETUP = "setup"
    const val STATUS = "status"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

@Composable
fun GlucoRelayNavHost(navController: NavHostController = rememberNavController()) {
    // TODO: start at SETUP only on first run (no notification access granted yet / no
    // endpoint configured); start at STATUS otherwise. Decide via AppSettings once implemented.
    NavHost(navController = navController, startDestination = GlucoRelayRoute.SETUP) {
        composable(GlucoRelayRoute.SETUP) {
            SetupScreen(
                onSetupComplete = {
                    navController.navigate(GlucoRelayRoute.STATUS) {
                        popUpTo(GlucoRelayRoute.SETUP) { inclusive = true }
                    }
                },
            )
        }
        composable(GlucoRelayRoute.STATUS) {
            StatusScreen(
                onOpenSettings = { navController.navigate(GlucoRelayRoute.SETTINGS) },
            )
        }
        composable(GlucoRelayRoute.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAbout = { navController.navigate(GlucoRelayRoute.ABOUT) },
            )
        }
        composable(GlucoRelayRoute.ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
