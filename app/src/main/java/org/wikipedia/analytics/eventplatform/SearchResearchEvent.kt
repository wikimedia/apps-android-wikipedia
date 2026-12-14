package org.wikipedia.analytics.eventplatform

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Research data for the interleaved search experiment (T441464), sent to the ios_search schema that the
 * iOS app also uses, so both apps' lists can be studied together. The schema allows no other fields.
 */
@Suppress("unused")
@Serializable
@SerialName("/analytics/mobile_apps/ios_search/2.3.2")
class SearchResearchEvent(
    private val action: String,
    private val action_data: String,
    private val source: String,
    private val session_token: String,
    private val wiki_id: String,
    private val primary_language: String,
    private val search_type: String? = null,
    private val number_of_results: Int? = null,
    private val time_to_display_results: Int? = null,
    private val position: Int? = null
) : MobileAppsEventWithTemp(STREAM_NAME) {
    companion object {
        const val STREAM_NAME = "ios.search"
    }
}
