package com.thelightphone.nature.text

/** The tool as it was written. Also the fallback for anything a new language misses. */
object EnglishStrings : NatureStrings {

    override val language = Language.English
    override val datePattern = "d MMM yyyy"

    override val tabPlants = "PLANTS"
    override val tabBirds = "BIRDS"
    override val tabFound = "FOUND"

    override val titlePlants = "Plants"
    override val titleBirds = "Birds"
    override val titleFound = "Found"
    override val titleResult = "Result"
    override val titleSpecies = "Species"
    override val titleHeard = "Heard"
    override val titleSettings = "Settings"

    override val back = "Back"
    override val hidePhotos = "Hide photos"
    override val showPhotos = "Show photos"
    override val settings = "Settings"
    override val saveTicked = "Save the ticked species"
    override val deleteSpecies = "Delete species"
    override val closePhoto = "Close"
    override val photoJustTaken = "The photo just taken"

    override val noPlantsYet = "No plants yet"
    override val noBirdsYet = "No birds yet"

    override val unknownSpecies = "Unknown species"
    override val family = "Family"
    override val growsInNorway = "Grows in Norway"
    override val poisonous = "Poisonous"
    override val about = "About"
    override val eachTime = "Each time"
    override val birdNetId = "BirdNET id"
    override val yes = "Yes"
    override val no = "No"
    override fun percent(value: Int) = "$value%"
    override fun certainty(percent: Int) = "Certainty $percent%"
    override fun found(date: String) = "Found $date"
    override fun foundTimesOn(times: Int, date: String) = "Found $times times on $date"
    override fun foundTimesBetween(times: Int, first: String, last: String) =
        "Found $times times, $first to $last"

    override fun deleteSpeciesQuestion(name: String, sightings: Int) =
        if (sightings > 1) "Delete $name and all $sightings sightings?" else "Delete $name?"

    override fun deleteSightingQuestion(name: String, date: String, place: String?) =
        "Delete the $name from $date${place?.let { ", $it" } ?: ""}?"

    override val cannotBeUndone = "This cannot be undone."
    override val otherSightingsStay = "The other sightings stay."
    override val thisDay = "this day"
    override val cancelButton = "CANCEL"
    override val deleteButton = "DELETE"

    override val photosInList = "Photos in list"
    override val order = "Order"
    override val orderAlphabetical = "A-Z"
    override val orderNewest = "Newest first"
    override val languageSetting = "Language"
    override val useForSetting = "Use for"
    override val useForBoth = "Birds and plants"
    override val useForBirds = "Birds"
    override val useForPlants = "Plants"
    override val plantNetKeySetting = "Pl@ntNet key"
    override val photoFromWikimedia = "Photo: Wikimedia Commons"
    override val plantNetKeyNotSet = "Not set"
    override val plantNetKeyNeeded =
        "Plants are identified by Pl@ntNet, which needs your own free key.\n\n" +
            "Get one at my.plantnet.org, then tap here to enter it."
    override val plantNetKeyRejected = "Pl@ntNet did not accept the key. Check it in Settings."
    override val keyChecking = "Checking the key with Pl@ntNet…"
    override fun keyWorks(dailyIdentifications: Int?) =
        "The key works and is saved." +
            (dailyIdentifications?.let { "\n\nIt allows $it plant identifications a day." } ?: "") +
            "\n\nTap to continue."
    override val keyRefused =
        "Pl@ntNet did not accept this key, so it was not saved.\n\nTap to try again."
    override val keyUnchecked =
        "Pl@ntNet could not be reached to check the key. It is saved, and will be checked " +
            "the first time you identify a plant.\n\nTap to continue."
    override val useForBothDetail = "Birds by their song, plants from a photo."
    override val useForBirdsDetail = "Only birds. The plants button and plants in Found are hidden."
    override val useForPlantsDetail = "Only plants. The birds button and birds in Found are hidden."
    override val on = "On"
    override val off = "Off"

    override val identifying = "Identifying…"
    override val titleAlbum = "Album"
    override val albumLoading = "Opening the album…"
    override val albumEmpty = "No photos in the album yet."
    override val albumNoAccess = "Nature can't see the album yet. Tap to allow access."
    override val tapToTryAgain = "Tap to try again"
    override val whichOneIsIt = "Which one is it?"
    override val bestMatch = "Best match"
    override val saving = "Saving…"

    override val modelsIntro = "Bird songs are recognised on the phone itself, " +
        "but the two models have to be downloaded first — about 25 MB, once."
    override val download = "DOWNLOAD"
    override val microphoneNeeded = "The microphone has to be allowed before the phone can listen."
    override val allow = "ALLOW"
    override val listen = "LISTEN"
    override val listening = "Listening…"
    override val listeningNoLocation = "Listening… (no location)"
    override val stop = "STOP"
    override val nothingHeardYet =
        "Nothing recognised yet. Keep the phone still and give it a few seconds."
    override fun downloading(percent: Int) = "Downloading… $percent%"
    override fun heardSpecies(count: Int) =
        if (count > 1) "Heard $count species" else "Heard one species"

    override val modelsCouldNotLoad = "The bird models could not be loaded"
    override val downloadDidNotFinish = "The download did not finish"
    override val microphoneStopped = "The microphone stopped"
    override val couldNotIdentifyPhoto = "Couldn't identify this photo"
    override val noPlantRecognised = "No plant recognised in this photo"
    override val noMatchForPhoto = "No match found for this photo"
    override val couldNotReadPhoto = "Couldn't read the photo"
    override val somethingWentWrong = "That didn't work"
    override fun plantNetUnavailable(status: Int) = "Pl@ntNet could not answer ($status)"
    override fun couldNotSaveFile(name: String) = "Could not save $name"
}
