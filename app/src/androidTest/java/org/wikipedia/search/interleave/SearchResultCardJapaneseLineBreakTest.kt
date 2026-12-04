package org.wikipedia.search.interleave

import android.os.LocaleList
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.wikipedia.base.utils.JapaneseLineBreak
import org.wikipedia.base.utils.assertNoLineBreakAt
import org.wikipedia.base.utils.assertTruncatesByJapaneseRules
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle
import org.wikipedia.search.SearchResult
import org.wikipedia.theme.Theme
import java.util.Locale

/**
 * Japanese passages, titles and trails wrap and truncate according to Japanese line-break rules.
 * Each boundary marked with `|` is one where Japanese text must not break. Runs with the device in English and in
 * Japanese, since a Japanese wiki is often read on a device in another language.
 */
@RunWith(Parameterized::class)
class SearchResultCardJapaneseLineBreakTest(private val deviceLanguage: String) {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var originalLocales: LocaleList
    private var cardWidthDp by mutableFloatStateOf(JapaneseLineBreak.WIDE_WIDTH_DP)

    @Before
    fun setDeviceLanguage() {
        originalLocales = LocaleList.getDefault()
        LocaleList.setDefault(LocaleList(Locale.forLanguageTag(deviceLanguage)))
    }

    @After
    fun restoreDeviceLanguage() {
        LocaleList.setDefault(originalLocales)
    }

    @Test
    fun titleKeepsProlongedSoundMarkAndSmallKanaOffLineStarts() {
        showCards(SHERLOCK, CONCERTO)
        assertNoLineBreakAt(SHERLOCK.pageTitle.displayText, "ホ|ームズ")
        assertNoLineBreakAt(CONCERTO.pageTitle.displayText, "チ|ャイコフスキー")
        assertNoLineBreakAt(CONCERTO.pageTitle.displayText, "スキ|ー)")
    }

    @Test
    fun titleTruncatesAfterTwoLines() {
        showCards(CONCERTO)
        assertTruncates(CONCERTO.pageTitle.displayText, maxLines = 2, widthDp = 120f)
    }

    @Test
    fun trailKeepsBracketsMiddleDotsAndSmallKanaInPlace() {
        showCards(CONCERTO)
        assertNoLineBreakAt(CONCERTO.sectionTitle!!, "「|アレグロ")
        assertNoLineBreakAt(CONCERTO.sectionTitle!!, "ノン|・トロ")
        assertNoLineBreakAt(CONCERTO.sectionTitle!!, "トロ|ッポ")
    }

    @Test
    fun trailTruncatesAfterTwoLines() {
        showCards(CONCERTO)
        assertTruncates(CONCERTO.sectionTitle!!, maxLines = 2, widthDp = 200f)
    }

    @Test
    fun passageKeepsPunctuationBracketsAndNumbersInPlace() {
        showCards(SHERLOCK)
        val passage = SHERLOCK.cardExcerpt()
        assertNoLineBreakAt(passage, "ア|ーサー")
        assertNoLineBreakAt(passage, "である|。")
        assertNoLineBreakAt(passage, "「|ベーカー")
        assertNoLineBreakAt(passage, "22|1B")
    }

    @Test
    fun passageTruncatesAfterEightLines() {
        showCards(SHERLOCK)
        assertTruncates(SHERLOCK.cardExcerpt(), maxLines = 8, widthDp = 240f)
    }

    private fun showCards(vararg results: SearchResult) {
        composeTestRule.setContent {
            BaseTheme(currentTheme = Theme.LIGHT) {
                Column(modifier = Modifier.requiredWidth(cardWidthDp.dp)) {
                    results.forEach { SearchResultCard(searchResult = it) }
                }
            }
        }
    }

    private fun assertNoLineBreakAt(text: String, boundary: String) {
        composeTestRule.assertNoLineBreakAt(text, boundary, deviceLanguage) { cardWidthDp = it }
    }

    private fun assertTruncates(text: String, maxLines: Int, widthDp: Float) {
        composeTestRule.assertTruncatesByJapaneseRules(text, maxLines, widthDp, deviceLanguage) { cardWidthDp = it }
    }

    companion object {
        private val CONCERTO = SearchResult(
            pageTitle = PageTitle("ピアノ協奏曲第1番 (チャイコフスキー)", WikiSite.preview("ja")),
            redirectFrom = null,
            type = SearchResult.SearchResultType.SEMANTIC,
            snippet = "第1楽章は、ホルンの力強い序奏に続いてピアノが重厚な和音を奏でる。",
            sectionTitle = "第1楽章「アレグロ・ノン・トロッポ・エ・モルト・マエストーソ」"
        )

        private val SHERLOCK = SearchResult(
            pageTitle = PageTitle("シャーロック・ホームズの冒険", WikiSite.preview("ja")),
            redirectFrom = null,
            type = SearchResult.SearchResultType.SEMANTIC,
            snippet = "シャーロック・ホームズは、アーサー・コナン・ドイルが生んだ名探偵である。" +
                    "「ベーカー街221B」に下宿し、相棒のジョン・H・ワトスンと共に数々の難事件を解決した。" +
                    "物語は1887年の『緋色の研究』に始まり、雑誌『ストランド・マガジン』への連載で一躍人気となった。" +
                    "ヴァイオリンを弾き、変装を得意とし、「初歩的なことだよ」という台詞でも知られる。",
            sectionTitle = null
        )

        @JvmStatic
        @Parameterized.Parameters(name = "device in {0}")
        fun deviceLanguages(): List<String> = listOf("en", "ja")
    }
}
