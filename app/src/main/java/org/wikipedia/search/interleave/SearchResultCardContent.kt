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

private val SearchResult.isLexical get() = type in setOf(SearchResult.SearchResultType.PREFIX, SearchResult.SearchResultType.FULL_TEXT)

// The section name for semantic section matches, or null where the card shows "Lead".
// Lexical results always show the lead from the page summary, so they never name a section.
internal fun SearchResult.cardTrail(): String? {
    if (isLexical) {
        return null
    }
    return sectionTitle?.let { StringUtil.removeHTMLTags(it).trim() }?.takeIf { it.isNotEmpty() }
}

// Drops the search-match highlight, which only appears in the article after a tap (US-3).
// Lexical results ignore their search snippet and always show the lead from the page summary.
internal fun SearchResult.cardExcerpt(): String {
    val html = if (isLexical) leadText else snippet
    return StringUtil.removeHTMLTags(html).replace(WHITESPACE_REGEX, " ").trim()
}

// Null means the lead is not loaded yet; an empty lead means it was loaded but there is nothing to show.
internal val SearchResult.needsLeadText get() = isLexical && leadText == null

internal fun SearchResult.cardThumbUrl(): String? {
    return pageTitle.thumbUrl?.takeIf { it.isNotEmpty() }
}

internal fun SearchResult.cardContributorCount(): Int? {
    return editCounts
}

internal fun SearchResult.cardReferenceCount(): Int? {
    return referenceCounts.takeIf { pageTitle.wikiSite.languageCode !in WIKIS_WITHOUT_REFERENCE_COUNTS }
}
