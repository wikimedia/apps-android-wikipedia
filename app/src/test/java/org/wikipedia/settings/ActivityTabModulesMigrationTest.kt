package org.wikipedia.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import org.wikipedia.activitytab.ActivityTabModuleType
import org.wikipedia.activitytab.ActivityTabModuleType.DONATIONS
import org.wikipedia.activitytab.ActivityTabModuleType.EDITING_INSIGHTS
import org.wikipedia.activitytab.ActivityTabModuleType.GAMES
import org.wikipedia.activitytab.ActivityTabModuleType.IMPACT
import org.wikipedia.activitytab.ActivityTabModuleType.READING_INSIGHTS
import org.wikipedia.activitytab.ActivityTabModuleType.TIMELINE
import org.wikipedia.activitytab.ActivityTabModuleType.TIME_SPENT

/**
 * The legacy value was written by kotlinx.serialization without default values, so it only holds
 * the "is<Module>Enabled" fields that differ from each module's default. Donations is off by default.
 */
class ActivityTabModulesMigrationTest {

    private val legacyModules = listOf(TIME_SPENT, READING_INSIGHTS, EDITING_INSIGHTS, IMPACT, GAMES, DONATIONS, TIMELINE)

    private fun hidden(vararg modules: ActivityTabModuleType) = modules.map { it.name }.toSet()

    @Test
    fun noSavedSettingHidesOnlyDonations() {
        assertEquals(hidden(DONATIONS), hiddenActivityTabModulesFromLegacyJson(null))
    }

    @Test
    fun emptySettingHidesOnlyDonations() {
        assertEquals(hidden(DONATIONS), hiddenActivityTabModulesFromLegacyJson(""))
    }

    @Test
    fun emptyObjectHidesOnlyDonations() {
        assertEquals(hidden(DONATIONS), hiddenActivityTabModulesFromLegacyJson("{}"))
    }

    @Test
    fun partialJsonWithOneModuleOffKeepsDonationsHidden() {
        assertEquals(hidden(GAMES, DONATIONS), hiddenActivityTabModulesFromLegacyJson("""{"isGamesEnabled":false}"""))
    }

    @Test
    fun partialJsonWithSeveralModulesOffMatchesWhatTheOldBuildSaved() {
        val savedByOldBuild = """{"isEditingInsightsEnabled":false,"isGamesEnabled":false,"isTimelineEnabled":false}"""

        assertEquals(hidden(EDITING_INSIGHTS, GAMES, TIMELINE, DONATIONS), hiddenActivityTabModulesFromLegacyJson(savedByOldBuild))
    }

    @Test
    fun donationsExplicitlyEnabledHidesNothing() {
        assertEquals(emptySet<String>(), hiddenActivityTabModulesFromLegacyJson("""{"isDonationsEnabled":true}"""))
    }

    @Test
    fun donationsEnabledWithAnotherModuleOffHidesOnlyThatModule() {
        assertEquals(hidden(TIMELINE), hiddenActivityTabModulesFromLegacyJson("""{"isDonationsEnabled":true,"isTimelineEnabled":false}"""))
    }

    @Test
    fun explicitlyEnablingADefaultModuleChangesNothing() {
        assertEquals(hidden(DONATIONS), hiddenActivityTabModulesFromLegacyJson("""{"isGamesEnabled":true,"isTimeSpentEnabled":true}"""))
    }

    @Test
    fun allModulesDisabledHidesEveryLegacyModule() {
        assertEquals(hidden(*legacyModules.toTypedArray()), hiddenActivityTabModulesFromLegacyJson(ALL_DISABLED))
    }

    @Test
    fun allModulesEnabledHidesNothing() {
        val allEnabled = """{"isTimeSpentEnabled":true,"isReadingInsightsEnabled":true,"isEditingInsightsEnabled":true,""" +
                """"isImpactEnabled":true,"isGamesEnabled":true,"isDonationsEnabled":true,"isTimelineEnabled":true}"""

        assertEquals(emptySet<String>(), hiddenActivityTabModulesFromLegacyJson(allEnabled))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        assertEquals(hidden(GAMES, DONATIONS), hiddenActivityTabModulesFromLegacyJson("""{"isRetiredModuleEnabled":false,"isGamesEnabled":false}"""))
    }

    @Test
    fun malformedJsonFallsBackToDefaults() {
        assertEquals(hidden(DONATIONS), hiddenActivityTabModulesFromLegacyJson("""{"isGamesEnabled":false"""))
    }

    @Test
    fun nonBooleanValueFallsBackToDefaultsLikeTheOldBuild() {
        assertEquals(hidden(DONATIONS), hiddenActivityTabModulesFromLegacyJson("""{"isGamesEnabled":"off"}"""))
    }

    @Test
    fun modulesAddedAfterTheLegacyFormatAreNeverHiddenByIt() {
        val newModuleNames = (ActivityTabModuleType.entries - legacyModules.toSet()).map { it.name }.toSet()

        assertEquals(emptySet<String>(), hiddenActivityTabModulesFromLegacyJson(ALL_DISABLED).intersect(newModuleNames))
    }

    companion object {
        private const val ALL_DISABLED = """{"isTimeSpentEnabled":false,"isReadingInsightsEnabled":false,"isEditingInsightsEnabled":false,""" +
                """"isImpactEnabled":false,"isGamesEnabled":false,"isDonationsEnabled":false,"isTimelineEnabled":false}"""
    }
}
