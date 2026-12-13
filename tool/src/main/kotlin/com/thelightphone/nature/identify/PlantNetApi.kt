package com.thelightphone.nature.identify

import com.thelightphone.nature.species.NorwegianLookupStatus
import com.thelightphone.nature.text.NatureFailure

import android.graphics.Bitmap
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.io.ByteArrayOutputStream
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val PLANTNET_IDENTIFY_URL = "https://my-api.plantnet.org/v2/identify/all"
private const val PLANTNET_SPECIES_URL = "https://my-api.plantnet.org/v2/species"
private const val PLANTNET_QUOTA_URL = "https://my-api.plantnet.org/v2/quota"
private const val NORWEGIAN_BOKMAL = "nb"
private const val ENGLISH = "en"

// The species endpoint has no exact-name filter, only a prefix; a full binomial narrows it to a
// handful of rows (the species plus its subspecies), so this only needs to be large enough to
// contain the exact match, not to page through a genus.
private const val SPECIES_PAGE_SIZE = 20

/** What we actually know about an identification - deliberately does not include toxicity,
 *  since neither Pl@ntNet nor Artsdatabanken provides it and guessing would be unsafe.
 *
 *  [commonName] is the headline name and follows the fallback chain (Pl@ntNet's Norwegian, then
 *  Artsdatabanken's, then English, then latin). Each source also keeps its own answer intact so
 *  the result screen can show which lookup produced what, and where one came up empty -
 *  collapsing them into a single name is what made a wrong Artsdatabanken match
 *  indistinguishable from a species that simply has no Norwegian name.
 *  [plantNetNorwegianName], [artsdatabankenName], [foundInNorway] and [artsdatabankenStatus] are
 *  filled in by [BotanyRepository] - see its `identify()`. */
data class PlantIdentification(
    val commonName: String,
    val latinName: String,
    val family: String,
    val confidencePercent: Int,
    val description: String,
    val foundInNorway: Boolean = false,
    val plantNetNorwegianName: String? = null,
    val artsdatabankenName: String? = null,
    val englishName: String? = null,
    val artsdatabankenStatus: NorwegianLookupStatus = NorwegianLookupStatus.UNAVAILABLE,
) {
    /** The Norwegian name to lead with. Pl@ntNet's is everyday Norwegian and nearly always
     *  present; Artsdatabanken's is taxonomically stricter but often absent, and for a dandelion
     *  says "ugraslovetenner" where a person would say "lovetann". */
    val norwegianName: String? get() = plantNetNorwegianName ?: artsdatabankenName
}

/** What Pl@ntNet said about a key. See [PlantNetApi.checkKey]. */
sealed interface KeyCheck {
    data object Checking : KeyCheck
    /** [dailyIdentifications] is the key's daily identify quota, when Pl@ntNet says. */
    data class Works(val dailyIdentifications: Int?) : KeyCheck
    data object Rejected : KeyCheck
    data object Unreachable : KeyCheck
}

@Serializable
internal data class PlantNetQuota(val quota: PlantNetQuotaCounts? = null)

@Serializable
internal data class PlantNetQuotaCounts(val identify: Int? = null)

@Serializable
internal data class PlantNetResponse(val results: List<PlantNetResult> = emptyList())

@Serializable
internal data class PlantNetResult(
    val score: Double = 0.0,
    val species: PlantNetSpecies,
)

@Serializable
internal data class PlantNetSpecies(
    @SerialName("scientificNameWithoutAuthor") val scientificName: String,
    val commonNames: List<String> = emptyList(),
    val family: PlantNetTaxon? = null,
    val genus: PlantNetTaxon? = null,
)

@Serializable
internal data class PlantNetTaxon(
    @SerialName("scientificNameWithoutAuthor") val scientificName: String,
)

