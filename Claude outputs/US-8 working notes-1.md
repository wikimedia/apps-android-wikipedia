# US-8 Language support: working notes

Branch: `semanticSearchV2P2-us8-language`

## Item 1: language rules (open, waiting on the spec follow-up)

Current working reading of the AC:

- **Search screen:** copy and layout direction both follow the **search wiki language**. Every search surface already does this: card, entry card, no-results, info modal, feedback (`context.getString(languageCode, …)`, `isLangRTL(wikiLang)`). Matches Dive and the Home feed convention (#6634).
- **Settings:** copy and direction follow the **device language**. Already true: `preferences.xml` uses plain `@string/`.
- **Eligibility:** follows the search wiki language. Already true (`SearchResultsViewModel` → `isInterleaveSearchEnabled(lang)`).

Questions for the follow-up:

1. Is "interface copy follows the device language" meant for Settings only? Does it also cover the entry card's "Beta" label on the search screen?
2. On a French device searching the Arabic wiki, search is RTL with Arabic copy while Settings is LTR in French. Is that intended?

Rejected alternative: chrome follows the device and content follows the wiki (option B). Revisit if the spec says copy follows the device on search too.

## Item 2: copy (verify only, waiting on item 1)
## Item 3: direction (verify only, waiting on item 1)

## Item 4: Japanese line breaking (reopened, tests written)

Articles are fine: they're WebView pages from `mobile-html` with `lang="ja"`, so Chrome's engine applies kinsoku. The search card is native Compose, so it uses Android's text engine (ICU) in the device's language.

Tests added (instrumented, run on a device or emulator):

- `androidTest/.../base/utils/JapaneseLineBreakAssertions.kt`: the JIS X 4051 kinsoku sets, `assertNoLineBreakAt(text, "ホ|ーム")` (lays out wide, measures where the boundary sits, then narrows so the line has to end exactly there: 2 layouts per case), and `assertTruncatesByJapaneseRules`. This replaced the earlier 141-width sweep.
- First run, before the targeted rewrite: an English-language device failed (`ホ⏎ームズ`, `チ⏎ャイコフスキ`, `スキ⏎ー)`). Fix: `localeList = LocaleList(languageCode)` on the 5 wiki-content Texts. iOS has the same gap (plain `Text`); Apple's `.typesettingLanguage` doc describes the same fix.
- `androidTest/.../base/utils/ComposeTestExtensions.kt`: adds `textLayoutResult()`.
- `androidTest/.../search/interleave/SearchResultCardJapaneseLineBreakTest.kt`: titles, trail and passage, each with the device in English and in Japanese.
- `androidTest/.../search/semantic/SemanticSearchInfoDialogJapaneseLineBreakTest.kt`: the modal's real ja sample (title, trail, passage), English and Japanese device.
- Production change: `SemanticSearchInfoDialogContent` changed from private to `@VisibleForTesting internal`.

Run: `./gradlew connectedDevDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=org.wikipedia.search.interleave.SearchResultCardJapaneseLineBreakTest,org.wikipedia.search.semantic.SemanticSearchInfoDialogJapaneseLineBreakTest`

Earlier tabled proposal, if a fix is needed:

The app uses `LineBreak` and `localeList` nowhere, so adding them only here would be a new, one-off pattern. Revisit as an app-wide change. Proposal for the record:

- A `TextStyle.forWikiLanguage(lang)` helper that sets `localeList = LocaleList(lang)`.
- For `ja` only, add `LineBreak(Balanced, Strict, Phrase)`. This takes effect on API 33+ and is quietly ignored below that.
- Apply it to wiki content only: title, description, redirect, trail, excerpt, and the info dialog snippet.
- Why: kinsoku rules, correct kanji glyphs on zh devices, and phrase-aware wrapping.

## Item 5: bidi-safe queries (closed, no change)

- The search field (`CabSearchView`) and the feedback `OutlinedTextField` both use first-strong text direction, the same as standard search.
- No semantic copy includes the query. `Redirected from %s` is an existing string that carries a wiki title.
- `BidiFormatter` is used nowhere in the app, so adding it would be a one-off pattern.
- The edge cases moved to the item 9 QA matrix.

## Item 6: runIfEligible (closed, no change)

- 14 call sites, all analytics-only. What readers see is gated by `isInterleaveSearchEnabled(searchWikiLang)`.
- **Question for the mentor or analytics owner:** a reader with fr and de who searches dewiki sees standard results, but their impression and click events are still tagged with the experiment. Intended (population-level) or dilution? See the TODO in `SearchResultsFragment:38`.

## Item 7: diacritics and Arabic shaping (tabled, test-only)

Production code already handles this:

- The card truncates only with `TextOverflow.Ellipsis`, which is grapheme-safe.
- `cardExcerpt()` uses `removeHTMLTags` (decodes entities) and then `\s+`, which is ASCII-only in Java, so NBSP, U+202F, ZWNJ, ZWJ and U+3000 are kept.
- Article highlighting: `extractStringFromStyle("searchmatch", snippet)` → `pcs.c1.Highlight.jumpToHighlightOrSection` (PCS JavaScript, separate repo). MediaWiki stores NFC, so the snippet and the article match.

Tests to add later, in `SearchResultCardContentTest` and `StringUtilTest`:

- French: `Napoléon&nbsp;?` keeps U+00A0 and decodes `&eacute;`; decomposed `e` + U+0301 passes through unchanged.
- Arabic: ZWNJ and tatweel are kept.
- Japanese: U+3000 is not collapsed.
- `extractStringFromStyle` on French and Arabic `searchmatch` spans returns the inner text exactly.

Manual QA for item 9: highlight a French passage with accents, and an Arabic passage where the highlight starts mid-sentence.

## Item 8: AC unit tests (tabled)

1. `InterleaveSearchAbTestTest`: fr, ar and ja are eligible when listed in config. Only the negative case exists today.
2. `InterleaveSearchRepositoryTest`: `FakeSearchRepository` records `lastLanguageCode`; both fakes see `ar`.
3. `InterleaveSearchRepositoryTest`: a fr search followed by an ar page-2 request does a fresh merge (both fakes search again).

## Item 10: translation audit (en, fr, ar, ja)

Sources: `values/strings.xml` (en), `values/strings_no_translate.xml` (NT), `values-{fr,ar,ja}/strings.xml`.

### Missing (falls back to English)

| Key | Where it shows | fr | ar | ja |
|---|---|---|---|---|
| `semantic_search_relevance_question` "Is this result relevant?" | Card | ✗ | ✗ | ✗ |
| `semantic_search_learn_more_button_text` "Learn more" | Info modal | ✗ | ✗ | ✗ |
| `semantic_search_turn_feature_off_button_text` "Turn feature off" | Info modal | ✗ | ✗ | ✗ |
| `preference_summary_semantic_search_passages_from_articles` | Settings | ✗ | ✗ | ✗ |
| `preference_heading_semantic_search` "Search" | Settings | ✗ | ✗ | ✓ |
| `preference_title_semantic_search_within_articles` "Search within articles" | Settings | ✗ | ✗ | ✓ |

### Translatewiki status (updated by Lamar, checked against the Dive copy doc)

All five are present and accurate in translatewiki. They'll reach `values-{fr,ar,ja}` with the next localisation import.

| Key | ar | fr | ja |
|---|---|---|---|
| `semantic_search_relevance_question` | هل هذه النتيجة ذات صلة؟ | Ce résultat est-il pertinent ? | この結果は適切ですか？ |
| `semantic_search_learn_more_button_text` | المزيد من المعلومات | En savoir plus | 詳しく見る |
| `semantic_search_turn_feature_off_button_text` | إيقاف الميزة | Désactiver la fonctionnalité | 機能をオフにする |
| `preference_heading_semantic_search` | البحث | Recherche | 検索 (already in repo) |
| `preference_title_semantic_search_within_articles` | البحث داخل المقالات | Rechercher dans les articles | 記事内を検索 (already in repo) |

**Still pending:** `preference_summary_semantic_search_passages_from_articles` was merged to main a few hours ago. It isn't searchable in translatewiki until the bot picks it up, and then it needs fr, ar and ja.

Optional consistency question for the copy contact: elsewhere in the app, "Learn more" is معرفة المزيد in Arabic (4 of 5 places) and 詳細 in Japanese (5 of 5). The Dive wording is accurate, just different.

QA: check the French " ?" doesn't wrap onto its own line in a narrow card.

### Info modal

- Message: fr, ar and ja come from NT (`_fr`, `_ar`, `_ja`), and en from `semantic_search_info_dialog_message`. All 4 are present and match the copy doc. ✓
- Sample article (title, section, snippet, search string, thumbnail): all 4 languages are in NT. ✓
- Title "What is this feature?": translated in all 4. ✓
- `values-{fr,ar,ja}` hold `fuzzy="true"` translations of the **old** modal message. They aren't shown for those wikis, because NT wins, but they're stale.
- `semantic_search_info_learn_more_link` is a single NT URL for all languages.

### Present in all 4

Lead, Read in article, Beta, No results, contributors and references plurals, the feedback dialog title, hint, submit, submitted, thumbs and close strings, the info button content description, Redirected from, and the search hints.

### Copy doc cross-check

- "Is this result relevant?", "Turn feature off": English matches; translations missing.
- "Lead": ✓ in all 4.
- Modal message: ✓ in all 4 (NT).
- "Some results include passages from articles … edited.": Settings summary; English matches; translations missing.
- "Some results include passages **drawn** from articles … edited.": **no string matches.** Is this the Settings summary (so the English needs updating), or copy for a surface that isn't built yet?
- Namespaces (User, Portal, Help, Wikipedia, Templates, Definitions): skipped (keyboard and device language).

### Dead strings

`SemanticSearchEntryCard` (the v1 entry card) isn't called anywhere, so `semantic_search_entry_point_card_message`, `semantic_search_entry_point_card_text_button` and `semantic_search_close_btn_content_description` are unused by interleaving.

## Spec audit: where the code does not meet the AC

| AC | Status | Gap |
|---|---|---|
| Eligibility follows the search wiki | Meets | none |
| Copy follows the device language | Depends on item 1 | Search surfaces use wiki-language copy. Meets the spec only if the device rule is Settings-only. |
| Non-target wiki gives standard results, target wiki gives the merged list | Meets | Possible one-frame flash on a language switch (flags flip before the new PagingData goes to Loading). Check in QA. |
| Both retrievers query the same wiki | Meets | none |
| Arabic RTL throughout | Meets in code | Trail arrow is autoMirrored; card, entry card, modal and feedback set direction from the wiki; Settings follows the device. The English that showed in RTL cards and the modal came only from the relevance question and the modal buttons. All three are now in translatewiki, so this clears with the next localisation import. No code change. |
| Japanese line-break rules | **Partial** | Only Android's default UAX#14 breaking applies. No ja locale or strict kinsoku, so small kana and ー can start a line on non-ja devices. Item 4 tabled. |
| Diacritics and shaping survive truncation and highlighting | Meets in code | Tests tabled (item 7). |
| Translations (dependency) | **Waiting on import.** 5 of 6 are in translatewiki; the Settings summary is waiting for the bot. Original gap: | fr and ar are missing 6 strings, ja is missing 4: relevance question, Learn more, Turn feature off, Settings summary; fr and ar also lack the Settings heading and title. All have qq docs, so they're waiting on translatewiki. |
