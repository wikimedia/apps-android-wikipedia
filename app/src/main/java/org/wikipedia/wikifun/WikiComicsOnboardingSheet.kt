package org.wikipedia.wikifun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.components.AppButton
import org.wikipedia.compose.components.FadeInAsyncImage
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.LocalWikipediaColor
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsSeries
import org.wikipedia.theme.Theme

private val promoBackgroundColor = Color(0xFFC65A4B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiComicsOnboardingSheet(
    series: RemoteConfigWikiComicsSeries,
    onReadNowClick: () -> Unit,
    onDismissRequest: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = promoBackgroundColor
    ) {
        WikiComicsOnboardingContent(series = series, onReadNowClick = onReadNowClick)
    }
}

@Composable
fun WikiComicsOnboardingContent(
    series: RemoteConfigWikiComicsSeries,
    onReadNowClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FadeInAsyncImage(
            model = series.coverImageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .padding(top = 16.dp)
                .fillMaxWidth()
                .aspectRatio(1.1f)
                .rotate(-4f)
                .shadow(4.dp)
                .background(Color.White)
                .padding(8.dp)
        )
        WikiComicsOriginalSeriesBadge()
        Text(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 48.dp),
            text = stringResource(R.string.wiki_comics_onboarding_title, series.title),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            textAlign = TextAlign.Center
        )
        if (series.description.isNotEmpty()) {
            Text(
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
                text = series.description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
        AppButton(
            modifier = Modifier.padding(top = 16.dp),
            onClick = onReadNowClick,
            backgroundColor = Color.White,
            contentColor = LocalWikipediaColor.current.progressiveColor
        ) {
            Icon(
                modifier = Modifier.size(24.dp),
                painter = painterResource(R.drawable.ic_wiki_comics_24),
                contentDescription = null
            )
            Spacer(modifier = Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.wiki_comics_onboarding_read_now_button),
                style = MaterialTheme.typography.titleMedium
            )
        }
        Text(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 64.dp, bottom = 24.dp),
            text = stringResource(R.string.wiki_comics_onboarding_preferences_later_label),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Preview
@Composable
private fun WikiComicsOnboardingContentPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Column(modifier = Modifier.background(promoBackgroundColor)) {
            WikiComicsOnboardingContent(
                series = RemoteConfigWikiComicsSeries(
                    title = "Revision History",
                    description = "New episodes every Wednesday • created by Sunbug Studios"
                ),
                onReadNowClick = {}
            )
        }
    }
}
