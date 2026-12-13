package com.thelightphone.nature.text

/**
 * A failure the user is going to read, named rather than written out.
 *
 * The layers that discover these — Pl@ntNet's reply, a half-written model file — have no
 * business knowing which language the tool is set to, and an exception carrying an English
 * sentence would survive every translation and surface untranslated at the worst moment.
 * So they throw a [reason] and the screen turns it into words.
 *
 * Anything else that goes wrong still arrives as an ordinary exception; [messageFor]
 * shows its own message when it has one, because a technical message in the wrong
 * language beats no message at all.
 */
class NatureFailure(val reason: Reason, val detail: String? = null) :
    Exception(detail?.let { "${reason.name}: $it" } ?: reason.name) {

    enum class Reason {
        NoPlantRecognised,
        NoMatchForPhoto,
        PlantNetUnavailable,
        PlantNetKeyRejected,
        UnreadablePhoto,
        CouldNotSaveFile,
    }

    /** HTTP status, or the file name — whatever [reason] needs to be specific. */
    val status: Int? get() = detail?.toIntOrNull()
}

/** What to put on screen for a failure, in the language the tool is set to. */
fun messageFor(throwable: Throwable, strings: NatureStrings, fallback: String): String =
    when {
        throwable is NatureFailure -> when (throwable.reason) {
            NatureFailure.Reason.NoPlantRecognised -> strings.noPlantRecognised
            NatureFailure.Reason.NoMatchForPhoto -> strings.noMatchForPhoto
            NatureFailure.Reason.PlantNetUnavailable ->
                strings.plantNetUnavailable(throwable.status ?: 0)
            NatureFailure.Reason.PlantNetKeyRejected -> strings.plantNetKeyRejected
            NatureFailure.Reason.UnreadablePhoto -> strings.couldNotReadPhoto
            NatureFailure.Reason.CouldNotSaveFile ->
                strings.couldNotSaveFile(throwable.detail.orEmpty())
        }

        else -> throwable.message?.takeIf { it.isNotBlank() } ?: fallback
    }
