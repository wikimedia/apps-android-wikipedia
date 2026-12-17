package org.wikipedia.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.wikipedia.Constants
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.activity.FragmentUtil.getCallback
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.extensions.instrument
import org.wikipedia.extensions.setLayoutDirectionByLang
import org.wikipedia.history.HistoryEntry
import org.wikipedia.readinglist.LongPressMenu
import org.wikipedia.search.SearchResultLongPressHandler.LongPressMenuItem
import org.wikipedia.search.interleave.InterleaveSearchAbTest
import org.wikipedia.search.interleave.InterleaveSearchAnalytics.QUERY_MAX_LENGTH
import org.wikipedia.util.FeedbackUtil
import org.wikipedia.util.StringUtil

class SearchResultsFragment : Fragment() {

    private var composeView: ComposeView? = null
    private val viewModel: SearchResultsViewModel by viewModels()
    private val interleaveSearchAbTest = InterleaveSearchAbTest()
    val isShowing get() = composeView?.visibility == View.VISIBLE

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.searchTermForLogging.collectLatest { query ->
                    if (!query.isNullOrEmpty()) {
                        interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
                            val isFromRecentSearch = viewModel.isFromRecentSearch
                            requireActivity().instrument?.submitInteraction("init",
                                actionSubtype = if (isFromRecentSearch) "recent_search" else null,
                                elementId = if (isFromRecentSearch) "search_result" else null,
                                actionContext = mapOf(
                                    "query" to query.take(QUERY_MAX_LENGTH),
                                    "query_trunc" to (query.length > QUERY_MAX_LENGTH)
                                )
                            )
                        }
                    }
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.firstPageResultsForLogging.collect { loadedList ->
                    submitExperimentResultsImpression(loadedList)
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.lexicalExtractsLoaded.collect { loadedExtract ->
                    interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
                        viewModel.submitResearchLexicalExtractLoadedEvent(loadedExtract, searchSessionToken)
                    }
                }
            }
        }

        return ComposeView(requireActivity()).apply {
            composeView = this
            setContent {
                BaseTheme {
                    SearchResultsScreen(
                        viewModel = viewModel,
                        modifier = Modifier.fillMaxSize(),
                        onNavigateToTitle = { result, inNewTab, position, location ->

                            submitExperimentResultClick(result, position)

                            callback()?.navigateToTitle(
                                item = result.pageTitle,
                                inNewTab = inNewTab,
                                position = position,
                                location = location,
                                highlightText = getHighlightText(result)
                            )
                        },
                        onItemLongClick = { view, searchResult, position ->
                            val entry =
                                HistoryEntry(searchResult.pageTitle, HistoryEntry.SOURCE_SEARCH)
                            LongPressMenu(
                                view,
                                callback = SearchResultLongPressHandler(callback(), position, getHighlightText(searchResult)) { menuItem ->
                                    submitLongPressMenuEvent(menuItem, searchResult, position)
                                }
                            ).show(entry)
                        },
                        onRelevanceClick = { result, isRelevant ->
                            if (viewModel.rateResult(result.pageId, isRelevant)) {
                                submitFeedbackEvent(result, isRelevant)
                                val message = requireContext().getString(result.pageTitle, R.string.semantic_search_results_feedback_submitted_message)
                                FeedbackUtil.makeSnackbar(requireActivity(), message)
                                    .apply { view.setLayoutDirectionByLang(result.pageTitle.wikiSite.languageCode) }
                                    .show()
                            }
                        },
                        onCloseSearch = { requireActivity().finish() },
                        onRetrySearch = {
                            viewModel.refreshSearchResults()
                        },
                        onLanguageClick = { position ->
                            if (isAdded && position >= 0) {
                                (requireParentFragment() as SearchFragment).setUpLanguageScroll(
                                    position
                                )
                            }
                        },
                        onLoading = { enabled ->
                            callback()?.onSearchProgressBar(enabled)
                        },
                        onSemanticSearchInfoClick = {
                            interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
                                requireActivity().instrument?.submitInteraction("click",
                                    elementId = "info_button"
                                )
                            }
                            callback()?.showSemanticSearchInfoDialog()
                        }
                    )
                }
            }
        }
    }

    fun show() {
        composeView?.visibility = View.VISIBLE
    }

    fun hide() {
        composeView?.visibility = View.GONE
        viewModel.requestScrollToTop()
    }

    fun startSearch(term: String?, force: Boolean, isFromRecentSearch: Boolean) {
        if (!force && viewModel.searchTerm.value == term && viewModel.languageCode.value == searchLanguageCode) {
            return
        }

        requireActivity().instrument?.setDefaultMediaWikiData(WikiSite.forLanguageCode(searchLanguageCode).dbName())
        viewModel.updateLanguageCode(searchLanguageCode)
        viewModel.updateSearchTerm(if (term.isNullOrBlank()) "" else term)
        viewModel.isFromRecentSearch = isFromRecentSearch

        // If user changes the language, make sure to turn off hybrid search screen.
        if (force) {
            viewModel.refreshSearchResults()
        }
    }

    fun clearSearch() {
        viewModel.updateSearchTerm("")
    }

    private fun callback(): SearchResultCallback? {
        return getCallback(this, SearchResultCallback::class.java)
    }

    // The experiment events describe the interleaved list when it is shown, and the standard list otherwise.
    private fun submitExperimentResultsImpression(loadedList: SearchResultsViewModel.LoadedResultsList) {
        interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
            requireActivity().instrument?.submitInteraction("impression",
                elementId = "search_result",
                actionContext = loadedList.resultsActionContext
            )
            viewModel.submitResearchResultsEvent(loadedList, searchSessionToken)
        }
    }

    private fun submitExperimentResultClick(result: SearchResult, index: Int, actionSubtype: String? = null) {
        interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
            val position = viewModel.getExperimentPosition(result, index)
            requireActivity().instrument?.submitInteraction("click",
                actionSubtype = actionSubtype,
                elementId = "search_result",
                actionContext = viewModel.getExperimentResultActionContext(result, position)
            )
            viewModel.submitResearchClickEvent(result, position, searchSessionToken)
        }
    }

    // Semantic results open scrolled to the matched passage, however the result is opened.
    private fun getHighlightText(result: SearchResult): String? {
        return if (result.type == SearchResult.SearchResultType.SEMANTIC)
            StringUtil.extractStringFromStyle("searchmatch", result.snippet) else null
    }

    private fun submitLongPressMenuEvent(menuItem: LongPressMenuItem, result: SearchResult, index: Int) {
        when (menuItem) {
            LongPressMenuItem.OPEN -> submitExperimentResultClick(result, index, "feature_menu_open")
            LongPressMenuItem.OPEN_IN_NEW_TAB -> submitExperimentResultClick(result, index, "feature_menu_new_tab")
            LongPressMenuItem.SAVE -> submitSaveMenuClick(result)
            LongPressMenuItem.SHARE -> submitFeatureMenuClick("article_share")
            LongPressMenuItem.COPY_LINK -> submitFeatureMenuClick("article_copy_link")
        }
    }

    // The menu has one save entry, which reads "Saved" when the article is already in a reading list.
    private fun submitSaveMenuClick(result: SearchResult) {
        viewLifecycleOwner.lifecycleScope.launch {
            val isArticleSaved = AppDatabase.instance.readingListPageDao().findPageInAnyList(result.pageTitle) != null
            submitFeatureMenuClick(if (isArticleSaved) "article_unsave" else "article_save")
        }
    }

    private fun submitFeatureMenuClick(elementId: String) {
        interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
            requireActivity().instrument?.submitInteraction("click",
                actionSubtype = "feature_menu",
                elementId = elementId
            )
        }
    }

    private fun submitFeedbackEvent(result: SearchResult, isRelevant: Boolean) {
        interleaveSearchAbTest.runIfEligible(viewModel.invokeSource) {
            val position = viewModel.getExperimentPosition(result)
            requireActivity().instrument?.submitInteraction("click",
                actionSubtype = "search_feedback",
                elementId = "feedback_submit",
                actionContext = viewModel.getExperimentResultActionContext(result, position, mapOf("score" to if (isRelevant) 1 else 0))
            )
        }
    }

    // Shared with the TestKitchen search funnel, so the research events can be joined to it.
    private val searchSessionToken get() = requireActivity().instrument?.funnel?.token.orEmpty()

    fun setInvokeSource(invokeSource: Constants.InvokeSource) {
        viewModel.invokeSource = invokeSource
    }

    private val searchLanguageCode
        get() =
            if (isAdded) (requireParentFragment() as SearchFragment).searchLanguageCode else WikipediaApp.instance.languageState.appLanguageCode

    override fun onDestroyView() {
        super.onDestroyView()
        composeView = null
    }
}
