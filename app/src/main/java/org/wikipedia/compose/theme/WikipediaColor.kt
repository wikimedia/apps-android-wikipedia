package org.wikipedia.compose.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.wikipedia.compose.ComposeColors

@Immutable
data class WikipediaColor(
    val isDarkTheme: Boolean = false,
    val primaryColor: Color,
    val onProgressiveColor: Color,
    val paperColor: Color,
    val backgroundColor: Color,
    val inactiveColor: Color,
    val placeholderColor: Color,
    val secondaryColor: Color,
    val borderColor: Color,
    val progressiveColor: Color,
    val successColor: Color,
    val destructiveColor: Color,
    val warningColor: Color,
    val highlightColor: Color,
    val focusColor: Color,
    val additionColor: Color,
    val overlayColor: Color
)

val LocalWikipediaColor = staticCompositionLocalOf {
    WikipediaColor(
        primaryColor = Color.Unspecified,
        onProgressiveColor = Color.Unspecified,
        paperColor = Color.Unspecified,
        backgroundColor = Color.Unspecified,
        inactiveColor = Color.Unspecified,
        placeholderColor = Color.Unspecified,
        secondaryColor = Color.Unspecified,
        borderColor = Color.Unspecified,
        progressiveColor = Color.Unspecified,
        successColor = Color.Unspecified,
        destructiveColor = Color.Unspecified,
        warningColor = Color.Unspecified,
        highlightColor = Color.Unspecified,
        focusColor = Color.Unspecified,
        additionColor = Color.Unspecified,
        overlayColor = Color.Unspecified,
    )
}

val LightColors = WikipediaColor(
    primaryColor = ComposeColors.Gray700,
    onProgressiveColor = ComposeColors.White,
    paperColor = ComposeColors.White,
    backgroundColor = ComposeColors.Gray100,
    inactiveColor = ComposeColors.Gray400,
    placeholderColor = ComposeColors.Gray500,
    secondaryColor = ComposeColors.Gray600,
    borderColor = ComposeColors.Gray200,
    progressiveColor = ComposeColors.Blue600,
    successColor = ComposeColors.Green700,
    destructiveColor = ComposeColors.Red700,
    warningColor = ComposeColors.Yellow700,
    highlightColor = ComposeColors.Yellow500_30,
    focusColor = ComposeColors.Orange500,
    additionColor = ComposeColors.Blue300_15,
    overlayColor = ComposeColors.Black_30
)

val DarkColors = WikipediaColor(
    isDarkTheme = true,
    primaryColor = ComposeColors.Gray200,
    onProgressiveColor = ComposeColors.Gray700,
    paperColor = ComposeColors.Gray700,
    backgroundColor = ComposeColors.Gray675,
    inactiveColor = ComposeColors.Gray500,
    placeholderColor = ComposeColors.Gray400,
    secondaryColor = ComposeColors.Gray300,
    borderColor = ComposeColors.Gray650,
    progressiveColor = ComposeColors.Blue300,
    successColor = ComposeColors.Green600,
    destructiveColor = ComposeColors.Red500,
    warningColor = ComposeColors.Orange500,
    highlightColor = ComposeColors.Yellow400_70,
    focusColor = ComposeColors.Orange500_50,
    additionColor = ComposeColors.Blue600_30,
    overlayColor = ComposeColors.Black_70
)

val BlackColors = WikipediaColor(
    isDarkTheme = true,
    primaryColor = ComposeColors.Gray200,
    onProgressiveColor = ComposeColors.Black,
    paperColor = ComposeColors.Black,
    backgroundColor = ComposeColors.Gray700,
    inactiveColor = ComposeColors.Gray500,
    placeholderColor = ComposeColors.Gray500,
    secondaryColor = ComposeColors.Gray300,
    borderColor = ComposeColors.Gray675,
    progressiveColor = ComposeColors.Blue300,
    successColor = ComposeColors.Green600,
    destructiveColor = ComposeColors.Red500,
    warningColor = ComposeColors.Orange500,
    highlightColor = ComposeColors.Yellow400_70,
    focusColor = ComposeColors.Orange500_50,
    additionColor = ComposeColors.Blue600_30,
    overlayColor = ComposeColors.Black_70
)

val SepiaColors = WikipediaColor(
    primaryColor = ComposeColors.Gray700,
    onProgressiveColor = ComposeColors.White,
    paperColor = ComposeColors.Beige100,
    backgroundColor = ComposeColors.Beige300,
    inactiveColor = ComposeColors.Taupe200,
    placeholderColor = ComposeColors.Taupe600,
    secondaryColor = ComposeColors.Gray600,
    borderColor = ComposeColors.Beige400,
    progressiveColor = ComposeColors.Blue600,
    successColor = ComposeColors.Green700,
    destructiveColor = ComposeColors.Red700,
    warningColor = ComposeColors.Yellow700,
    highlightColor = ComposeColors.Yellow500_30,
    focusColor = ComposeColors.Orange500,
    additionColor = ComposeColors.Blue300_15,
    overlayColor = ComposeColors.Black_30
)

val SolarizedLightColors = WikipediaColor(
    primaryColor = ComposeColors.SolarizedBase02,
    onProgressiveColor = ComposeColors.SolarizedBase3,
    paperColor = ComposeColors.SolarizedBase3,
    backgroundColor = ComposeColors.SolarizedBase2,
    inactiveColor = ComposeColors.SolarizedBase1,
    placeholderColor = ComposeColors.SolarizedBase01,
    secondaryColor = ComposeColors.SolarizedBase01,
    borderColor = ComposeColors.SolarizedBase00,
    progressiveColor = ComposeColors.SolarizedBlueLight,
    successColor = ComposeColors.SolarizedGreenLight,
    destructiveColor = ComposeColors.SolarizedRedLight,
    warningColor = ComposeColors.SolarizedYellowLight,
    highlightColor = ComposeColors.SolarizedYellow_30,
    focusColor = ComposeColors.SolarizedOrange,
    additionColor = ComposeColors.SolarizedBlue_15,
    overlayColor = ComposeColors.SolarizedBase03_30
)

val SolarizedDarkColors = WikipediaColor(
    isDarkTheme = true,
    primaryColor = ComposeColors.SolarizedBase1,
    onProgressiveColor = ComposeColors.SolarizedBase03,
    paperColor = ComposeColors.SolarizedBase03,
    backgroundColor = ComposeColors.SolarizedBase02,
    inactiveColor = ComposeColors.SolarizedBase01,
    placeholderColor = ComposeColors.SolarizedBase0,
    secondaryColor = ComposeColors.SolarizedBase0,
    borderColor = ComposeColors.SolarizedBase00,
    progressiveColor = ComposeColors.SolarizedBlueDark,
    successColor = ComposeColors.SolarizedGreenDark,
    destructiveColor = ComposeColors.SolarizedRedDark,
    warningColor = ComposeColors.SolarizedOrangeDark,
    highlightColor = ComposeColors.SolarizedYellow_70,
    focusColor = ComposeColors.SolarizedOrangeDark,
    additionColor = ComposeColors.SolarizedBlue_30,
    overlayColor = ComposeColors.SolarizedBase03_70
)

@Composable
fun WikipediaColor.shimmerColors(): List<Color> {
    return if (isDarkTheme) {
        listOf(
            borderColor.copy(alpha = 0.3f),
            inactiveColor.copy(alpha = 0.5f),
            borderColor.copy(alpha = 0.3f)
        )
    } else {
        listOf(
            borderColor.copy(alpha = 0.6f),
            backgroundColor.copy(alpha = 0.8f),
            borderColor.copy(alpha = 0.6f)
        )
    }
}
