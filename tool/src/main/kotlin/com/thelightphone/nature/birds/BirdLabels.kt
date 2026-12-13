package com.thelightphone.nature.birds

/**
 * The BirdNET species list, in two parallel files bundled in `assets/birdnet/`.
 *
 * All three are indexed by the model's own class number: line *n+1* of each file
 * describes species *n*. That single fact is what let the old Fugl observations recover
 * their Latin and English names during the import — they stored only a BirdNET id and a
 * Norwegian name — and it is what lets a live detection be named in all three languages
 * here without a network call.
 *
 * Bundled rather than downloaded: 550 KB is nothing next to the models, and a bird
 * identified in a forest with no signal still needs its name.
 *
 * Lines look like `Corvus cornix_kråke`; the Latin name is the same in every file, so it
 * is read once from the Norwegian one.
 */
class BirdLabels private constructor(
    private val latin: List<String>,
    private val norwegian: List<String>,
    private val english: List<String>,
) {
    val size: Int get() = latin.size

    fun latinName(index: Int): String? = latin.getOrNull(index)
    fun norwegianName(index: Int): String? = norwegian.getOrNull(index)?.takeIf { it.isNotBlank() }
    fun englishName(index: Int): String? = english.getOrNull(index)?.takeIf { it.isNotBlank() }

    /**
     * False for BirdNET's eleven non-bird classes (Dog, Engine, Human vocal, Siren, …). They
     * are what the model uses to say "that was not a bird"; shown as finds they would offer
     * to save a car. Real species all have a two-part Latin name, these have none.
     */
    fun isBird(index: Int): Boolean = latin.getOrNull(index)?.let { it !in NON_BIRD_CLASSES } ?: false

    companion object {
        private val NON_BIRD_CLASSES = setOf(
            "Dog", "Engine", "Environmental", "Fireworks", "Gun", "Human non-vocal",
            "Human vocal", "Human whistle", "Noise", "Power tools", "Siren",
        )

        /** [readAsset] is the SDK's asset reader — a tool has no other way in. */
        fun load(readAsset: (String) -> ByteArray): BirdLabels {
            val no = readAsset("birdnet/labels_no.txt").decodeToString().lines()
            val en = readAsset("birdnet/labels_en.txt").decodeToString().lines()
            return BirdLabels(
                latin = no.map { it.substringBefore('_') },
                norwegian = no.map { it.substringAfter('_', "") },
                english = en.map { it.substringAfter('_', "") },
            )
        }
    }
}