internal class PlantNetApi {
    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
        // Without this the OkHttp engine defaults apply (10s read/write), which this request
        // routinely exceeds: it uploads a JPEG and then waits on Pl@ntNet's inference. The
        // failure surfaced as "Socket timeout has expired ... socket_timeout=unknown" -- the
        // "unknown" being the tell that no timeout was configured here at all. Values match
        // DiaryApi's, the other Ktor client in this family of tools.
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000L
            socketTimeoutMillis = 60_000L
            connectTimeoutMillis = 15_000L
        }
    }

    /**
     * The best [maxResults] matches, most confident first.
     *
     * Botany asked for one and showed it as the answer. This tool asks for a few and
     * lets the user pick, because a photo of a leaf is often genuinely ambiguous and the
     * second suggestion is frequently the right one — and because a saved wrong
     * identification is the one thing here that is tedious to undo.
     */
    suspend fun identify(photo: Bitmap, apiKey: String, maxResults: Int = 3): Result<List<PlantIdentification>> = runCatching {
        if (apiKey.isBlank()) throw NatureFailure(NatureFailure.Reason.PlantNetKeyRejected)

        val jpegBytes = ByteArrayOutputStream().use { stream ->
            photo.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            stream.toByteArray()
        }

        val response = client.post("$PLANTNET_IDENTIFY_URL?api-key=$apiKey&nb-results=$maxResults") {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("organs", "auto")
                        append(
                            "images",
                            jpegBytes,
                            Headers.build {
                                append(HttpHeaders.ContentType, "image/jpeg")
                                append(HttpHeaders.ContentDisposition, "filename=\"plant.jpg\"")
                            },
                        )
                    },
                ),
            )
        }

        if (!response.status.isSuccess()) {
            // 404 is not a failure, it is Pl@ntNet's answer: nothing in this photo looks
            // like a plant it knows. Saying so in plain words matters, because this is
            // the most common outcome of a hurried photo and the raw JSON reads like the
            // tool is broken.
            if (response.status.value == 404) {
                throw NatureFailure(NatureFailure.Reason.NoPlantRecognised)
            }
            // Each user brings their own key (Settings), so a mistyped one is the likely
            // cause of these and deserves words that say where to fix it.
            if (response.status.value == 401 || response.status.value == 403) {
                throw NatureFailure(NatureFailure.Reason.PlantNetKeyRejected)
            }
            // The body is read for the log's sake, not the screen's: whatever Pl@ntNet
            // says here is English JSON and the status is the part a person can act on.
            println("Pl@ntNet ${response.status.value}: ${response.bodyAsText().take(200)}")
            throw NatureFailure(
                NatureFailure.Reason.PlantNetUnavailable,
                response.status.value.toString(),
            )
        }

        val parsed: PlantNetResponse = response.body()
        if (parsed.results.isEmpty()) throw NatureFailure(NatureFailure.Reason.NoMatchForPhoto)
        parsed.results.map { it.toIdentification() }
    }

    /** Pl@ntNet's own Bokmal common name for a species, which covers far more than Artsdatabanken
     *  does - cultivated and indoor plants have Norwegian names here (Musa acuminata -> "Banan")
     *  while Artsdatabanken, being a register of Norwegian nature, has no entry for them at all.
     *
     *  This is a separate request rather than `lang=nb` on the identify call because that would
     *  replace the English names instead of adding to them, and we want to show both. It costs
     *  nothing: `/v2/quota` caps `identify` only, and this endpoint is not metered. Returns null
     *  for both "no Norwegian name" and "lookup failed" - unlike Artsdatabanken this is a
     *  secondary source, so the distinction isn't surfaced. */
    suspend fun norwegianName(scientificName: String, apiKey: String): String? =
        commonName(scientificName, apiKey, NORWEGIAN_BOKMAL)

    /** The English common name for a species. Same endpoint and same caveats as
     *  [norwegianName] — it exists because the collection only stores one common name (the
     *  Norwegian one when there is one), so the English name a plant was identified under is
     *  not kept and has to be asked for again when a saved plant is opened. */
    suspend fun englishName(scientificName: String, apiKey: String): String? =
        commonName(scientificName, apiKey, ENGLISH)

    private suspend fun commonName(
        scientificName: String,
        apiKey: String,
        lang: String,
    ): String? = runCatching {
        val response = client.get(PLANTNET_SPECIES_URL) {
            parameter("api-key", apiKey)
            parameter("lang", lang)
            parameter("prefix", scientificName)
            parameter("pageSize", SPECIES_PAGE_SIZE)
        }
        if (!response.status.isSuccess()) return@runCatching null

        val species: List<PlantNetSpecies> = response.body()
        species.firstOrNull { it.scientificName.equals(scientificName, ignoreCase = true) }
            ?.commonNames
            ?.firstOrNull()
    }.getOrNull()

    /**
     * Asks Pl@ntNet whether [apiKey] is valid, without spending an identification: the quota
     * endpoint is not metered. 200 means the key works (with today's identify quota, when
     * given); 401/403 means it was refused; anything else, or no network, means unknown.
     */
    suspend fun checkKey(apiKey: String): KeyCheck = runCatching {
        val response = client.get(PLANTNET_QUOTA_URL) { parameter("api-key", apiKey) }
        when {
            response.status.value == 401 || response.status.value == 403 -> KeyCheck.Rejected
            response.status.isSuccess() -> KeyCheck.Works(
                runCatching { response.body<PlantNetQuota>().quota?.identify }.getOrNull(),
            )
            else -> KeyCheck.Unreachable
        }
    }.getOrDefault(KeyCheck.Unreachable)

    fun close() = client.close()
}

private fun PlantNetResult.toIdentification(): PlantIdentification {
    val family = species.family?.scientificName ?: species.genus?.scientificName ?: "Unknown family"
    val englishName = species.commonNames.firstOrNull()
    return PlantIdentification(
        commonName = englishName ?: species.scientificName,
        englishName = englishName,
        latinName = species.scientificName,
        family = family,
        confidencePercent = (score * 100).toInt().coerceIn(0, 100),
        description = "Identified as ${species.scientificName}, a member of the $family family.",
    )
}
