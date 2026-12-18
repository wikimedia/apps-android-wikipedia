package org.wikipedia.wikifun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.components.AppButton
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.LocalWikipediaColor
import org.wikipedia.theme.Theme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiComicsAboutSheet(
    about: String,
    onAboutProjectClick: () -> Unit,
    onDismissRequest: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LocalWikipediaColor.current.paperColor
    ) {
        WikiComicsAboutContent(about = about, onAboutProjectClick = onAboutProjectClick)
    }
}

@Composable
fun WikiComicsAboutContent(
    about: String,
    onAboutProjectClick: () -> Unit
) {
    val colors = LocalWikipediaColor.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        if (about.isNotEmpty()) {
            Text(
                text = about,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.primaryColor
            )
        }
        AppButton(
            modifier = Modifier.padding(top = 16.dp),
            onClick = onAboutProjectClick,
            backgroundColor = colors.additionColor,
            contentColor = colors.progressiveColor
        ) {
            Text(
                text = stringResource(R.string.wiki_comics_about_project_button),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Preview
@Composable
private fun WikiComicsAboutContentPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Column(modifier = Modifier.background(LocalWikipediaColor.current.paperColor)) {
            WikiComicsAboutContent(
                about = "Nora Davis and Jude Kantak are art history graduates living in neighboring apartments in San Francisco. " +
                        "For nearly a year, they've developed a sweet, anonymous friendship through coffee, sticky notes, and brief hallway encounters. " +
                        "There's just one problem...",
                onAboutProjectClick = {}
            )
        }
    }
}
