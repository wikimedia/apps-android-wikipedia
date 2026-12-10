package org.wikipedia.bridge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.page.PageTitle
import org.wikipedia.theme.Theme

@Composable
fun FullscreenMediaOverlay(
    fileTitle: PageTitle?,
    onGoToFilePage: (PageTitle) -> Unit
) {
    if (fileTitle == null) {
        return
    }
    var menuExpanded by remember { mutableStateOf(false) }
    Box(
        // In fullscreen, the WebView's media controls show a button in the top-right corner,
        // independently of any display cutout. We should keep our overlay button below it.
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets(top = 52.dp)))
            .padding(8.dp)
    ) {
        Box(modifier = Modifier.align(Alignment.TopEnd)) {
            IconButton(
                modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape),
                onClick = { menuExpanded = true }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_more_vert_white_24dp),
                    contentDescription = stringResource(R.string.menu_feed_overflow_label),
                    tint = Color.White
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = WikipediaTheme.colors.paperColor
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.menu_fullscreen_media_visit_file_page),
                            style = MaterialTheme.typography.bodyLarge,
                            color = WikipediaTheme.colors.primaryColor
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToFilePage(fileTitle)
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FullscreenMediaOverlayPreview() {
    BaseTheme(currentTheme = Theme.DARK) {
        FullscreenMediaOverlay(
            fileTitle = PageTitle.preview(),
            onGoToFilePage = {}
        )
    }
}
