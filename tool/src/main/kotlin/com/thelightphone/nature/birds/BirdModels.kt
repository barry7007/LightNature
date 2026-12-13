package com.thelightphone.nature.birds

import com.thelightphone.nature.text.NatureFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

/**
 * The two TensorFlow models the bird identification needs, fetched on first use.
 *
 * They are NOT bundled. The classifier is ~25 MB, which would triple the size of the
 * tool for a feature that only matters once the user goes outside, and whoBIRD — which
 * publishes these very files — downloads them for the same reason. What ships in the APK
 * is the ~4 MB LiteRT runtime and the species labels.
 *
 * FP16 rather than FP32: half the download, and the difference is inaudible in the
 * results. The files come from woheller69's whoBIRD-TFlite repository, which is where
 * whoBIRD itself gets them.
 */
class BirdModels(filesDir: File) {

    private val directory = File(filesDir, "models")
    val classifier = File(directory, "model.tflite")
    val meta = File(directory, "metaModel.tflite")

    val isReady: Boolean get() = classifier.isFile && meta.isFile

    /**
     * Downloads whatever is missing, reporting progress 0..1.
     *
     * Each file is written to a `.part` first and only then renamed: an interrupted
     * download must not leave a truncated model behind that looks ready and then fails
     * deep inside the interpreter.
     */
    suspend fun download(onProgress: (Float) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            directory.mkdirs()
            val jobs = listOf(CLASSIFIER_URL to classifier, META_URL to meta)
                .filterNot { (_, file) -> file.isFile }
            jobs.forEachIndexed { index, (url, file) ->
                fetch(url, file) { fraction ->
                    onProgress((index + fraction) / jobs.size)
                }
            }
            onProgress(1f)
        }
    }

    private fun fetch(url: String, destination: File, onProgress: (Float) -> Unit) {
        val connection = URL(url).openConnection()
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        val total = connection.contentLengthLong.takeIf { it > 0 }
        val part = File(destination.path + ".part")
        connection.getInputStream().use { input ->
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var written = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    if (total != null) onProgress((written.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        if (!part.renameTo(destination)) {
            part.delete()
            throw NatureFailure(NatureFailure.Reason.CouldNotSaveFile, destination.name)
        }
    }

    private companion object {
        const val CLASSIFIER_URL =
            "https://raw.githubusercontent.com/woheller69/whoBIRD-TFlite/master/BirdNET_GLOBAL_6K_V2.4_Model_FP16.tflite"
        const val META_URL =
            "https://raw.githubusercontent.com/woheller69/whoBIRD-TFlite/master/BirdNET_GLOBAL_6K_V2.4_MData_Model_V2_FP16.tflite"
    }
}
