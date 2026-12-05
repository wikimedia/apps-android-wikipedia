package org.wikipedia.search.interleave

import androidx.compose.ui.text.AnnotatedString
import org.wikipedia.compose.extensions.toAnnotatedStringWithBoldQuery
import org.wikipedia.search.SearchResult
import org.wikipedia.util.StringUtil

// Remove a wiki once its reference counts become available.
private val WIKIS_WITHOUT_REFERENCE_COUNTS = setOf("ar")
private val WHITESPACE_REGEX = "\\s+".toRegex()

internal fun SearchResult.cardTitle(): AnnotatedString {
    return pageTitle.displayText.toAnnotatedStringWithBoldQuery(query = null)
}

internal fun SearchResult.cardDescription(): String? {
    return pageTitle.description?.trim()?.takeIf { it.isNotEmpty() }
}

internal fun SearchResult.cardRedirectFrom(): String? {
    return redirectFrom?.trim()?.takeIf { it.isNotEmpty() }
}

// The section name for section matches, or null for lead matches, where the card shows "Lead".
internal fun SearchResult.cardTrail(): String? {
    return sectionTitle?.let { StringUtil.removeHTMLTags(it).trim() }?.takeIf { it.isNotEmpty() }
}

// Drops the search-match highlight, which only appears in the article after a tap (US-3).
// Results without a search snippet, such as prefix matches, fall back to the lead from the page summary.
internal fun SearchResult.cardExcerpt(): String {
    val html = snippet?.takeIf { it.isNotBlank() } ?: leadText
    return StringUtil.removeHTMLTags(html).replace(WHITESPACE_REGEX, " ").trim()
}

// Null means the lead is not loaded yet; an empty lead means it was loaded but there is nothing to show.
internal val SearchResult.needsLeadText get() =
    type in LEXICAL_RESULT_TYPES && snippet.isNullOrBlank() && leadText == null

private val LEXICAL_RESULT_TYPES = setOf(SearchResult.SearchResultType.PREFIX, SearchResult.SearchResultType.FULL_TEXT)

internal fun SearchResult.cardThumbUrl(): String? {
    return pageTitle.thumbUrl?.takeIf { it.isNotEmpty() }
}

internal val SearchResult.searchType get() = if (type == SearchResult.SearchResultType.SEMANTIC) SearchType.SEMANTIC else SearchType.LEXICAL

/**
 * The display format that the card shows, as the result_state of the instrumentation spec (T441464).
 * A lead that is still loading counts as shown, since the card shows it once it arrives.
 */
internal fun SearchResult.cardResultState(): String {
    if (searchType == SearchType.SEMANTIC) {
        return if (cardTrail() != null) "sem_snippet_section" else "sem_snippet_only"
    }
    return when {
        needsLeadText || cardExcerpt().isNotEmpty() -> "lex_intro"
        cardRedirectFrom() == null && cardDescription() != null -> "lex_description_only"
        else -> "lex_none"
    }
}

internal fun SearchResult.cardContributorCount(): Int? {
    return editCounts
}

internal fun SearchResult.cardReferenceCount(): Int? {
    return referenceCounts.takeIf { pageTitle.wikiSite.languageCode !in WIKIS_WITHOUT_REFERENCE_COUNTS }
}
