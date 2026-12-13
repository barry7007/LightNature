package com.thelightphone.nature.data

/**
 * One species as the collection shows it: the FIRST time it was identified, plus how many
 * times it has been seen since.
 *
 * The observations table stays a full log — every Gråmåke heard on the breakwater is still
 * a row — because a sighting count and a "first seen" date are only derivable if the raw
 * sightings survive. This is the derived view, not a second store.
 */
data class SpeciesEntry(
    val id: Long,
    val kind: Kind,
    val scientificName: String?,
    val norwegianName: String?,
    /** English/common name, when the identifying source gave one. */
    val commonName: String?,
    /** Millis of the FIRST identification of this species. */
    val observedAtMs: Long,
    /** Where it was first identified. Null for the Botany back-catalogue, which stored none. */
    val latitude: Double?,
    val longitude: Double?,
    /** The photo the user took, for plants. Bare filename under `files/captures/`. */
    val capturedMediaPath: String?,
    /** Stock photo OF the species, for birds. Bare filename under `files/species_photos/`. */
    val referencePhotoPath: String?,
    /** Total rows for this species, so the list can read "Kråke ×4". */
    val sightings: Int,
) {
    /**
     * What to show: Norwegian, then English, then Latin. Norwegian first because it is
     * the point of the Artsdatabanken lookup; Latin last because it is the one name that
     * always exists for a plant and never reads as a name to a person.
     */
    val displayName: String get() =
        norwegianName ?: commonName ?: scientificName ?: UNNAMED

    private companion object {
        /**
         * A row with no name at all, which the schema allows and nothing has yet produced.
         * Left untranslated here and replaced with the language's own words on screen —
         * see [com.thelightphone.nature.text.NatureStrings.unknownSpecies] — because this
         * value is also what the collection is sorted by.
         */
        const val UNNAMED = ""
    }
}

/** Counts for one species, for its own page. */
data class SpeciesSummary(
    val sightings: Int,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
)

/**
 * How a species is identified across its rows: the Latin name where there is one, the
 * Norwegian name where there is not.
 *
 * Fugl's 21 imported birds had no Latin name at all until the import filled it in from
 * whoBIRD's labels, and a plant identified before an Artsdatabanken lookup has no
 * Norwegian name — so neither column alone can be the key.
 */
val Observation.speciesKey: String get() = scientificName ?: norwegianName ?: "Unknown species"
