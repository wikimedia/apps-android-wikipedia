package org.wikipedia.compose.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import org.wikipedia.WikipediaApp
import org.wikipedia.theme.Theme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BaseTheme(
    currentTheme: Theme = WikipediaApp.instance.currentTheme,
    content: @Composable () -> Unit
) {
    val wikipediaColorSystem = when (currentTheme) {
        Theme.LIGHT -> LightColors
        Theme.DARK -> DarkColors
        Theme.BLACK -> BlackColors
        Theme.SEPIA -> SepiaColors
        Theme.SOLARIZED_LIGHT -> SolarizedLightColors
        Theme.SOLARIZED_DARK -> SolarizedDarkColors
    }

    val rippleConfig = RippleConfiguration(color = wikipediaColorSystem.overlayColor)

    CompositionLocalProvider(
        LocalWikipediaColor provides wikipediaColorSystem,
        LocalRippleConfiguration provides rippleConfig,
        LocalIndication provides ripple()
    ) {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.copy(
                primary = wikipediaColorSystem.progressiveColor,
                onPrimary = wikipediaColorSystem.onProgressiveColor,
                primaryContainer = wikipediaColorSystem.paperColor,
                onPrimaryContainer = wikipediaColorSystem.primaryColor,
                secondaryContainer = wikipediaColorSystem.additionColor,
                onSecondaryContainer = wikipediaColorSystem.progressiveColor,
                background = wikipediaColorSystem.backgroundColor,
                onBackground = wikipediaColorSystem.primaryColor,
                surface = wikipediaColorSystem.paperColor,
                onSurface = wikipediaColorSystem.primaryColor,
                surfaceVariant = wikipediaColorSystem.backgroundColor,
                onSurfaceVariant = wikipediaColorSystem.secondaryColor,
                outline = wikipediaColorSystem.borderColor,
                error = wikipediaColorSystem.destructiveColor,
                onError = wikipediaColorSystem.onProgressiveColor
            )
        ) {
            content()
        }
    }
}

object WikipediaTheme {
    val colors: WikipediaColor
        @Composable
        get() = LocalWikipediaColor.current
}
