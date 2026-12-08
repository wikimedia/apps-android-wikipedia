package org.wikipedia.feed.foryou

import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.personalization.db.entity.InterestArticle
import org.wikipedia.feed.personalization.db.entity.InterestTopic
import org.wikipedia.page.PageTitle

/**
 * What we know about the user when a feed load starts, read once from the database.
 * ForYouPlanner decides the feed from this alone, so it never needs to read anything itself.
 */
data class ForYouInputs(
    val wikiSite: WikiSite,
    val interestTopics: List<InterestTopic>,
    val interestArticles: List<InterestArticle>,
    val becauseYouReadSeed: PageTitle?,
    val continueReadingSeed: PageTitle?,
    val recentlySavedPages: List<PageTitle>,
    val isInReadAloudTestGroup: Boolean
)
