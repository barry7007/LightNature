package com.thelightphone.nature.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ObservationDao {
    /** Newest first, both kingdoms interleaved — the shared collection view. */
    @Query("SELECT * FROM observations ORDER BY observedAtMs DESC")
    fun observeAll(): Flow<List<Observation>>

    /** The same list narrowed to one kingdom, for a "birds only" filter in the collection. */
    @Query("SELECT * FROM observations WHERE kind = :kind ORDER BY observedAtMs DESC")
    fun observeByKind(kind: Kind): Flow<List<Observation>>

    /**
     * One row per species, carrying its first sighting and a total count.
     *
     * Relies on SQLite's documented behaviour that bare columns selected alongside a
     * min() aggregate are taken from the row that produced that minimum — so latitude,
     * photo and id all belong to the first sighting rather than to an arbitrary one.
     *
     * Species identity is COALESCE(scientificName, norwegianName): birds imported from
     * Fugl have no Latin name at all, so grouping on the scientific name alone would
     * collapse every one of them into a single null bucket.
     */
    @Query(
        """
        SELECT id, kind, scientificName, norwegianName, commonName,
               MIN(observedAtMs) AS observedAtMs,
               latitude, longitude, capturedMediaPath, referencePhotoPath,
               COUNT(*) AS sightings
        FROM observations
        GROUP BY kind, COALESCE(scientificName, norwegianName)
        ORDER BY observedAtMs DESC
        """
    )
    fun observeSpecies(): Flow<List<SpeciesEntry>>

    @Query("SELECT * FROM observations WHERE id = :id")
    suspend fun byId(id: Long): Observation?

    /**
     * Everything known about one species as a whole: how often it has been found, and
     * the first and most recent time.
     *
     * Keyed the same way [observeSpecies] groups — COALESCE(scientificName,
     * norwegianName) — so a species page and its row in the list can never disagree
     * about what counts as the same species.
     */
    @Query(
        """
        SELECT COUNT(*) AS sightings,
               MIN(observedAtMs) AS firstSeenMs,
               MAX(observedAtMs) AS lastSeenMs
        FROM observations
        WHERE kind = :kind AND COALESCE(scientificName, norwegianName) = :speciesKey
        """
    )
    suspend fun speciesSummary(kind: Kind, speciesKey: String): SpeciesSummary

    /**
     * Every sighting of one species, newest first — the raw log the collection hides.
     */
    @Query(
        """
        SELECT * FROM observations
        WHERE kind = :kind AND COALESCE(scientificName, norwegianName) = :speciesKey
        ORDER BY observedAtMs DESC
        """
    )
    suspend fun sightingsOf(kind: Kind, speciesKey: String): List<Observation>

    /** Removes one sighting, leaving the rest of the species alone. */
    @Query("DELETE FROM observations WHERE id = :id")
    suspend fun deleteSighting(id: Long): Int

    /** Deletes every sighting of one species. Returns how many rows went. */
    @Query(
        """
        DELETE FROM observations
        WHERE kind = :kind AND COALESCE(scientificName, norwegianName) = :speciesKey
        """
    )
    suspend fun deleteSpecies(kind: Kind, speciesKey: String): Int

    /** Bird species that were saved without a photo of the species. */
    @Query(
        """
        SELECT DISTINCT scientificName FROM observations
        WHERE kind = :kind AND referencePhotoPath IS NULL AND scientificName IS NOT NULL
        """
    )
    suspend fun speciesWithoutPhoto(kind: Kind = Kind.Bird): List<String>

    /** Gives every sighting of [scientificName] that has no photo of the species this one. */
    @Query(
        """
        UPDATE observations SET referencePhotoPath = :photo
        WHERE kind = :kind AND scientificName = :scientificName AND referencePhotoPath IS NULL
        """
    )
    suspend fun setMissingPhoto(scientificName: String, photo: String, kind: Kind = Kind.Bird): Int

    @Insert
    suspend fun insert(observation: Observation): Long

    @Delete
    suspend fun delete(observation: Observation)
}
