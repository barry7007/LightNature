package com.thelightphone.nature.identify

import android.graphics.BitmapFactory
import com.thelightphone.nature.data.Kind
import com.thelightphone.nature.data.NorwegianNameCacheDao
import com.thelightphone.nature.species.NorwegianNameResolver
import com.thelightphone.nature.text.NatureFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * How large the photo is allowed to be when it is handed to Pl@ntNet.
 *
 * The camera returns a full-resolution JPEG; decoded at that size it is tens of
 * megabytes against a 256 MB app ceiling, and the service resizes it anyway. 1024 px on
 * the long side is comfortably more than the model uses.
 */
private const val UPLOAD_PX = 1024

/**
 * Plants, via Pl@ntNet, with the Norwegian name resolved before the result is shown.
 *
 * Two name sources, in this order: Pl@ntNet's own Bokmål common name, which covers
 * garden and indoor plants, then Artsdatabanken, which is authoritative for Norwegian
 * nature but has no entry at all for a banana plant. Botany learned that the hard way
 * and the order is its conclusion, not a guess.
 */
class PlantIdentifier(
    nameCache: NorwegianNameCacheDao,
) : Identifier {

    /**
     * The user's own Pl@ntNet key, from Settings. Each user brings one: the tool is
     * published as source, and a key built into it would be everyone's key.
     * Kept current by the view model; blank until one is entered.
     */
    @Volatile
    var apiKey: String = ""

    private val api = PlantNetApi()
    private val norwegian = NorwegianNameResolver(nameCache)

    override suspend fun identify(mediaPath: String): Result<List<Candidate>> = runCatching {
        val bitmap = withContext(Dispatchers.IO) {
            val file = File(mediaPath)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / (sample * 2) >= UPLOAD_PX) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw NatureFailure(NatureFailure.Reason.UnreadablePhoto)

        val identifications = api.identify(bitmap, apiKey).getOrThrow()

        // Matches that would read "0%" are noise beside a real one. If that is all there is,
        // the best of them is still shown: better one doubtful name than an empty page.
        val plausible = identifications.filter { it.confidencePercent >= 1 }
            .ifEmpty { identifications.take(1) }

        plausible.map { identification ->
            Candidate(
                kind = Kind.Plant,
                scientificName = identification.latinName,
                commonName = identification.englishName,
                confidence = identification.confidencePercent / 100.0,
                family = identification.family,
                description = identification.description,
            )
        }
    }

    /**
     * Fills in the Norwegian name and whether the species grows in Norway.
     *
     * Deliberately separate from [identify] and run only on the candidate the user
     * actually keeps. Naming all three costs up to six more requests over mobile data
     * before anything appears on screen, and two of those answers would always be thrown
     * away. The one that is kept is worth the wait.
     */
    /** Whether [key] works, asked of Pl@ntNet before it is saved. */
    suspend fun checkKey(key: String): KeyCheck = api.checkKey(key)

    suspend fun enrich(candidate: Candidate): Candidate {
        val fromPlantNet = api.norwegianName(candidate.scientificName, apiKey)
        // Artsdatabanken is asked either way: even when Pl@ntNet has named the plant, it
        // is the only source for whether the species occurs in Norway, and its answers
        // are cached locally for good.
        val fromArtsdatabanken = norwegian.resolve(candidate.scientificName)
        return candidate.copy(
            norwegianName = fromPlantNet ?: fromArtsdatabanken.vernacularName,
            foundInNorway = fromArtsdatabanken.foundInNorway,
        )
    }
}
