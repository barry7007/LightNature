package com.thelightphone.nature.birds

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Turns a stream of microphone buffers into a stream of species.
 *
 * It listens the way a person does: continuously, over a moving three-second window,
 * reporting whatever it recognises as it goes. It never stops at the first bird — on a
 * spring morning there are usually several singing at once, and stopping would mean the
 * loudest one always wins.
 *
 * The window advances by [hopSamples] (one second) between runs rather than being
 * consumed whole, so a call that straddles two windows is still heard in one of them.
 */
class BirdListener(private val classifier: BirdClassifier) {

    fun listen(audio: Flow<ShortArray>, sampleRate: Int): Flow<List<BirdDetection>> = flow {
        val size = classifier.inputLength
        if (size <= 0) return@flow

        val window = FloatArray(size)
        var written = 0L
        var lastRunAt = 0L
        val hop = sampleRate.toLong()

        audio.collect { chunk ->
            for (sample in chunk) {
                // Raw sample values, not normalised — see BirdClassifier.
                window[((written++) % size).toInt()] = sample.toFloat()
            }
            // Nothing is classified until three full seconds have been heard; a
            // half-filled window is mostly silence and produces confident nonsense.
            if (written < size || written - lastRunAt < hop) return@collect
            lastRunAt = written

            val ordered = FloatArray(size)
            val start = (written % size).toInt()
            for (i in 0 until size) ordered[i] = window[(start + i) % size]

            val detections = classifier.classify(ordered)
            if (detections.isNotEmpty()) emit(detections)
        }
    }.flowOn(Dispatchers.Default)
}
