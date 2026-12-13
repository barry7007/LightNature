package com.thelightphone.nature.text

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/**
 * The languages the tool speaks.
 *
 * Each one's [label] is written in that language, never translated: a Norwegian reader
 * looking for Norwegian looks for the word "Norsk", and someone who has landed in the
 * wrong language by accident needs to recognise their way out.
 *
 * [locale] is what dates are formatted with, so switching language moves "18 Sep 2026"
 * to "18. sep. 2026" as well as moving the words around it.
 */
enum class Language(val tag: String, val label: String) {
    English("en", "English"),
    Norwegian("nb", "Norsk"),
    ;

    val locale: Locale get() = Locale.forLanguageTag(tag)
}

/**
 * Every word the tool says, in one place per language.
 *
 * Kotlin rather than `res/values-nb/`: Android's own resource lookup follows the *system*
 * locale, and switching that from inside a sideloaded tool means either recreating the
 * activity under an overridden configuration or pulling in AppCompat's locale delegate —
 * both of them fighting the single [com.thelightphone.sdk.LightScreen] this tool lives
 * in. An interface costs nothing at runtime, switches instantly, and the compiler refuses
 * to let a language fall behind the other: a new string will not build until both
 * implementations have it.
 *
 * Interpolated lines are functions rather than format strings for the same reason — word
 * order and plural rules differ between the two languages, and each implementation gets
 * to decide its own.
 */
interface NatureStrings {

    val language: Language

    /**
     * How a date is written. The locale alone is not enough: Norwegian writes the day as
     * an ordinal — "19. sep. 2026" — and English does not.
     */
    val datePattern: String

    // ── The bottom bar, which is present on every screen ───────────────────────────
    val tabPlants: String
    val tabBirds: String
    val tabFound: String

    // ── Top-bar titles ────────────────────────────────────────────────────────────
    val titlePlants: String
    val titleBirds: String
    val titleFound: String
    val titleResult: String
    val titleSpecies: String
    val titleHeard: String
    val titleSettings: String

    // ── Spoken only to the accessibility layer ────────────────────────────────────
    val back: String
    val hidePhotos: String
    val showPhotos: String
    val settings: String
    val saveTicked: String
    val deleteSpecies: String
    val closePhoto: String
    val photoJustTaken: String

    // ── Found ─────────────────────────────────────────────────────────────────────
    val noPlantsYet: String
    val noBirdsYet: String

    // ── The species page ──────────────────────────────────────────────────────────
    val unknownSpecies: String
    val family: String
    val growsInNorway: String
    val poisonous: String
    val about: String
    val eachTime: String
    val birdNetId: String
    val yes: String
    val no: String
    /** A number as a percentage — Norwegian puts a space before the sign, English does not. */
    fun percent(value: Int): String
    fun certainty(percent: Int): String
    fun found(date: String): String
    fun foundTimesOn(times: Int, date: String): String
    fun foundTimesBetween(times: Int, first: String, last: String): String

    // ── Deleting ──────────────────────────────────────────────────────────────────
    fun deleteSpeciesQuestion(name: String, sightings: Int): String
    fun deleteSightingQuestion(name: String, date: String, place: String?): String
    val cannotBeUndone: String
    val otherSightingsStay: String
    val thisDay: String
    val cancelButton: String
    val deleteButton: String

    // ── Settings ──────────────────────────────────────────────────────────────────
    val photosInList: String
    val order: String
    val orderAlphabetical: String
    val orderNewest: String
    val languageSetting: String
    val useForSetting: String
    val useForBoth: String
    val useForBirds: String
    val useForPlants: String
    val plantNetKeySetting: String
    val photoFromWikimedia: String
    val plantNetKeyNotSet: String
    /** Shown on PLANTS until a key is entered: what it is, where to get one, how to enter it. */
    val plantNetKeyNeeded: String
    val plantNetKeyRejected: String
    val keyChecking: String
    fun keyWorks(dailyIdentifications: Int?): String
    val keyRefused: String
    val keyUnchecked: String
    val useForBothDetail: String
    val useForBirdsDetail: String
    val useForPlantsDetail: String
    val on: String
    val off: String

    // ── Plants ────────────────────────────────────────────────────────────────────
    val identifying: String
    val titleAlbum: String
    val albumLoading: String
    val albumEmpty: String
    val albumNoAccess: String
    val tapToTryAgain: String
    val whichOneIsIt: String
    val bestMatch: String
    val saving: String

    // ── Birds ─────────────────────────────────────────────────────────────────────
    val modelsIntro: String
    val download: String
    val microphoneNeeded: String
    val allow: String
    val listen: String
    val listening: String
    val listeningNoLocation: String
    val stop: String
    val nothingHeardYet: String
    fun downloading(percent: Int): String
    fun heardSpecies(count: Int): String

    // ── When something goes wrong ─────────────────────────────────────────────────
    val modelsCouldNotLoad: String
    val downloadDidNotFinish: String
    val microphoneStopped: String
    val couldNotIdentifyPhoto: String
    val noPlantRecognised: String
    val noMatchForPhoto: String
    val couldNotReadPhoto: String
    val somethingWentWrong: String
    fun plantNetUnavailable(status: Int): String
    fun couldNotSaveFile(name: String): String
}

fun stringsFor(language: Language): NatureStrings = when (language) {
    Language.English -> EnglishStrings
    Language.Norwegian -> NorwegianStrings
}

/**
 * The language the screens are being drawn in.
 *
 * Static, because changing it is a whole-tool event: every string on screen changes at
 * once, so there is nothing to gain from recomposing only the readers.
 */
val LocalStrings = staticCompositionLocalOf<NatureStrings> { EnglishStrings }
