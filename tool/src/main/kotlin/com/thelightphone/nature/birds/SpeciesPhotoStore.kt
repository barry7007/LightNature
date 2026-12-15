package com.thelightphone.nature.birds

import com.thelightphone.nature.species.SpeciesPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Stock photographs of species, kept beside the user's own photos but never mixed with
 * them — a picture *of* a magpie is not a picture *the user took* of a magpie.
 *
 * New files are named `wiki-<Scientific_name>.jpg` (see [SpeciesPhoto]). Files named by a
 * Macaulay asset id, from Fugl or from earlier versions of this tool, are left where they
 * are and still drawn: rows point at their own file, whatever its name.
 */
class SpeciesPhotoStore(filesDir: File) {

    private val directory = File(filesDir, "species_photos")

    /** The local filename for [scientificName]'s photo, downloading it once if it is not here yet. */
    suspend fun fetch(scientificName: String?): String? = withContext(Dispatchers.IO) {
        if (scientificName.isNullOrBlank()) return@withContext null
        val name = "wiki-" + scientificName.trim().replace(Regex("[^A-Za-z0-9]+"), "_") + ".jpg"
        val file = File(directory, name)
        if (file.isFile) return@withContext file.name

        runCatching {
            val url = SpeciesPhoto.birdPhotoUrl(scientificName) ?: return@runCatching null
            directory.mkdirs()
            val part = File(directory, "$name.part")
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", SpeciesPhoto.USER_AGENT)
            // Saving waits for this download, and without limits a dead connection waits forever.
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            try {
                connection.inputStream.use { input -> part.outputStream().use(input::copyTo) }
            } finally {
                connection.disconnect()
            }
            check(part.renameTo(file)) { "could not store $name" }
            file.name
        }.getOrNull()
        // A missing photo is not a failure worth reporting: the species page simply has
        // no picture, and it is tried again the next time the tool opens.
    }
}
