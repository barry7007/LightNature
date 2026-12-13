package com.thelightphone.nature.species

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Where a species' reference photo comes from: the lead image of its Wikipedia article.
 *
 * Wikipedia redirects a scientific name to the species' article, and its REST summary
 * names that article's lead image, which lives on Wikimedia Commons under a free licence.
 * Fugl/whoBIRD used Cornell's Macaulay Library instead; those photos are not licensed for
 * reuse, so a published tool cannot fetch them.
 */
object SpeciesPhoto {

    /** Wikimedia asks API clients to say who they are. */
    const val USER_AGENT = "LightNature/1.0 (https://github.com/barry7007/LightNature)"

    private val json = Json { ignoreUnknownKeys = true }

    /** The lead image's URL, about [widthPx] wide, or null when the article has none. Blocking. */
    fun birdPhotoUrl(scientificName: String, widthPx: Int = 320): String? {
        if (scientificName.isBlank()) return null
        val title = URLEncoder.encode(scientificName.trim().replace(' ', '_'), "UTF-8")
        val connection = URL("https://en.wikipedia.org/api/rest_v1/page/summary/$title")
            .openConnection() as HttpURLConnection
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            if (connection.responseCode != 200) return null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val thumbnail = json.parseToJsonElement(body).jsonObject["thumbnail"]?.jsonObject
                ?: return null
            val source = thumbnail["source"]?.jsonPrimitive?.content ?: return null
            // Commons thumbnails carry their width in the path ("/320px-Name.jpg"); asking
            // for another width is just a different number there.
            return source.replace(Regex("/\\d+px-"), "/${widthPx}px-")
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Plants come back from PlantNet with image URLs already attached to the match, so
     * there is nothing to construct — this exists so both kingdoms go through one call
     * site in the UI rather than branching on kind.
     */
    fun plantPhotoUrl(plantNetImageUrl: String?): String? = plantNetImageUrl?.takeIf { it.isNotBlank() }
}
