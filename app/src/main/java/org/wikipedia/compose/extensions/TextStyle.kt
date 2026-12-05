package org.wikipedia.compose.extensions

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineBreak

private const val JAPANESE_LANGUAGE_CODE = "ja"

// Strict line breaking keeps the prolonged sound mark (ー) and small kana (ッ, ャ) off the start of a line.
// It takes effect on API 33 and later; older versions keep the normal rules.
private val JAPANESE_LINE_BREAK = LineBreak(
    strategy = LineBreak.Strategy.Simple,
    strictness = LineBreak.Strictness.Strict,
    wordBreak = LineBreak.WordBreak.Default
)

// Lays text from a wiki out by the rules of the wiki's language, not the device's
fun TextStyle.withWikiLanguage(languageCode: String): TextStyle {
    val style = copy(localeList = LocaleList(languageCode))
    return if (languageCode == JAPANESE_LANGUAGE_CODE) style.copy(lineBreak = JAPANESE_LINE_BREAK) else style
}
