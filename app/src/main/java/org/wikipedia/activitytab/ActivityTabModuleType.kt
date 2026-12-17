package org.wikipedia.activitytab

import androidx.annotation.StringRes
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.games.WikiGames
import org.wikipedia.settings.Prefs

enum class ActivityTabModuleType(
    @param:StringRes val title: Int,
    val section: Section,
    val isShownByDefault: Boolean = true
) {
    TIME_SPENT(R.string.activity_tab_customize_screen_time_spent_switch_title, Section.READING),
    READING_INSIGHTS(R.string.activity_tab_customize_screen_reading_insights_switch_title, Section.READING),
    EDITING_INSIGHTS(R.string.activity_tab_customize_screen_editing_insights_switch_title, Section.IMPACT),
    IMPACT(R.string.activity_tab_customize_screen_impact_switch_title, Section.IMPACT),
    GAMES(R.string.activity_tab_customize_screen_games_switch_title, Section.HIGHLIGHTS),
    DONATIONS(R.string.activity_tab_customize_screen_donations_switch_title, Section.HIGHLIGHTS, isShownByDefault = false),
    TIMELINE(R.string.activity_tab_customize_screen_timeline_switch_title, Section.TIMELINE);

    enum class Section { READING, IMPACT, HIGHLIGHTS, TIMELINE }

    companion object {
        val hiddenByDefault: Set<String> = entries
            .filterNot { it.isShownByDefault }
            .mapTo(mutableSetOf()) { it.name }

        fun availableEntries() = entries.filter {
            when (it) {
                GAMES -> WikiGames.WHICH_CAME_FIRST.isLangSupported(WikipediaApp.instance.wikiSite.languageCode)
                DONATIONS -> Prefs.donationResults.isNotEmpty()
                else -> true
            }
        }
    }
}

fun Set<ActivityTabModuleType>.hasSection(section: ActivityTabModuleType.Section) = any { it.section == section }
