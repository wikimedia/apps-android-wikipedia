package org.wikipedia.search.interleave

import androidx.compose.ui.text.font.FontStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle
import org.wikipedia.search.SearchResult
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class SearchResultCardContentTest {

    @Test
    fun testSemanticExcerptIsPassageWithoutMarkup() {
        val result = result(SearchResult.SearchResultType.SEMANTIC, snippet = "The <span class=\"searchmatch\">tower</span> is <a href=\"./Tall\">tall</a>.")
        assertEquals("The tower is tall.", result.cardExcerpt())
    }

    @Test
    fun testLeadParagraphsFlowAsOnePassage() {
        val result = result(SearchResult.SearchResultType.PREFIX, leadText = "<p>First paragraph.</p>\n<p>Second<br/>line.</p><ul><li>Item</li></ul>")
        assertEquals("First paragraph. Second line. Item", result.cardExcerpt())
    }

    @Test
    fun testLexicalExcerptIsLeadEvenWithSearchSnippet() {
        val result = result(SearchResult.SearchResultType.FULL_TEXT, snippet = "The <span class=\"searchmatch\">match</span>.", leadText = "The lead.")
        assertEquals("The lead.", result.cardExcerpt())
        assertEquals("The lead.", result(SearchResult.SearchResultType.PREFIX, snippet = "A match", leadText = "The lead.").cardExcerpt())
    }

    @Test
    fun testLexicalExcerptIgnoresSnippetUntilLeadLoads() {
        assertEquals("", result(SearchResult.SearchResultType.FULL_TEXT, snippet = "A match").cardExcerpt())
    }

    @Test
    fun testLexicalResultWithoutLoadedLeadNeedsLead() {
        assertTrue(result(SearchResult.SearchResultType.PREFIX).needsLeadText)
        assertTrue(result(SearchResult.SearchResultType.FULL_TEXT, snippet = "").needsLeadText)
        assertTrue(result(SearchResult.SearchResultType.FULL_TEXT, snippet = "A match").needsLeadText)
        assertTrue(result(SearchResult.SearchResultType.PREFIX, snippet = "A match").needsLeadText)
    }

    @Test
    fun testResultWithLoadedLeadOrNonLexicalNeedsNoLead() {
        assertFalse(result(SearchResult.SearchResultType.PREFIX, leadText = "").needsLeadText)
        assertFalse(result(SearchResult.SearchResultType.FULL_TEXT, snippet = "A match", leadText = "The lead.").needsLeadText)
        assertFalse(result(SearchResult.SearchResultType.SEMANTIC).needsLeadText)
        assertFalse(result(SearchResult.SearchResultType.HISTORY).needsLeadText)
    }

    @Test
    fun testEmptyLeadHasNoExcerpt() {
        assertEquals("", result(SearchResult.SearchResultType.PREFIX, leadText = "").cardExcerpt())
        assertEquals("", result(SearchResult.SearchResultType.PREFIX).cardExcerpt())
    }

    @Test
    fun testTitleKeepsFormatting() {
        val title = result(SearchResult.SearchResultType.PREFIX, displayText = "<i>Titanic</i> (film)").cardTitle()
        assertEquals("Titanic (film)", title.text)
        assertTrue(title.spanStyles.any { it.item.fontStyle == FontStyle.Italic && it.start == 0 && it.end == "Titanic".length })
    }

    @Test
    fun testBlankDescriptionIsHidden() {
        assertNull(result(SearchResult.SearchResultType.PREFIX, description = " ").cardDescription())
    }

    @Test
    fun testRedirectFrom() {
        assertEquals("JFK", result(SearchResult.SearchResultType.PREFIX, redirectFrom = " JFK ").cardRedirectFrom())
        assertNull(result(SearchResult.SearchResultType.PREFIX, redirectFrom = " ").cardRedirectFrom())
        assertNull(result(SearchResult.SearchResultType.SEMANTIC).cardRedirectFrom())
    }

    @Test
    fun testTrail() {
        assertEquals("History", result(SearchResult.SearchResultType.SEMANTIC, sectionTitle = "<b>History</b>").cardTrail())
        assertNull(result(SearchResult.SearchResultType.SEMANTIC, sectionTitle = " ").cardTrail())
        assertNull(result(SearchResult.SearchResultType.PREFIX).cardTrail())
    }

    @Test
    fun testLexicalTrailIsAlwaysLead() {
        assertNull(result(SearchResult.SearchResultType.FULL_TEXT, sectionTitle = "Tour Eiffel").cardTrail())
        assertNull(result(SearchResult.SearchResultType.PREFIX, sectionTitle = "Tour Eiffel").cardTrail())
    }

    @Test
    fun testThumbnail() {
        assertEquals("https://example", result(SearchResult.SearchResultType.SEMANTIC, thumbUrl = "https://example").cardThumbUrl())
        assertNull(result(SearchResult.SearchResultType.PREFIX, thumbUrl = "").cardThumbUrl())
    }

    @Test
    fun testMissingCountOnlyHidesThatFigure() {
        val result = result(SearchResult.SearchResultType.PREFIX, editCounts = 3, referenceCounts = null)
        assertEquals(3, result.cardContributorCount())
        assertNull(result.cardReferenceCount())
    }

    @Test
    fun testArabicShowsLastUpdatedInPlaceOfReferences() {
        val result = result(SearchResult.SearchResultType.SEMANTIC, languageCode = "ar", editCounts = 10, referenceCounts = 5, lastUpdated = LAST_UPDATED)
        assertEquals(10, result.cardContributorCount())
        assertNull(result.cardReferenceCount())
        assertEquals(Instant.parse(LAST_UPDATED), result.cardLastUpdated()?.toInstant())
    }

    @Test
    fun testOtherWikisShowReferencesAndNotLastUpdated() {
        val result = result(SearchResult.SearchResultType.SEMANTIC, languageCode = "ja", referenceCounts = 5, lastUpdated = LAST_UPDATED)
        assertEquals(5, result.cardReferenceCount())
        assertNull(result.cardLastUpdated())
    }

    @Test
    fun testMissingOrUnreadableLastUpdatedIsHidden() {
        assertNull(result(SearchResult.SearchResultType.SEMANTIC, languageCode = "ar", lastUpdated = null).cardLastUpdated())
        assertNull(result(SearchResult.SearchResultType.SEMANTIC, languageCode = "ar", lastUpdated = "not a date").cardLastUpdated())
    }

    @Test
    fun testZeroReferencesIsShown() {
        assertEquals(0, result(SearchResult.SearchResultType.PREFIX, referenceCounts = 0).cardReferenceCount())
    }

    @Test
    fun testSemanticResultState() {
        assertEquals("sem_snippet_section", result(SearchResult.SearchResultType.SEMANTIC, snippet = "A passage", sectionTitle = "History").cardResultState())
        assertEquals("sem_snippet_only", result(SearchResult.SearchResultType.SEMANTIC, snippet = "A passage").cardResultState())
    }

    @Test
    fun testLexicalResultState() {
        assertEquals("lex_extract", result(SearchResult.SearchResultType.PREFIX, leadText = "The lead.", description = "A city").cardResultState())
        assertEquals("lex_description_only", result(SearchResult.SearchResultType.PREFIX, leadText = "", description = "A city").cardResultState())
        assertEquals("lex_none", result(SearchResult.SearchResultType.PREFIX, leadText = "").cardResultState())
        // A redirect replaces the description on the card.
        assertEquals("lex_none", result(SearchResult.SearchResultType.PREFIX, leadText = "", description = "A city", redirectFrom = "JFK").cardResultState())
    }

    @Test
    fun testLexicalResultWithLeadStillLoadingIsLoading() {
        assertEquals("lex_loading", result(SearchResult.SearchResultType.PREFIX).cardResultState())
        assertEquals("lex_loading", result(SearchResult.SearchResultType.FULL_TEXT, snippet = "A match").cardResultState())
    }

    private fun result(
        type: SearchResult.SearchResultType,
        languageCode: String = "fr",
        displayText: String? = null,
        description: String? = null,
        snippet: String? = null,
        leadText: String? = null,
        sectionTitle: String? = null,
        thumbUrl: String? = null,
        editCounts: Int? = null,
        referenceCounts: Int? = null,
        redirectFrom: String? = null,
        lastUpdated: String? = null
    ): SearchResult {
        val pageTitle = PageTitle("Test", WikiSite.forLanguageCode(languageCode)).apply {
            displayText?.let { this.displayText = it }
            this.description = description
            this.thumbUrl = thumbUrl
        }
        return SearchResult(
            pageTitle = pageTitle,
            redirectFrom = redirectFrom,
            type = type,
            snippet = snippet,
            sectionTitle = sectionTitle,
            editCounts = editCounts,
            referenceCounts = referenceCounts,
            lastUpdated = lastUpdated,
            leadText = leadText
        )
    }

    companion object {
        private const val LAST_UPDATED = "2026-11-21T01:36:38Z"
    }
}
