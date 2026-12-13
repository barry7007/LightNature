package com.thelightphone.nature.media

import com.thelightphone.nature.data.Kind
import com.thelightphone.nature.data.Observation
import com.thelightphone.nature.data.SpeciesEntry
import java.io.File

/**
 * Where a species' picture is on disk.
 *
 * Two directories on purpose, matching the two columns of [SpeciesEntry]: a plant shows
 * the photo the user took, a bird shows a stock photo of the species. Rows store bare
 * filenames, so this is the one place that knows which directory a name belongs to —
 * and the import script writes into these same two directories.
 */
class PhotoFiles(filesDir: File) {
    private val captures = File(filesDir, "captures")
    private val speciesPhotos = File(filesDir, "species_photos")

    fun of(entry: SpeciesEntry): File? =
        resolve(entry.kind, entry.capturedMediaPath, entry.referencePhotoPath)

    fun of(observation: Observation): File? =
        resolve(observation.kind, observation.capturedMediaPath, observation.referencePhotoPath)

    private fun resolve(kind: Kind, captured: String?, reference: String?): File? = when (kind) {
        Kind.Plant -> captured?.let { File(captures, it) }
        Kind.Bird -> reference?.let { File(speciesPhotos, it) }
    }
}
