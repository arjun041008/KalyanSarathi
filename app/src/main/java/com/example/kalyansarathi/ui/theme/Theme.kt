/** Material 3 colour schemes and the [KalyanSarathiTheme] wrapper. */
package com.example.kalyansarathi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = KalyanPurpleDarkTheme,
    onPrimary = KalyanPurpleDark,
    primaryContainer = KalyanPurpleDark,
    onPrimaryContainer = KalyanPurpleContainer,
    secondary = KalyanSecondaryDarkTheme,
    onSecondary = KalyanOnSecondaryContainer,
    secondaryContainer = KalyanSecondary,
    onSecondaryContainer = KalyanSecondaryContainer,
    background = KalyanBackgroundDark,
    onBackground = KalyanPurpleDarkTheme,
    surface = KalyanSurfaceDark,
    onSurface = KalyanPurpleDarkTheme,
    surfaceVariant = KalyanSurfaceVariantDark,
    onSurfaceVariant = KalyanOutlineVariant,
    error = KalyanError,
    errorContainer = KalyanOnErrorContainer,
    onError = KalyanOnError,
    onErrorContainer = KalyanErrorContainer,
    outline = KalyanOutline
)

private val LightColorScheme = lightColorScheme(
    primary = KalyanPurple,
    onPrimary = KalyanOnPurple,
    primaryContainer = KalyanPurpleContainer,
    onPrimaryContainer = KalyanOnPurpleContainer,
    secondary = KalyanSecondary,
    onSecondary = KalyanOnSecondary,
    secondaryContainer = KalyanSecondaryContainer,
    onSecondaryContainer = KalyanOnSecondaryContainer,
    background = KalyanBackground,
    onBackground = KalyanOnBackground,
    surface = KalyanSurface,
    onSurface = KalyanOnSurface,
    surfaceVariant = KalyanSurfaceVariant,
    onSurfaceVariant = KalyanOnSurfaceVariant,
    error = KalyanError,
    errorContainer = KalyanErrorContainer,
    onError = KalyanOnError,
    onErrorContainer = KalyanOnErrorContainer,
    outline = KalyanOutline,
    outlineVariant = KalyanOutlineVariant
)

@Composable
fun KalyanSarathiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
