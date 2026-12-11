package org.wikipedia.dataclient.liftwing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class LanguagePrediction {

    @Serializable
    class Request(
        val text: String
    )

    @Serializable
    class Response (
        val language: String,
        @SerialName("wikicode") val wikiCode: String,
        @SerialName("languagename") val languageName: String,
        val score: Float
    )
}
