package org.wikipedia.settings

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.activitytab.ActivityTabModuleType
import org.wikipedia.extensions.dataStore
import org.wikipedia.json.JsonUtil

object SettingsRepository {
    private const val MAX_HIDDEN_CARDS = 100

    private val hiddenModulesKey = stringSetPreferencesKey("home_hidden_modules")
    private val hiddenCardsKey = stringSetPreferencesKey("home_hidden_cards")
    private val hiddenActivityTabModulesKey = stringSetPreferencesKey("activity_tab_hidden_modules")
    private val dataStore = WikipediaApp.instance.dataStore

    val hiddenModules: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[hiddenModulesKey] ?: emptySet()
        }

    val hiddenCards: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[hiddenCardsKey] ?: emptySet()
        }

    val hiddenActivityTabModules: Flow<Set<String>> = dataStore.data
        .map { preferences ->
            preferences[hiddenActivityTabModulesKey] ?: legacyHiddenActivityTabModules()
        }
        .distinctUntilChanged()

    suspend fun setActivityTabModuleHidden(moduleKey: String, isHidden: Boolean) {
        dataStore.edit { preferences ->
            val current = preferences[hiddenActivityTabModulesKey] ?: legacyHiddenActivityTabModules()
            preferences[hiddenActivityTabModulesKey] = if (isHidden) current + moduleKey else current - moduleKey
        }
        PrefsIoUtil.remove(R.string.preference_key_activity_tab_modules)
    }

    /**
     * Until the first write to DataStore, the hidden modules come from the legacy SharedPreferences value.
     */
    private fun legacyHiddenActivityTabModules(): Set<String> {
        return hiddenActivityTabModulesFromLegacyJson(PrefsIoUtil.getString(R.string.preference_key_activity_tab_modules, null))
    }

    suspend fun addHiddenModule(moduleKey: String) {
        dataStore.edit { preferences ->
            val current = preferences[hiddenModulesKey] ?: emptySet()
            preferences[hiddenModulesKey] = current + moduleKey
        }
    }

    suspend fun removeHiddenModule(moduleKey: String) {
        dataStore.edit { preferences ->
            val current = preferences[hiddenModulesKey] ?: emptySet()
            preferences[hiddenModulesKey] = current - moduleKey
        }
    }

    suspend fun addHiddenCard(cardKey: String) {
        dataStore.edit { preferences ->
            val current = preferences[hiddenCardsKey] ?: emptySet()
            val trimmed = if (current.size >= MAX_HIDDEN_CARDS) {
                current.drop(1).toSet()
            } else {
                current
            }
            preferences[hiddenCardsKey] = trimmed + cardKey
        }
    }

    suspend fun removeHiddenCard(cardKey: String) {
        dataStore.edit { preferences ->
            val current = preferences[hiddenCardsKey] ?: emptySet()
            preferences[hiddenCardsKey] = current - cardKey
        }
    }

    /**
     * One-time migration of hidden card keys from the legacy [Prefs.hiddenCards]
     * clears the legacy list after copying, so subsequent calls are ignored.
     */
    suspend fun migrateLegacyHiddenCards() {
        val legacy = Prefs.hiddenCards
        if (legacy.isEmpty()) {
            return
        }
        dataStore.edit { preferences ->
            val current = preferences[hiddenCardsKey] ?: emptySet()
            preferences[hiddenCardsKey] = (current + legacy).toList().takeLast(MAX_HIDDEN_CARDS).toSet()
        }
        Prefs.hiddenCards = emptyList()
    }
}

private val legacyActivityTabModuleFields = mapOf(
    "isTimeSpentEnabled" to ActivityTabModuleType.TIME_SPENT,
    "isReadingInsightsEnabled" to ActivityTabModuleType.READING_INSIGHTS,
    "isEditingInsightsEnabled" to ActivityTabModuleType.EDITING_INSIGHTS,
    "isImpactEnabled" to ActivityTabModuleType.IMPACT,
    "isGamesEnabled" to ActivityTabModuleType.GAMES,
    "isDonationsEnabled" to ActivityTabModuleType.DONATIONS,
    "isTimelineEnabled" to ActivityTabModuleType.TIMELINE
)

/**
 * converts the old activity tab settings stored as JSON booleans into Set<String> containing
 * the names of the hidden modules.
 */
internal fun hiddenActivityTabModulesFromLegacyJson(legacyJson: String?): Set<String> {
    val legacyEnabled = JsonUtil.decodeFromString<Map<String, Boolean>>(legacyJson)
        ?: return ActivityTabModuleType.hiddenByDefault
    return legacyActivityTabModuleFields
        .filterNot { (field, moduleType) -> (legacyEnabled[field] ?: moduleType.isShownByDefault) }
        .map { (_, moduleType) -> moduleType.name }
        .toSet()
}
