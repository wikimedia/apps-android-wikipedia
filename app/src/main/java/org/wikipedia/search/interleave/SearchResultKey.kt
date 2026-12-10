package org.wikipedia.search.interleave

import org.wikipedia.search.SearchResult

data class SearchResultKey(val languageCode: String, val pageId: Int)

val SearchResult.searchResultKey get() = SearchResultKey(pageTitle.wikiSite.languageCode, pageId)
