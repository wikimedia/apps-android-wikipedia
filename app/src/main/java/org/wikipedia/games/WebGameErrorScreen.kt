package org.wikipedia.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.components.AppButton
import org.wikipedia.compose.components.AppTextButton
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.LocalWikipediaColor
import org.wikipedia.theme.Theme

/**
 * Shown when a game could not be loaded or its web content process ended, so the
 * player has a way forward instead of a blank screen.
 */
@Composable
fun WebGameErrorScreen(
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(LocalWikipediaColor.current.paperColor)
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.games_hub_web_game_error_title),
            style = MaterialTheme.typography.titleLarge,
            color = LocalWikipediaColor.current.primaryColor,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.games_hub_web_game_error_message),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalWikipediaColor.current.secondaryColor,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        AppButton(onClick = onRetry) {
            Text(text = stringResource(R.string.page_error_retry))
        }
        AppTextButton(onClick = onClose) {
            Text(text = stringResource(R.string.games_hub_web_game_error_close))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WebGameErrorScreenPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        WebGameErrorScreen(onRetry = {}, onClose = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun WebGameErrorScreenDarkPreview() {
    BaseTheme(currentTheme = Theme.DARK) {
        WebGameErrorScreen(onRetry = {}, onClose = {})
    }
}
