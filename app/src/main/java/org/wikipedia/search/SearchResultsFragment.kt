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
import org.wikipedia.analytics.ABTest
import org.wikipedia.analytics.testkitchen.TestKitchenAdapter
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.extensions.instrument
import org.wikipedia.extensions.setLayoutDirectionByLang
import org.wikipedia.history.HistoryEntry
import org.wikipedia.readinglist.LongPressMenu
import org.wikipedia.search.interleave.InterleaveSearchAbTest
import org.wikipedia.util.FeedbackUtil
import org.wikipedia.util.StringUtil

class SearchResultsFragment : Fragment() {

    private var composeView: ComposeView? = null
    private val viewModel: SearchResultsViewModel by viewModels()
    private val interleaveSearchAbTest = InterleaveSearchAbTest() // TODO: need to revisit this for instrumentation.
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
                        interleaveSearchAbTest.runIfEligible {
                            val isFromRecentSearch = viewModel.isFromRecentSearch
                            requireActivity().instrument?.submitInteraction("init",
                                actionSubtype = if (isFromRecentSearch) "recent_search" else null,
                                elementId = if (isFromRecentSearch) "search_result" else null,
                                actionContext = mapOf(
                                    "query" to query,
                                    "query_trunc" to (query.length > 256)
                                )
                            )
                        }
                    }
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.lexicalResultsForLogging.collectLatest { data ->
                    if (data != null) {
                        requireActivity().instrument?.submitInteraction(
                            "show_search_result",
                            actionContext = viewModel.getStandardEventActionContext()
                        )
                        submitInterleaveLexicalResultEvent("impression")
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

                            requireActivity().instrument?.submitInteraction("search_result_click",
                                pageData = TestKitchenAdapter.getPageData(result.pageTitle),
                                actionContext = viewModel.getStandardEventActionContext(result)
                            )

                            submitInterleaveLexicalResultEvent("click", result)

                            callback()?.navigateToTitle(
                                item = result.pageTitle,
                                inNewTab = inNewTab,
                                position = position,
                                location = location,
                                highlightText = if (result.type == SearchResult.SearchResultType.SEMANTIC)
                                    StringUtil.extractStringFromStyle("searchmatch", result.snippet) else null
                            )
                        },
                        onItemLongClick = { view, searchResult, position ->
                            val entry =
                                HistoryEntry(searchResult.pageTitle, HistoryEntry.SOURCE_SEARCH)
                            LongPressMenu(
                                view,
                                callback = SearchResultLongPressHandler(callback(), position)
                            ).show(entry)
                        },
                        onRelevanceClick = { result, isRelevant ->
                            if (viewModel.rateResult(result.pageId, isRelevant)) {
                                // TODO: send the query, search type and chosen card with the rating, once instrumentation is defined.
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
                            interleaveSearchAbTest.runIfEligible {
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

    private fun callback(): SearchResultCallback? {
        return getCallback(this, SearchResultCallback::class.java)
    }

    private fun submitInterleaveLexicalResultEvent(action: String, result: SearchResult? = null) {
        // TODO: need to revisit this for instrumentation.
        interleaveSearchAbTest.runIfEligible {
            val isTreatment = interleaveSearchAbTest.group == ABTest.GROUP_2
            requireActivity().instrument?.submitInteraction(action,
                elementId = "search_result",
                actionSubtype = "lexical_result",
                actionContext = if (isTreatment) viewModel.getSemanticEventActionContext(result) else viewModel.getStandardEventActionContext(result)
            )
        }
    }

    fun setInvokeSource(invokeSource: Constants.InvokeSource) {
        viewModel.invokeSource = invokeSource
    }

    fun setSemanticSearchId(searchId: String) {
        viewModel.lastXSearchIdSemantic = searchId
    }

    val isSemanticSearchFeedbackShown get() = viewModel.isSemanticSearchFeedbackShown

    fun onSemanticSearchFeedbackShown() {
        viewModel.isSemanticSearchFeedbackShown = true
    }

    private val searchLanguageCode
        get() =
            if (isAdded) (requireParentFragment() as SearchFragment).searchLanguageCode else WikipediaApp.instance.languageState.appLanguageCode

    override fun onDestroyView() {
        super.onDestroyView()
        composeView = null
    }
}
