package org.wikipedia.search

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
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
 * US-8: text from the wiki is laid out by the wiki's language (line breaks, truncation, glyphs), not the device's,
 * as iOS does with `.typesettingLanguage`. Not in a test suite, so it only runs locally.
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
    fun interleavedCardLaysOutRedirectInTheWikiLanguage() {
        showCard(JA_REDIRECT)
        assertLaidOutIn("ja", "猫", substring = true)
    }

    @Test
    fun interleavedCardFollowsTheLanguageOfEachWiki() {
        showCard(FR_SECTION_MATCH)
        assertLaidOutIn("fr", "Chat")
    }

    @Test
    fun standardRowLaysOutWikiTextInTheWikiLanguage() {
        showStandardRow(JA_SECTION_MATCH)
        assertLaidOutIn("ja", "ネコ")
        assertLaidOutIn("ja", "食肉目ネコ科の動物")
    }

    @Test
    fun standardRowLaysOutRedirectInTheWikiLanguage() {
        showStandardRow(JA_REDIRECT)
        assertLaidOutIn("ja", "猫", substring = true)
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

    private fun assertLaidOutIn(languageCode: String, text: String, substring: Boolean = false) {
        val style = composeTestRule.onNodeWithText(text, substring = substring, useUnmergedTree = true).textLayoutResult().layoutInput.style
        assertEquals("\"$text\" should be laid out in the wiki's language", LocaleList(languageCode), style.localeList)
    }

    companion object {
        private val JA_SECTION_MATCH = SearchResult(
            pageTitle = PageTitle("ネコ", WikiSite.preview("ja")).apply { description = "食肉目ネコ科の動物" },
            redirectFrom = null,
            type = SearchResult.SearchResultType.SEMANTIC,
            snippet = "ネコの眼には輝板と呼ばれる層があり、わずかな光でも物を見ることができる。",
            sectionTitle = "眼・視覚"
        )

        private val JA_REDIRECT = SearchResult(
            pageTitle = PageTitle("ネコ", WikiSite.preview("ja")),
            redirectFrom = "猫",
            type = SearchResult.SearchResultType.PREFIX,
            leadText = "ネコは、食肉目ネコ科ネコ属に分類される小型哺乳類である。"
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
