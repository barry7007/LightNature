package com.thelightphone.nature.identify

import com.thelightphone.nature.data.Kind

/**
 * One candidate species, whatever produced it. Both identify paths converge on this, so
 * everything downstream — result screen, saving, the collection — is written once.
 */
data class Candidate(
    val kind: Kind,
    val scientificName: String,
    val commonName: String? = null,
    /** 0.0-1.0. PlantNet reports a score; the bird classifier reports a softmax probability. */
    val confidence: Double,
    /** Reference photo URL if the source supplied one — see [com.thelightphone.nature.species.SpeciesPhoto]. */
    val photoUrl: String? = null,
    /**
     * Norwegian name, already resolved by whichever identifier produced this candidate.
     * Null means nobody has one for this species, not that nobody asked.
     */
    val norwegianName: String? = null,
    /** Whether Artsdatabanken knows the species as occurring in Norway. Null = unknown. */
    val foundInNorway: Boolean? = null,
    // Plant-only, carried straight through to the saved row.
    val family: String? = null,
    val description: String? = null,
    // Bird-only. The model's own class number is kept so a saved sighting can be matched
    // back to the species list, exactly as Fugl's rows were during the import.
    val birdNetId: Int? = null,
)

/**
 * Identifies a species from a captured file. Deliberately file-in / candidates-out: it
 * keeps CameraX and AudioRecord out of the identify layer, and makes both paths testable
 * against a fixture without a device.
 */
interface Identifier {
    /** Best matches, most confident first. Empty when nothing was recognised. */
    suspend fun identify(mediaPath: String): Result<List<Candidate>>
}
