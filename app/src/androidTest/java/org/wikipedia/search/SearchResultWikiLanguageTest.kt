package org.wikipedia.search

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wikipedia.base.utils.textLayoutResult
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle
import org.wikipedia.search.interleave.SearchResultCard
import org.wikipedia.theme.Theme

/**
 * text from the wiki is laid out by the wiki's language (line breaks, truncation, glyphs), not the device's,
 * Not in a test suite, so it only runs locally.
 */
@RunWith(AndroidJUnit4::class)
class SearchResultWikiLanguageTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun interleavedCardLaysOutWikiTextInTheWikiLanguage() {
        showCard(JA_SECTION_MATCH)
        assertLaidOutIn("ja", "ネコ")
        assertLaidOutIn("ja", "食肉目ネコ科の動物")
        assertLaidOutIn("ja", "眼・視覚")
        assertLaidOutIn("ja", "ネコの眼には輝板と呼ばれる層があり、わずかな光でも物を見ることができる。")
    }

    @Test
    fun interleavedCardFollowsTheLanguageOfEachWiki() {
        showCard(FR_SECTION_MATCH)
        assertLaidOutIn("fr", "Chat")
        assertNotEquals("Only Japanese gets strict line breaking", LineBreak.Strictness.Strict, styleOf("Chat").lineBreak.strictness)
    }

    @Test
    fun standardRowLaysOutWikiTextInTheWikiLanguage() {
        showStandardRow(JA_SECTION_MATCH)
        assertLaidOutIn("ja", "ネコ")
        assertLaidOutIn("ja", "食肉目ネコ科の動物")
    }

    private fun showCard(result: SearchResult) {
        composeTestRule.setContent {
            BaseTheme(currentTheme = Theme.LIGHT) {
                SearchResultCard(searchResult = result)
            }
        }
    }

    private fun showStandardRow(result: SearchResult) {
        composeTestRule.setContent {
            BaseTheme(currentTheme = Theme.LIGHT) {
                SearchResultPageItem(searchResultPage = result, searchTerm = null, onItemClick = {}, onItemLongClick = {})
            }
        }
    }

    private fun assertLaidOutIn(languageCode: String, text: String) {
        val style = styleOf(text)
        assertEquals("\"$text\" should be laid out in the wiki's language", LocaleList(languageCode), style.localeList)
        if (languageCode == "ja") {
            assertEquals("\"$text\" should use strict Japanese line breaking", LineBreak.Strictness.Strict, style.lineBreak.strictness)
        }
    }

    private fun styleOf(text: String) =
        composeTestRule.onNodeWithText(text, useUnmergedTree = true).textLayoutResult().layoutInput.style

    companion object {
        private val JA_SECTION_MATCH = SearchResult(
            pageTitle = PageTitle("ネコ", WikiSite.preview("ja")).apply { description = "食肉目ネコ科の動物" },
            redirectFrom = null,
            type = SearchResult.SearchResultType.SEMANTIC,
            snippet = "ネコの眼には輝板と呼ばれる層があり、わずかな光でも物を見ることができる。",
            sectionTitle = "眼・視覚"
        )

        private val FR_SECTION_MATCH = SearchResult(
            pageTitle = PageTitle("Chat", WikiSite.preview("fr")).apply { description = "Animal domestique" },
            redirectFrom = null,
            type = SearchResult.SearchResultType.SEMANTIC,
            snippet = "Le chat voit bien dans la pénombre grâce au tapetum lucidum.",
            sectionTitle = "Vision"
        )
    }
}
