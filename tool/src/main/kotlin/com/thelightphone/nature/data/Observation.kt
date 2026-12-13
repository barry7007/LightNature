package com.thelightphone.nature.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * What was identified. The single discriminator that lets plants and birds share one
 * table, one collection screen and one detail screen — which is the whole reason this
 * tool exists rather than two tools.
 */
enum class Kind { Plant, Bird }

/**
 * One sighting, of either kingdom.
 *
 * The column set is shaped by what actually has to be imported out of the two existing
 * tools, checked against their live databases rather than guessed:
 *
 *  - Botany (`plant_history`, 15 rows) stores `latinName` AND a Norwegian `commonName`,
 *    plus four plant-only facts, and the user's own photo. It records no location.
 *  - Fugl (`BirdObservations`, 21 rows) stores only a Norwegian `SpeciesName` — no Latin
 *    name at all — with a BirdNET id, a probability and a lat/lon. Its stored images are
 *    cached *reference* photos of the species, not a recording of the sighting.
 *
 * Hence: [scientificName] is nullable (Fugl has none), and the two kinds of image are
 * separate fields, because conflating "the photo I took" with "a stock photo of this
 * species" would silently turn Fugl's reference images into fake observation media.
 */
@Entity(tableName = "observations")
data class Observation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: Kind,
    /**
     * Latin/scientific name — the stable identity where it exists. Null for observations
     * imported from Fugl, which only ever stored the Norwegian name.
     */
    val scientificName: String? = null,
    /** Norwegian name, from Artsdatabanken or carried in from either tool's own store. */
    val norwegianName: String? = null,
    /** English/common name as the identifying source gave it, when it gave one. */
    val commonName: String? = null,
    /**
     * 0.0-1.0: PlantNet's score, or the classifier's probability. Null for everything
     * imported from Botany, which never stored one — better an absent number than an
     * invented 1.0 that would read as certainty.
     */
    val confidence: Double? = null,
    /**
     * Epoch millis. Botany stored a date only ("2026-07-30"), so its imported rows land
     * at local midnight and their time-of-day means nothing.
     */
    val observedAtMs: Long,
    /** Null for everything imported from Botany, which never recorded where. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    /**
     * Where that was, in words: "Majorstuen, Oslo".
     *
     * Kept alongside the coordinates rather than instead of them. The numbers are the
     * raw truth and are what the bird model wants; the name is what a person recognises
     * on a species page a year later. Resolved once when the find is saved and stored,
     * so an old find keeps its place name without asking the internet again — and so a
     * find made with no signal simply has none.
     */
    val placeName: String? = null,

    /**
     * The photo the user took or the audio they recorded. A bare filename, resolved
     * against `files/captures/` — a bare name rather than an absolute path so the rows
     * survive being moved between installs, which is exactly what the import does.
     */
    val capturedMediaPath: String? = null,
    /**
     * A cached reference image OF the species — what Fugl keeps in files/species_photos,
     * and what [com.thelightphone.nature.species.SpeciesPhoto] fetches for a new
     * identification. Distinct from [capturedMediaPath] on purpose. Also a bare
     * filename, resolved against `files/species_photos/`.
     */
    val referencePhotoPath: String? = null,

    // ── Plant-only, always null for birds ──────────────────────────────────────────
    // Carried so the Botany import loses nothing. Nullable columns rather than a JSON
    // blob so they stay queryable ("show me everything poisonous").
    val family: String? = null,
    val description: String? = null,
    val foundInNorway: Boolean? = null,
    val isPoisonous: Boolean? = null,

    // ── Bird-only, always null for plants ──────────────────────────────────────────
    /** whoBIRD/BirdNET's own species index, kept so a re-identification can be matched up. */
    val birdNetId: Int? = null,
)
