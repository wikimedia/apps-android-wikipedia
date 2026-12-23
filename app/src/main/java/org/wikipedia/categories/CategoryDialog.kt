package org.wikipedia.categories

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import org.wikipedia.Constants
import org.wikipedia.R
import org.wikipedia.compose.components.error.WikiErrorClickEvents
import org.wikipedia.compose.components.error.WikiErrorView
import org.wikipedia.compose.extensions.composeFromHtml
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.setLayoutDirectionByLang
import org.wikipedia.page.ExtendedBottomSheetDialogFragment
import org.wikipedia.page.PageTitle
import org.wikipedia.theme.Theme
import org.wikipedia.util.Resource
import org.wikipedia.util.StringUtil

class CategoryDialog : ExtendedBottomSheetDialogFragment() {
    private val viewModel: CategoryDialogViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setLayoutDirectionByLang(viewModel.pageTitle.wikiSite.languageCode)
            setContent {
                BaseTheme {
                    val uiState by viewModel.uiState.collectAsState()
                    CategoryDialogContent(
                        pageTitle = viewModel.pageTitle.displayText,
                        uiState = uiState,
                        onCategoryClick = { category ->
                            startActivity(CategoryActivity.newIntent(requireActivity(), category))
                        },
                        onDismiss = { dismiss() }
                    )
                }
            }
        }
    }

    companion object {
        fun newInstance(title: PageTitle): CategoryDialog {
            return CategoryDialog().apply { arguments = bundleOf(Constants.ARG_TITLE to title) }
        }
    }
}

@Composable
fun CategoryDialogContent(
    pageTitle: String,
    uiState: Resource<List<PageTitle>>,
    onCategoryClick: (PageTitle) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val minHeight = dimensionResource(R.dimen.bottomSheetPeekHeight)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
        ) {
            CategoryDialogHeader(pageTitle = pageTitle)
            HorizontalDivider(
                thickness = 0.5.dp,
                color = WikipediaTheme.colors.borderColor
            )
            when (uiState) {
                is Resource.Success if uiState.data.isNotEmpty() -> {
                    val categories = uiState.data
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(rememberNestedScrollInteropConnection())
                    ) {
                        itemsIndexed(
                            items = categories,
                            key = { index, item -> "${item.prefixedText}_$index" }
                        ) { index, category ->
                            CategoryItemRow(
                                title = StringUtil.removeNamespace(category.displayText),
                                onClick = { onCategoryClick(category) }
                            )
                            if (index < categories.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = WikipediaTheme.colors.borderColor
                                )
                            }
                        }
                    }
                }
                is Resource.Success -> {
                    Text(
                        text = stringResource(R.string.page_no_categories),
                        color = WikipediaTheme.colors.primaryColor,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                    )
                }
                is Resource.Error -> {
                    WikiErrorView(
                        caught = uiState.throwable,
                        errorClickEvents = WikiErrorClickEvents(
                            backClickListener = onDismiss
                        )
                    )
                }
                else -> Unit
            }
        }
        if (uiState is Resource.Loading) {
            CircularProgressIndicator(
                color = WikipediaTheme.colors.progressiveColor,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
private fun CategoryDialogHeader(pageTitle: String) {
    val formattedPageTitle = remember(pageTitle) {
        AnnotatedString.composeFromHtml(
            htmlString = pageTitle,
            linkStyles = null,
            highlightStyle = null
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_category_black_24dp),
            contentDescription = null,
            tint = WikipediaTheme.colors.secondaryColor,
            modifier = Modifier.size(24.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.action_item_categories),
                color = WikipediaTheme.colors.primaryColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formattedPageTitle,
                color = WikipediaTheme.colors.primaryColor,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun CategoryItemRow(
    title: String,
    onClick: () -> Unit
) {
    val formattedTitle = remember(title) {
        AnnotatedString.composeFromHtml(
            htmlString = title,
            linkStyles = null,
            highlightStyle = null
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 16.dp)
    ) {
        Text(
            text = formattedTitle,
            color = WikipediaTheme.colors.primaryColor,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CategoryDialogContentPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        CategoryDialogContent(
            pageTitle = "Android (operating system)",
            uiState = Resource.Success(
                listOf(
                    PageTitle("Category:Android (operating system)", WikiSite.forLanguageCode("en")),
                    PageTitle("Category:Mobile operating systems", WikiSite.forLanguageCode("en"))
                )
            ),
            onCategoryClick = {},
            onDismiss = {}
        )
    }
}
