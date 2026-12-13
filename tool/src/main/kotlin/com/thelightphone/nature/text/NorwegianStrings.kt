package com.thelightphone.nature.text

/**
 * Bokmål, in the same plain register as the English: short labels, full sentences only
 * where something has to be explained, and no exclamation marks.
 *
 * Two small conventions differ from the English and are deliberate: a space before the
 * percent sign, which is how Norwegian writes it, and an en dash for the date range.
 */
object NorwegianStrings : NatureStrings {

    override val language = Language.Norwegian
    override val datePattern = "d. MMM yyyy"

    // FLORA, not PLANTER: the bar gives each of its three buttons a third of the screen
    // and seven letters do not fit — "PLANTER" comes out as "PLANT…". The three words that
    // do. The page it opens is still titled Planter.
    override val tabPlants = "FLORA"
    override val tabBirds = "FUGLER"
    override val tabFound = "FUNNET"

    override val titlePlants = "Planter"
    override val titleBirds = "Fugler"
    override val titleFound = "Funnet"
    override val titleResult = "Resultat"
    override val titleSpecies = "Art"
    override val titleHeard = "Hørt"
    override val titleSettings = "Innstillinger"

    override val back = "Tilbake"
    override val hidePhotos = "Skjul bilder"
    override val showPhotos = "Vis bilder"
    override val settings = "Innstillinger"
    override val saveTicked = "Lagre de avkryssede artene"
    override val deleteSpecies = "Slett arten"
    override val closePhoto = "Lukk"
    override val photoJustTaken = "Bildet du nettopp tok"

    override val noPlantsYet = "Ingen planter ennå"
    override val noBirdsYet = "Ingen fugler ennå"

    override val unknownSpecies = "Ukjent art"
    override val family = "Familie"
    override val growsInNorway = "Vokser i Norge"
    override val poisonous = "Giftig"
    override val about = "Om"
    override val eachTime = "Hver gang"
    override val birdNetId = "BirdNET-id"
    override val yes = "Ja"
    override val no = "Nei"
    override fun percent(value: Int) = "$value %"
    override fun certainty(percent: Int) = "Sikkerhet $percent %"
    override fun found(date: String) = "Funnet $date"
    override fun foundTimesOn(times: Int, date: String) = "Funnet $times ganger den $date"
    override fun foundTimesBetween(times: Int, first: String, last: String) =
        "Funnet $times ganger, $first–$last"

    override fun deleteSpeciesQuestion(name: String, sightings: Int) =
        if (sightings > 1) "Slett $name og alle $sightings observasjonene?" else "Slett $name?"

    override fun deleteSightingQuestion(name: String, date: String, place: String?) =
        "Slett $name fra $date${place?.let { ", $it" } ?: ""}?"

    override val cannotBeUndone = "Dette kan ikke angres."
    override val otherSightingsStay = "De andre observasjonene beholdes."
    override val thisDay = "denne dagen"
    override val cancelButton = "AVBRYT"
    override val deleteButton = "SLETT"

    override val photosInList = "Bilder i listen"
    override val order = "Rekkefølge"
    override val orderAlphabetical = "A–Å"
    override val orderNewest = "Nyeste først"
    override val languageSetting = "Språk"
    override val useForSetting = "Bruk til"
    override val useForBoth = "Fugler og planter"
    override val useForBirds = "Fugler"
    override val useForPlants = "Planter"
    override val plantNetKeySetting = "Pl@ntNet-nøkkel"
    override val photoFromWikimedia = "Foto: Wikimedia Commons"
    override val plantNetKeyNotSet = "Ikke satt"
    override val plantNetKeyNeeded =
        "Planter gjenkjennes av Pl@ntNet, som trenger din egen gratis nøkkel.\n\n" +
            "Hent en på my.plantnet.org, og trykk her for å skrive den inn."
    override val plantNetKeyRejected = "Pl@ntNet godtok ikke nøkkelen. Sjekk den under Innstillinger."
    override val keyChecking = "Sjekker nøkkelen hos Pl@ntNet…"
    override fun keyWorks(dailyIdentifications: Int?) =
        "Nøkkelen virker og er lagret." +
            (dailyIdentifications?.let { "\n\nDen gir $it plantegjenkjenninger om dagen." } ?: "") +
            "\n\nTrykk for å fortsette."
    override val keyRefused =
        "Pl@ntNet godtok ikke denne nøkkelen, så den ble ikke lagret.\n\nTrykk for å prøve igjen."
    override val keyUnchecked =
        "Fikk ikke kontakt med Pl@ntNet for å sjekke nøkkelen. Den er lagret, og sjekkes " +
            "første gang du gjenkjenner en plante.\n\nTrykk for å fortsette."
    override val useForBothDetail = "Fugler på sangen, planter fra et bilde."
    override val useForBirdsDetail = "Bare fugler. Planteknappen og plantene i Funnet skjules."
    override val useForPlantsDetail = "Bare planter. Fugleknappen og fuglene i Funnet skjules."
    override val on = "På"
    override val off = "Av"

    override val identifying = "Identifiserer…"
    override val titleAlbum = "Album"
    override val albumLoading = "Åpner albumet…"
    override val albumEmpty = "Ingen bilder i albumet ennå."
    override val albumNoAccess = "Nature har ikke tilgang til albumet ennå. Trykk for å gi tilgang."
    override val tapToTryAgain = "Trykk for å prøve igjen"
    override val whichOneIsIt = "Hvilken er det?"
    override val bestMatch = "Beste treff"
    override val saving = "Lagrer…"

    override val modelsIntro = "Fuglesang gjenkjennes på telefonen selv, " +
        "men de to modellene må lastes ned først – omtrent 25 MB, én gang."
    override val download = "LAST NED"
    override val microphoneNeeded = "Mikrofonen må tillates før telefonen kan lytte."
    override val allow = "TILLAT"
    override val listen = "LYTT"
    override val listening = "Lytter…"
    override val listeningNoLocation = "Lytter… (ingen posisjon)"
    override val stop = "STOPP"
    override val nothingHeardYet =
        "Ingenting gjenkjent ennå. Hold telefonen stille og gi den noen sekunder."
    override fun downloading(percent: Int) = "Laster ned… $percent %"
    override fun heardSpecies(count: Int) =
        if (count > 1) "Hørte $count arter" else "Hørte én art"

    override val modelsCouldNotLoad = "Fuglemodellene kunne ikke lastes"
    override val downloadDidNotFinish = "Nedlastingen ble ikke fullført"
    override val microphoneStopped = "Mikrofonen stoppet"
    override val couldNotIdentifyPhoto = "Kunne ikke kjenne igjen dette bildet"
    override val noPlantRecognised = "Ingen plante gjenkjent i dette bildet"
    override val noMatchForPhoto = "Ingen treff for dette bildet"
    override val couldNotReadPhoto = "Kunne ikke lese bildet"
    override val somethingWentWrong = "Det gikk ikke"
    override fun plantNetUnavailable(status: Int) = "Pl@ntNet kunne ikke svare ($status)"
    override fun couldNotSaveFile(name: String) = "Kunne ikke lagre $name"
}
