package org.wikipedia.search.semantic

import android.os.LocaleList
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.wikipedia.R
import org.wikipedia.base.utils.JapaneseLineBreak
import org.wikipedia.base.utils.assertNoLineBreakAt
import org.wikipedia.base.utils.assertTruncatesByJapaneseRules
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle
import org.wikipedia.search.SearchResult
import org.wikipedia.search.interleave.cardExcerpt
import java.util.Locale

/**
 * US-8: the info modal's sample result on the Japanese wiki follows Japanese line-break rules.
 * Uses the real sample passage from strings_no_translate, so a change to that copy is tested too.
 */
@RunWith(Parameterized::class)
class SemanticSearchInfoDialogJapaneseLineBreakTest(private val deviceLanguage: String) {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var originalLocales: LocaleList
    private var dialogWidthDp by mutableFloatStateOf(JapaneseLineBreak.WIDE_WIDTH_DP)
    private lateinit var samplePassage: String

    @Before
    fun setUp() {
        originalLocales = LocaleList.getDefault()
        LocaleList.setDefault(LocaleList(Locale.forLanguageTag(deviceLanguage)))

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        samplePassage = SearchResult(
            pageTitle = PageTitle(context.getString(R.string.semantic_search_info_dialog_article_title_ja), WikiSite.preview("ja")),
            redirectFrom = null,
            type = SearchResult.SearchResultType.SEMANTIC,
            snippet = context.getString(R.string.semantic_search_info_dialog_sample_snippet_ja)
        ).cardExcerpt()

        composeTestRule.setContent {
            Box(modifier = Modifier.requiredWidth(dialogWidthDp.dp)) {
                SemanticSearchInfoDialogContent(
                    onCloseClick = {},
                    onLearnMoreClick = {},
                    onTurnOffFeatureClick = {},
                    languageCode = "ja"
                )
            }
        }
    }

    @After
    fun restoreDeviceLanguage() {
        LocaleList.setDefault(originalLocales)
    }

    @Test
    fun samplePassageKeepsMiddleDotsSmallKanaAndPunctuationInPlace() {
        assertNoLineBreakAt("力学的|・物質")
        assertNoLineBreakAt("なか|った")
        assertNoLineBreakAt("なかった|。まず")
    }

    @Test
    fun samplePassageTruncatesAfterEightLines() {
        composeTestRule.assertTruncatesByJapaneseRules(samplePassage, maxLines = 8, widthDp = 360f, deviceLanguage) { dialogWidthDp = it }
    }

    private fun assertNoLineBreakAt(boundary: String) {
        composeTestRule.assertNoLineBreakAt(samplePassage, boundary, deviceLanguage) { dialogWidthDp = it }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "device in {0}")
        fun deviceLanguages(): List<String> = listOf("en", "ja")
    }
}
