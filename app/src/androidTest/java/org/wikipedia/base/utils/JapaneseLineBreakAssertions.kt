package org.wikipedia.base.utils

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Japanese line-break rules (kinsoku shori) from JIS X 4051 and the W3C "Requirements for Japanese Text Layout".
 * Japanese has no spaces, so a line may break between almost any two characters, except next to these.
 */
object JapaneseLineBreak {
    // Wide enough that every boundary these tests check sits on the first line.
    const val WIDE_WIDTH_DP = 1600f

    private const val CLOSING_BRACKETS = "）〕］｝〉》」』】〙〗〟’”｠»)]}"
    private const val PUNCTUATION = "、。，．・：；！？,.:;!?"
    private const val ITERATION_MARKS = "ヽヾゝゞ々〻"
    private const val PROLONGED_SOUND_MARK = "ー"
    private const val SMALL_KANA = "ぁぃぅぇぉっゃゅょゎゕゖァィゥェォッャュョヮヵヶ"

    const val CANNOT_START_LINE = CLOSING_BRACKETS + PUNCTUATION + ITERATION_MARKS + PROLONGED_SOUND_MARK + SMALL_KANA
    const val CANNOT_END_LINE = "（〔［｛〈《「『【〘〖〝‘“｟«([{"
}

// Room past the boundary, so rounding never shortens the line by a character, while staying far below one character.
private const val BOUNDARY_SLACK_PX = 2

/**
 * Checks that [text] never breaks at [boundary], written with a `|` where the break is not allowed, as in "ホ|ーム".
 * Lays the text out wide, measures how far the boundary is from the start of the line, then narrows the content so
 * the line has to end exactly there. A layout that follows the rules moves the break; one that doesn't starts the
 * next line at the boundary. [setWidthDp] sets the width of the content around the text (a card, a dialog).
 */
fun ComposeContentTestRule.assertNoLineBreakAt(
    text: String,
    boundary: String,
    deviceLanguage: String,
    setWidthDp: (Float) -> Unit
) {
    val boundaryOffset = boundary.indexOf('|')
    require(boundaryOffset > 0) { "Mark the boundary with |, as in \"ホ|ーム\"" }
    val boundaryStart = text.indexOf(boundary.replace("|", ""))
    require(boundaryStart >= 0) { "\"$boundary\" is not in \"$text\"" }
    val breakIndex = boundaryStart + boundaryOffset

    setWidthDp(JapaneseLineBreak.WIDE_WIDTH_DP)
    waitForIdle()
    val wideLayout = textLayoutResultOf(text)
    assertEquals("\"$boundary\" has to be on the first line of the wide layout", 0, wideLayout.getLineForOffset(breakIndex))

    // The text is narrower than its container by padding and icons, which stay the same at any width.
    val pxPerDp = density.density
    val surroundingPx = JapaneseLineBreak.WIDE_WIDTH_DP * pxPerDp - wideLayout.layoutInput.constraints.maxWidth
    val textUpToBoundaryPx = ceil(wideLayout.getHorizontalPosition(breakIndex, usePrimaryDirection = true)) + BOUNDARY_SLACK_PX
    setWidthDp((surroundingPx + textUpToBoundaryPx) / pxPerDp)
    waitForIdle()
    val narrowLayout = textLayoutResultOf(text)

    assertTrue("[$deviceLanguage device] \"$boundary\": the text did not wrap, so the boundary was not tested", narrowLayout.lineCount > 1)
    val lineStartingAtBoundary = (1 until narrowLayout.lineCount).firstOrNull { narrowLayout.getLineStart(it) == breakIndex }
    assertTrue(
        "[$deviceLanguage device] line ${lineStartingAtBoundary?.plus(1)} starts at the forbidden break \"$boundary\"",
        lineStartingAtBoundary == null
    )
}

/**
 * Checks that [text], at [widthDp], fills exactly [maxLines] lines, ends in an ellipsis, and breaks every visible line
 * by the Japanese rules.
 */
fun ComposeContentTestRule.assertTruncatesByJapaneseRules(
    text: String,
    maxLines: Int,
    widthDp: Float,
    deviceLanguage: String,
    setWidthDp: (Float) -> Unit
) {
    setWidthDp(widthDp)
    waitForIdle()
    val layout = textLayoutResultOf(text)
    val label = "[$deviceLanguage device, ${widthDp}dp] \"${text.take(12)}…\""
    assertEquals("$label should fill its line limit", maxLines, layout.lineCount)
    assertTrue("$label should end in an ellipsis", layout.isLineEllipsized(maxLines - 1))
    val violations = layout.japaneseLineBreakViolations()
    assertTrue("$label breaks Japanese rules:\n" + violations.joinToString("\n"), violations.isEmpty())
}

fun TextLayoutResult.japaneseLineBreakViolations(): List<String> {
    val text = layoutInput.text.text
    return (1 until lineCount).mapNotNull { line ->
        val breakIndex = getLineStart(line)
        if (breakIndex <= 0 || breakIndex >= text.length) {
            return@mapNotNull null
        }
        val before = text[breakIndex - 1]
        val after = text[breakIndex]
        val rule = when {
            after in JapaneseLineBreak.CANNOT_START_LINE -> "line ${line + 1} starts with '$after'"
            before in JapaneseLineBreak.CANNOT_END_LINE -> "line $line ends with '$before'"
            before.isDigit() && after.isDigit() -> "a number is split between lines $line and ${line + 1}"
            else -> return@mapNotNull null
        }
        val context = text.substring(max(0, breakIndex - 6), breakIndex) + "⏎" + text.substring(breakIndex, min(text.length, breakIndex + 6))
        "$rule: …$context…"
    }
}

private fun ComposeContentTestRule.textLayoutResultOf(text: String): TextLayoutResult {
    return onNodeWithText(text, useUnmergedTree = true).textLayoutResult()
}
