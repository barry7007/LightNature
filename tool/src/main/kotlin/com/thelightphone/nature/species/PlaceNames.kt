package com.thelightphone.nature.species

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Turns coordinates into a place a person recognises: "Majorstuen, Oslo".
 *
 * Coordinates are never replaced by this, only accompanied — see `Observation.placeName`.
 * A lookup happens once, when a find is saved, so a walk with no signal costs nothing
 * more than a find with no place name.
 *
 * OpenStreetMap's Nominatim, asked in Norwegian, at zoom 14 — the level that names a
 * neighbourhood rather than a street or a county. Its usage policy asks for an honest
 * identifying user agent and at most one request a second; one request per saved find is
 * far inside that, and the tool has no reason to pretend to be anything else.
 */
class PlaceNames {

    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
        }
    }

    /** A short place name, or null — no signal, no match, or nothing worth printing. */
    suspend fun lookup(latitude: Double, longitude: Double): String? = runCatching {
        val response: HttpResponse = client.get(ENDPOINT) {
            header("User-Agent", USER_AGENT)
            parameter("format", "jsonv2")
            parameter("lat", latitude)
            parameter("lon", longitude)
            parameter("zoom", 14)
            parameter("accept-language", "no")
        }
        if (!response.status.isSuccess()) return@runCatching null
        response.body<NominatimPlace>().address.shortName()
    }.getOrNull()

    fun close() = client.close()

    private companion object {
        const val ENDPOINT = "https://nominatim.openstreetmap.org/reverse"
        const val USER_AGENT = "Nature (personal Light Phone III tool)"
    }
}

@Serializable
private data class NominatimPlace(val address: NominatimAddress = NominatimAddress())

@Serializable
private data class NominatimAddress(
    val neighbourhood: String? = null,
    val quarter: String? = null,
    val suburb: String? = null,
    val village: String? = null,
    val town: String? = null,
    val city: String? = null,
    val municipality: String? = null,
    val county: String? = null,
) {
    /**
     * Two parts at most: the local name, then the place it is in — "Majorstuen, Oslo".
     *
     * The city half is dropped when it only repeats the first, which is what happens in
     * the middle of a town, and the whole thing is null when the area has nothing more
     * specific than a county to offer. A name that says less than the coordinates do is
     * not worth the line.
     */
    fun shortName(): String? {
        val local = neighbourhood ?: quarter ?: suburb ?: village ?: town
        val wider = city ?: municipality ?: county
        return when {
            local != null && wider != null && !wider.equals(local, ignoreCase = true) -> "$local, $wider"
            local != null -> local
            else -> wider
        }
    }
}
