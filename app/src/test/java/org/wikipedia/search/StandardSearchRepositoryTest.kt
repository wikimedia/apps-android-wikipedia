package org.wikipedia.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle

@RunWith(RobolectricTestRunner::class)
class StandardSearchRepositoryTest {

    @Test
    fun testPrefixMatchTakesSnippetFromFullTextDuplicate() {
        val merged = StandardSearchRepository.mergeDuplicates(listOf(
            result(1, SearchResult.SearchResultType.PREFIX),
            result(2, SearchResult.SearchResultType.PREFIX),
            result(1, SearchResult.SearchResultType.FULL_TEXT, snippet = "A match", sectionTitle = "History", fragment = "History")
        ))
        assertEquals(listOf(1, 2), merged.map { it.pageId })
        assertEquals(SearchResult.SearchResultType.PREFIX, merged[0].type)
        assertEquals("A match", merged[0].snippet)
        assertEquals("History", merged[0].sectionTitle)
        assertEquals("History", merged[0].pageTitle.fragment)
        assertNull(merged[1].snippet)
    }

    @Test
    fun testBlankFullTextSnippetIsNotTaken() {
        val merged = StandardSearchRepository.mergeDuplicates(listOf(
            result(1, SearchResult.SearchResultType.PREFIX),
            result(1, SearchResult.SearchResultType.FULL_TEXT, snippet = "", sectionTitle = "History")
        ))
        assertEquals(1, merged.size)
        assertNull(merged[0].snippet)
        assertNull(merged[0].sectionTitle)
    }

    private fun result(
        pageId: Int,
        type: SearchResult.SearchResultType,
        snippet: String? = null,
        sectionTitle: String? = null,
        fragment: String? = null
    ): SearchResult {
        return SearchResult(
            pageTitle = PageTitle("Page_$pageId", WikiSite.forLanguageCode("en")).also { it.fragment = fragment },
            redirectFrom = null,
            type = type,
            snippet = snippet,
            sectionTitle = sectionTitle,
            pageId = pageId
        )
    }
}
