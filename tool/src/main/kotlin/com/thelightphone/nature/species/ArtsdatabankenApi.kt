package com.thelightphone.nature.species

import com.thelightphone.nature.data.NorwegianNameCacheDao
import com.thelightphone.nature.data.NorwegianNameCacheEntity

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val ARTSDATABANKEN_RESOURCE_URL = "https://artsdatabanken.no/api/Resource/"
private const val FINNES_I_NORGE_TAG = "FinnesINorge"
private const val SPECIES_RANK = "Rank/species"

// Artsdatabanken's name search is fuzzy and returns candidates in no useful order: asking for
// "Picea abies" puts the subspecies "Picea abies abies" (europagran) ahead of the species itself
// (gran), and "Taraxacum officinale" leads with an unrelated microspecies that has no Norwegian
// name at all. Taking the first row therefore silently produces a wrong name or a spurious miss,
// so we pull a page of candidates and pick the right one ourselves - see [selectBestMatch].
private const val CANDIDATE_PAGE_SIZE = 20

/** Why a lookup produced (or failed to produce) a Norwegian name. Distinguishing [NO_MATCH] from
 *  [UNAVAILABLE] matters on screen: the first is a fact about the species (a houseplant that
 *  doesn't occur in Norway genuinely has no Norwegian name), the second is a fact about the
 *  network, and rendering them identically makes the app impossible to debug from the outside. */
enum class NorwegianLookupStatus {
    /** Artsdatabanken returned a vernacular name. */
    RESOLVED,

    /** Artsdatabanken answered, but has no Norwegian name for this species. */
    NO_MATCH,

    /** The service couldn't be reached or didn't answer usefully. Nothing is known either way. */
    UNAVAILABLE,
}

/** The Norwegian name (if any) and Norway-occurrence fact for one scientific name. */
data class NorwegianNameResult(
    val vernacularName: String?,
    val foundInNorway: Boolean,
    val status: NorwegianLookupStatus,
) {
    companion object {
        val Unavailable = NorwegianNameResult(null, foundInNorway = false, status = NorwegianLookupStatus.UNAVAILABLE)
    }
}

@Serializable
private data class ArtsdatabankenResource(
    @SerialName("AcceptedNameUsage") val acceptedNameUsage: AcceptedNameUsage? = null,
    @SerialName("SubType") val subTypes: List<String>? = null,
    @SerialName("Tags") val tags: List<String>? = null,
    @SerialName("VernacularName") val vernacularNames: List<String>? = null,
    // The recommended-name fields are the authoritative pick per written standard. The plain
    // VernacularName array is unordered and mixes languages - for Picea abies it contains the
    // Northern Sami "guossa" alongside the Bokmal "gran" - so it's only a last resort.
    @SerialName("RecommendedVernacularName_nb-NO") val recommendedBokmal: String? = null,
    @SerialName("RecommendedVernacularName_nn-NO") val recommendedNynorsk: String? = null,
) {
    val scientificName: String get() = acceptedNameUsage?.scientificName.orEmpty()

    val norwegianName: String?
        get() = recommendedBokmal ?: recommendedNynorsk ?: vernacularNames?.firstOrNull()

    val foundInNorway: Boolean get() = tags?.contains(FINNES_I_NORGE_TAG) == true

    val isSpeciesRank: Boolean get() = subTypes?.contains(SPECIES_RANK) == true
}

@Serializable
private data class AcceptedNameUsage(
    @SerialName("ScientificName") val scientificName: String? = null,
)

/** Picks the candidate that actually corresponds to [scientificName], rejecting the fuzzy
 *  near-misses the API pads its results with. Only an exact name match or the species' own
 *  aggregate (`"Taraxacum officinale agg."`) is eligible - anything else is a different species
 *  and its Norwegian name would be plain wrong.
 *
 *  Among eligible rows, having a name wins first: `Taraxacum officinale` matches two unnamed
 *  entries exactly, while the correct answer (ugraslovetenner) sits on the aggregate. Preferring
 *  the exact rank there would reintroduce the very miss this is meant to fix. */
