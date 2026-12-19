package uk.org.rundell.glucorelay.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = GlucoBlue,
    secondary = GlucoAccent,
    background = GlucoBackground,
    surface = GlucoSurface,
    error = GlucoDanger,
)

private val DarkColors = darkColorScheme(
    primary = GlucoBlue,
    secondary = GlucoAccent,
    error = GlucoDanger,
)

@Composable
fun GlucoRelayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = GlucoRelayTypography,
        content = content,
    )
}
