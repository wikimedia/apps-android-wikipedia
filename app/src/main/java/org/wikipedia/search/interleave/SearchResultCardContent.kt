package org.wikipedia.search.interleave

import androidx.compose.ui.text.AnnotatedString
import org.wikipedia.compose.extensions.toAnnotatedStringWithBoldQuery
import org.wikipedia.search.SearchResult
import org.wikipedia.util.DateUtil
import org.wikipedia.util.StringUtil
import java.util.Date

// Wikis that show the last update instead of the reference count, as in Dive, since the attribution API does not
// give reference counts for all of their articles. Remove a wiki once its reference counts are reliable.
private val WIKIS_WITH_LAST_UPDATED_IN_PLACE_OF_REFERENCES = setOf("ar")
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

internal val SearchResult.searchType get() = if (type == SearchResult.SearchResultType.SEMANTIC) SearchType.SEMANTIC else SearchType.LEXICAL

/**
 * The display format that the card shows, as the result_state of the instrumentation spec (T441464).
 * A lexical card whose page summary has not arrived yet is "lex_loading", since its final format is not known.
 */
internal fun SearchResult.cardResultState(): String {
    if (searchType == SearchType.SEMANTIC) {
        return if (cardTrail() != null) "sem_snippet_section" else "sem_snippet_only"
    }
    return when {
        needsLeadText -> "lex_loading"
        cardExcerpt().isNotEmpty() -> "lex_extract"
        cardRedirectFrom() == null && cardDescription() != null -> "lex_description_only"
        else -> "lex_none"
    }
}

internal fun SearchResult.cardContributorCount(): Int? {
    return editCounts
}

internal fun SearchResult.cardReferenceCount(): Int? {
    return referenceCounts.takeUnless { showsLastUpdatedInPlaceOfReferences }
}

// A missing or unreadable date leaves the figure out, rather than showing a wrong one.
internal fun SearchResult.cardLastUpdated(): Date? {
    if (!showsLastUpdatedInPlaceOfReferences) {
        return null
    }
    return lastUpdated?.let { runCatching { DateUtil.iso8601DateParse(it) }.getOrNull() }
}

private val SearchResult.showsLastUpdatedInPlaceOfReferences
    get() = pageTitle.wikiSite.languageCode in WIKIS_WITH_LAST_UPDATED_IN_PLACE_OF_REFERENCES