private fun List<ArtsdatabankenResource>.selectBestMatch(scientificName: String): ArtsdatabankenResource? {
    val target = scientificName.trim().lowercase(Locale.ROOT)
    return filter {
        val candidate = it.scientificName.lowercase(Locale.ROOT)
        candidate == target || candidate == "$target agg."
    }.minWithOrNull(
        compareBy(
            { if (it.norwegianName != null) 0 else 1 },
            { if (it.scientificName.lowercase(Locale.ROOT) == target) 0 else 1 },
            { if (it.isSpeciesRank) 0 else 1 },
            { if (it.foundInNorway) 0 else 1 },
        ),
    )
}

/** Unauthenticated lookup against Artsdatabanken's taxon resource. Never throws - any HTTP or
 *  parse failure surfaces as [NorwegianLookupStatus.UNAVAILABLE] rather than "this species has no
 *  Norwegian name", so a transient outage never gets cached as a permanent miss - see
 *  [NorwegianNameResolver]. */
internal class ArtsdatabankenApi {
    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
        // Same gap PlantNetApi had -- no plugin meant the OkHttp 10s defaults applied
        // silently. Deliberately tighter than PlantNetApi's 60s though: that one uploads a
        // photo and waits on inference, whereas this is a small GET that only enriches the
        // result with a Norwegian name. lookup() already degrades to the English common name
        // when it comes back empty, so failing fast beats making the user wait a minute for
        // something optional.
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000L
            socketTimeoutMillis = 20_000L
            connectTimeoutMillis = 10_000L
        }
    }

    suspend fun lookup(scientificName: String): NorwegianNameResult = runCatching {
        val response = client.get(ARTSDATABANKEN_RESOURCE_URL) {
            parameter("Take", CANDIDATE_PAGE_SIZE)
            parameter("Type", "taxon")
            parameter("Name", scientificName)
        }
        if (!response.status.isSuccess()) return@runCatching NorwegianNameResult.Unavailable

        val resources: List<ArtsdatabankenResource> = response.body()
        // An empty list is a real answer, not a failure: the species simply isn't in the
        // Norwegian taxonomy, which is the expected outcome for houseplants.
        val match = resources.selectBestMatch(scientificName)
            ?: return@runCatching NorwegianNameResult(null, false, NorwegianLookupStatus.NO_MATCH)

        val name = match.norwegianName
        NorwegianNameResult(
            vernacularName = name,
            foundInNorway = match.foundInNorway,
            status = if (name != null) NorwegianLookupStatus.RESOLVED else NorwegianLookupStatus.NO_MATCH,
        )
    }.getOrElse { NorwegianNameResult.Unavailable }

    fun close() = client.close()
}

/** Resolves a scientific name to its Norwegian vernacular name, backed by a local cache: the
 *  mapping never changes, so a species seen once resolves offline from then on. Only genuine
 *  Artsdatabanken answers are cached; an [NorwegianLookupStatus.UNAVAILABLE] result is not
 *  written, so it's retried next time instead of sticking forever. */
internal class NorwegianNameResolver(
    private val dao: NorwegianNameCacheDao,
    private val api: ArtsdatabankenApi = ArtsdatabankenApi(),
) {
    suspend fun resolve(scientificName: String): NorwegianNameResult = withContext(Dispatchers.IO) {
        val key = scientificName.trim().lowercase(Locale.ROOT)
        dao.get(key)?.let {
            return@withContext NorwegianNameResult(
                vernacularName = it.vernacularName,
                foundInNorway = it.foundInNorway,
                status = if (it.vernacularName != null) {
                    NorwegianLookupStatus.RESOLVED
                } else {
                    NorwegianLookupStatus.NO_MATCH
                },
            )
        }

        val fetched = api.lookup(scientificName)
        if (fetched.status != NorwegianLookupStatus.UNAVAILABLE) {
            dao.insert(NorwegianNameCacheEntity(key, fetched.vernacularName, fetched.foundInNorway))
        }
        fetched
    }
}
