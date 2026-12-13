package com.thelightphone.nature.birds

import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp

/**
 * BirdNET, run on the phone.
 *
 * The algorithm is whoBIRD's, reproduced rather than copied — its own implementation is
 * welded to an Activity, a Context and a LiveData, none of which exist in a tool module.
 * What matters is preserved exactly, because these are the parts that change the answer:
 *
 *  - the classifier is fed **raw** 16-bit sample values widened to float, not samples
 *    normalised to ±1, which is what the published FP16 model expects;
 *  - its outputs are logits, so each needs a sigmoid before it means anything;
 *  - the second model ("meta") turns a place and a time of year into a prior for every
 *    one of the 6522 species, and the two are blended rather than multiplied, so an
 *    unexpected bird is penalised but never ruled out. A gull in a car park is unusual;
 *    a gull in a car park is also very often what it is.
 */
class BirdClassifier(
    private val labels: BirdLabels,
    private val metaInfluence: Float = DEFAULT_META_INFLUENCE,
) {
    private var interpreter: Interpreter? = null
    private var metaInterpreter: Interpreter? = null

    /** Samples the model wants in one go — 144000, i.e. three seconds at 48 kHz. */
    var inputLength: Int = 0
        private set

    private var classCount: Int = 0

    /**
     * Per-species prior from the meta model. All 1 until a location is known, which is
     * exactly "no opinion": the blend below then leaves the classifier's own answer
     * untouched, so the tool still works with location refused or switched off.
     */
    // Swapped whole by setLocation while classify runs on another thread.
    @Volatile
    private var priors: FloatArray = FloatArray(0) { 1f }

    fun load(models: BirdModels) {
        close()
        interpreter = Interpreter(models.classifier.mapped(), Interpreter.Options())
        metaInterpreter = Interpreter(models.meta.mapped(), Interpreter.Options())
        inputLength = interpreter!!.getInputTensor(0).shape()[1]
        classCount = interpreter!!.getOutputTensor(0).shape()[1]
        priors = FloatArray(classCount) { 1f }
    }

    val isLoaded: Boolean get() = interpreter != null

    /**
     * Narrows the expected species to what is plausible here and now.
     *
     * [weekOfYear] is BirdNET's own 48-week year, not a calendar week. The thresholds
     * collapse a continuous probability into four levels, which is whoBIRD's choice and
     * is what keeps a merely uncommon species from being suppressed outright.
     */
    fun setLocation(latitude: Double, longitude: Double, dayOfYear: Int) {
        val meta = metaInterpreter ?: return
        val week = ceil(dayOfYear * 48.0 / 366.0)
        val input = FloatBuffer.allocate(3).apply {
            put(0, latitude.toFloat())
            put(1, longitude.toFloat())
            put(2, (cos(Math.toRadians(week * 7.5)) + 1.0).toFloat())
            rewind()
        }
        val output = FloatBuffer.allocate(classCount)
        meta.run(input, output)
        output.rewind()
        val raw = FloatArray(classCount)
        output.get(raw)
        priors = FloatArray(classCount) { i -> threshold(raw[i]) }
    }

    /** Forgets any location prior — used when a listening session has no fix. */
    fun clearLocation() {
        priors = FloatArray(classCount) { 1f }
    }

    /**
     * One three-second window in, the species above [minimumProbability] out, most
     * likely first. [samples] must be [inputLength] raw PCM values.
     */
    fun classify(samples: FloatArray, minimumProbability: Float = MINIMUM_PROBABILITY): List<BirdDetection> {
        val model = interpreter ?: return emptyList()
        if (samples.size != inputLength) return emptyList()

        val input = FloatBuffer.wrap(samples)
        val output = FloatBuffer.allocate(classCount)
        model.run(input, output)
        output.rewind()
        val logits = FloatArray(classCount)
        output.get(logits)

        val detections = ArrayList<BirdDetection>(4)
        for (index in logits.indices) {
            val probability = sigmoid(logits[index]) *
                (1 - metaInfluence + metaInfluence * priors[index])
            if (probability >= minimumProbability && labels.isBird(index)) {
                detections += BirdDetection(
                    speciesIndex = index,
                    probability = probability,
                    scientificName = labels.latinName(index).orEmpty(),
                    norwegianName = labels.norwegianName(index),
                    englishName = labels.englishName(index),
                )
            }
        }
        return detections.sortedByDescending { it.probability }
    }

    fun close() {
        interpreter?.close()
        metaInterpreter?.close()
        interpreter = null
        metaInterpreter = null
    }

    private fun threshold(probability: Float): Float = when {
        probability >= 0.01f -> 1f
        probability >= 0.008f -> 0.8f
        probability >= 0.001f -> 0.5f
        else -> 0f
    }

    private fun sigmoid(x: Float): Float = (1.0 / (1.0 + exp(-x.toDouble()))).toFloat()

    private fun File.mapped() = FileChannel.open(toPath(), StandardOpenOption.READ).use { channel ->
        channel.map(FileChannel.MapMode.READ_ONLY, 0, channel.size())
    }

    companion object {
        /** whoBIRD's own default: the place-and-season prior counts for 60%. */
        const val DEFAULT_META_INFLUENCE = 0.6f

        /**
         * Below this a "detection" is noise. whoBIRD shows anything over 0.3; this tool
         * saves what it shows, so it asks for more before putting a name on screen.
         */
        const val MINIMUM_PROBABILITY = 0.5f
    }
}

/** One species heard in one window. */
data class BirdDetection(
    val speciesIndex: Int,
    val probability: Float,
    val scientificName: String,
    val norwegianName: String?,
    val englishName: String?,
)
