package com.thelightphone.nature

import androidx.lifecycle.viewModelScope
import com.thelightphone.nature.data.NatureDatabase
import com.thelightphone.nature.data.Kind
import com.thelightphone.nature.data.Observation
import com.thelightphone.nature.data.SpeciesEntry
import com.thelightphone.nature.data.SpeciesSummary
import com.thelightphone.nature.data.speciesKey
import com.thelightphone.nature.identify.Candidate
import com.thelightphone.nature.identify.PlantIdentifier
import com.thelightphone.nature.birds.BirdClassifier
import com.thelightphone.nature.birds.BirdDetection
import com.thelightphone.nature.birds.BirdListener
import com.thelightphone.nature.birds.BirdModels
import com.thelightphone.nature.birds.SpeciesPhotoStore
import com.thelightphone.sdk.audio.CaptureConfig
import com.thelightphone.sdk.audio.LightAudio
import com.thelightphone.nature.prefs.NaturePreferences
import com.thelightphone.nature.species.PlaceNames
import com.thelightphone.nature.prefs.SortOrder
import com.thelightphone.nature.prefs.UseFor
import com.thelightphone.nature.identify.KeyCheck
import com.thelightphone.nature.text.Language
import com.thelightphone.nature.text.NatureStrings
import com.thelightphone.nature.text.messageFor
import com.thelightphone.nature.text.stringsFor
import com.thelightphone.sdk.LightViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Collator
import java.util.Locale

/**
 * The three fixed destinations of the bottom bar, in bar order.
 *
 * These are the whole top level of the tool: there is no home screen above them. One
 * package is one row in the LightOS menu, so the choice between plants and birds has to
 * be made in-app — but it is made by the bar being permanently present, not by a chooser
 * screen the user has to pass through on the way in.
 */
enum class NatureTab {
    Plants,
    Birds,
    Found,
}

/** The tab the tool opens on. Deliberately the one that starts no camera and no microphone. */
val LAUNCH_TAB = NatureTab.Found

/**
 * A screen. Each tab has a root screen that is always beneath it, plus anything stacked
 * on top of that root while the user is in this tab.
 */
sealed interface NatureScreen {

    // ── Tab roots ──────────────────────────────────────────────────────────────────
    data object PlantCapture : NatureScreen

    data object BirdRecorder : NatureScreen

    data object FoundList : NatureScreen

    // ── Stacked on top of a root ───────────────────────────────────────────────────
    data class Result(val candidates: List<Candidate>, val mediaPath: String?) : NatureScreen

    data class Detail(val observationId: Long) : NatureScreen

    /**
     * What a whole listening session heard. Separate from [Result] because a recording
     * can contain several species at once and every one of them may be worth keeping,
     * whereas a photo is of one plant and the user picks which one it is.
     */
    data class BirdResults(val candidates: List<Candidate>) : NatureScreen

    data object Settings : NatureScreen

    /**
     * One photograph, as large as the screen allows, and zoomable.
     *
     * It carries the file rather than an id because that is all it needs, and because a
     * viewer that re-reads the table to find out what to draw can find the row gone.
     * It is a screen in the stack rather than a modal so the tool's existing rules apply
     * to it unchanged: switching tab leaves it, and there is always exactly one way back.
     */
    data class Photo(val path: String, val label: String) : NatureScreen

    /** PLANTS → ALBUM: pick a photo already in the LightOS album to identify (AlbumScreen.kt). */
    data object AlbumPick : NatureScreen

    /**
     * Typing in the Pl@ntNet key. Full screen like [Photo], because the SDK's text editor
     * brings its own top bar and keyboard; reached from Settings or from PLANTS' notice.
     */
    data object PlantNetKey : NatureScreen

    /** The result of checking a key that was just entered. Replaces the editor in the stack. */
    data object KeyResult : NatureScreen

    /**
     * A full page for picking one setting's value, like Prat's choosers: every option on its
     * own row with what it means, the current one ticked. Picking one goes straight back.
     */
    data class Choose(val setting: ChoiceSetting) : NatureScreen
}

/** The settings that are picked on a [NatureScreen.Choose] page rather than toggled in place. */
enum class ChoiceSetting { UseFor, Order, Language }

/** The root that sits at the bottom of [tab]'s stack. */
fun rootOf(tab: NatureTab): NatureScreen = when (tab) {
    NatureTab.Plants -> NatureScreen.PlantCapture
    NatureTab.Birds -> NatureScreen.BirdRecorder
    NatureTab.Found -> NatureScreen.FoundList
}

/**
 * The species page's own state, loaded when it opens rather than derived from the list:
 * it needs the full observation row, which the collection query does not carry.
 */
data class DetailState(
    val observation: Observation,
    val summary: SpeciesSummary,
    /** Every sighting of this species, newest first. */
    val sightings: List<Observation> = emptyList(),
    /** True once DELETE has been pressed and the page is asking whether it meant it. */
    val confirmingDelete: Boolean = false,
    /** Set while the page is asking about deleting ONE sighting rather than the species. */
    val confirmingSightingId: Long? = null,
)

/** Where the bird half is: it cannot listen until it has downloaded its models. */
enum class BirdPhase { NeedsModels, Downloading, Ready, Listening }

data class BirdState(
    val phase: BirdPhase = BirdPhase.NeedsModels,
    /** 0..1 while downloading. */
    val progress: Float = 0f,
    /**
     * Best probability heard for each species so far this session, most likely first.
     * Keyed by species so a crow calling nine times is one entry, not nine.
     */
    val heard: List<BirdDetection> = emptyList(),
    val usingLocation: Boolean = false,
    val error: String? = null,
)

data class NatureUiState(
    val tab: NatureTab = LAUNCH_TAB,
    /**
     * What is stacked above each tab's root, per tab. Empty list = sitting on the root.
     *
     * Per-tab rather than one global stack so that leaving a tab and coming back lands
     * where you were, and so that "back" can never carry you sideways into a screen that
     * belongs to a different tab.
     */
    val stacks: Map<NatureTab, List<NatureScreen>> = emptyMap(),
    /** Species, split and sorted the way the Found page draws them. */
    val plants: List<SpeciesEntry> = emptyList(),
    val birds: List<SpeciesEntry> = emptyList(),
    val detail: DetailState? = null,
    /**
     * Where the phone was when the capture was taken — read at capture time, not at save
     * time, because by the time a name has been chosen the user may have walked on.
     */
    val pendingLocation: Pair<Double, Double>? = null,
    /** The BIRDS tab's own state. Named for the activity, not the kingdom: [birds] above
     *  is the collection's bird species, and the two are different things. */
    val listening: BirdState = BirdState(),
    /**
     * Which rows of the bird results are ticked, by index.
     *
     * It lives in the state rather than in the results screen because the button that
     * acts on it is in the TOP BAR, which is composed before the screen below it — a
     * selection kept inside the screen is invisible to the bar until something else
     * forces a recomposition, which is exactly how the save button came to be
     * permanently greyed out.
     */
    val selectedResults: Set<Int> = emptySet(),
    /**
     * Bumped every time the tool leaves the screen. The UI keys the Found list on it, so
     * a new visit starts at the top: clearing the navigation state is not enough on its
     * own, because a scroll position lives in the composition and outlives it.
     */
    val visit: Int = 0,
    val showPhotos: Boolean = true,
    val sortOrder: SortOrder = SortOrder.Alphabetical,
    /** Which language every word on screen is in. Settings changes it; nothing else does. */
    val language: Language = Language.English,
    /** Which kingdoms are switched on. Decides the bottom bar and what Found lists. */
    val useFor: UseFor = UseFor.Both,
    val plantNetKey: String = "",
    /** The key on the [NatureScreen.KeyResult] page and what Pl@ntNet said about it. */
    val keyCheck: KeyCheck? = null,
    val pendingKey: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
) {
    /** Where the user actually is. */
    val screen: NatureScreen get() = stacks[tab]?.lastOrNull() ?: rootOf(tab)

    /**
     * Whether the top bar shows a back arrow. False on a tab root: there is nothing above
     * it to return from, and the bar below is how you leave. This is the invariant that
     * keeps a user from being stranded on a phone with no system back button — every
     * chain of screens terminates at a tab root, and every tab root is one tap away.
     */
    val canGoBack: Boolean get() = !stacks[tab].isNullOrEmpty()

    /** The bottom bar, in order: only the kingdoms switched on, then FOUND. */
    val tabs: List<NatureTab>
        get() = NatureTab.entries.filter {
            when (it) {
                NatureTab.Plants -> useFor.plants
                NatureTab.Birds -> useFor.birds
                NatureTab.Found -> true
            }
        }
}

class NatureViewModel(
    private val database: NatureDatabase,
    private val preferences: NaturePreferences,
    private val filesDir: File,
    private val plantIdentifier: PlantIdentifier,
    private val birdClassifier: BirdClassifier,
    private val audio: LightAudio,
    /** Coordinates now, or null when location is off, refused or simply not fixed yet. */
    private val location: suspend () -> Pair<Double, Double>?,
    /** The LightOS album (Light's LightMedia), for PLANTS → ALBUM. */
    val media: com.thelightphone.sdk.LightMedia,
) : LightViewModel<Unit>() {

    private val captures = File(filesDir, "captures")
    private val birdModels = BirdModels(filesDir)
    private val speciesPhotos = SpeciesPhotoStore(filesDir)
    private val placeNames = PlaceNames()
    private val listener = BirdListener(birdClassifier)
    private var listeningJob: Job? = null

    private val _uiState = MutableStateFlow(NatureUiState())
    val uiState: StateFlow<NatureUiState> = _uiState.asStateFlow()

    /**
     * The words this half of the tool needs. The screens read the language out of the
     * state; the view model keeps its own copy because the messages it writes — a failed
     * download, a photo Pl@ntNet could not place — are composed here, long after the
     * screen that will show them was drawn.
     */
    private var strings: NatureStrings = stringsFor(NatureUiState().language)

    init {
        // The collection is whatever is in the table, not something the UI accumulates —
        // so rows imported from Botany and Fugl behind the app's back show up the same as
        // ones identified in it.
        viewModelScope.launch {
            combine(
                database.observations().observeSpecies(),
                preferences.settings,
            ) { rows, settings -> rows to settings }
                .collect { (rows, settings) ->
                    _uiState.value = _uiState.value.copy(
                        plants = rows.filter { it.kind == Kind.Plant }.sortedBy(settings.sortOrder, settings.language),
                        birds = rows.filter { it.kind == Kind.Bird }.sortedBy(settings.sortOrder, settings.language),
                        showPhotos = settings.showPhotos,
                        sortOrder = settings.sortOrder,
                        language = settings.language,
                        useFor = settings.useFor,
                        plantNetKey = settings.plantNetKey,
                    )
                    plantIdentifier.apiKey = settings.plantNetKey
                    strings = stringsFor(settings.language)
                }
        }
        viewModelScope.launch { fetchMissingBirdPhotos() }
    }

    /**
     * Birds saved without a photo — no signal at the time, or a version whose photo download
     * failed — get one the next time the tool opens. The list redraws as each one lands.
     */
    private suspend fun fetchMissingBirdPhotos() {
        database.observations().speciesWithoutPhoto().forEach { scientificName ->
            speciesPhotos.fetch(scientificName)?.let { photo ->
                database.observations().setMissingPhoto(scientificName, photo)
            }
        }
    }

    /** Dismisses a failed identification and returns the viewfinder. */
    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    // ── Birds ─────────────────────────────────────────────────────────────────────

    /** Called when the BIRDS tab appears: are the models here, and are they loaded? */
    fun prepareBirds() {
        if (_uiState.value.listening.phase == BirdPhase.Listening) return
        viewModelScope.launch {
            val ready = birdModels.isReady
            if (ready && !birdClassifier.isLoaded) {
                runCatching { withContext(Dispatchers.Default) { birdClassifier.load(birdModels) } }
                    .onFailure { failure ->
                        setBirds(
                            phase = BirdPhase.NeedsModels,
                            error = messageFor(failure, strings, strings.modelsCouldNotLoad),
                        )
                        return@launch
                    }
            }
            setBirds(phase = if (ready) BirdPhase.Ready else BirdPhase.NeedsModels, error = null)
        }
    }

    fun downloadBirdModels() {
        if (_uiState.value.listening.phase == BirdPhase.Downloading) return
        viewModelScope.launch {
            setBirds(phase = BirdPhase.Downloading, progress = 0f, error = null)
            birdModels.download { fraction ->
                _uiState.value = _uiState.value.copy(
                    listening = _uiState.value.listening.copy(progress = fraction),
                )
            }.fold(
                onSuccess = { prepareBirds() },
                onFailure = { failure ->
                    setBirds(
                        phase = BirdPhase.NeedsModels,
                        error = messageFor(failure, strings, strings.downloadDidNotFinish),
                    )
                },
            )
        }
    }

    /**
     * Starts listening and keeps listening.
     *
     * Deliberately does not stop at the first species: several birds sing at once, and
     * the session collects every one it hears, remembering each species' best moment.
     * Nothing is saved yet — that happens on the results screen after STOP.
     */
    fun startListening() {
        if (listeningJob != null) return
        listeningJob = viewModelScope.launch {
            // Listen at once; the fix can take up to ~10 s and the bird won't wait. Until it
            // arrives the classifier has no location prior, which is "no opinion".
            birdClassifier.clearLocation()
            setBirds(
                phase = BirdPhase.Listening,
                heard = emptyList(),
                usingLocation = false,
                error = null,
            )
            _uiState.value = _uiState.value.copy(pendingLocation = null)
            // A child of the session: STOP cancels it too, and a find saved before the fix
            // simply has no location.
            launch {
                val coordinates = location() ?: return@launch
                // Place and time of year tell the model which species are plausible here.
                withContext(Dispatchers.Default) {
                    birdClassifier.setLocation(
                        coordinates.first,
                        coordinates.second,
                        java.time.LocalDate.now().dayOfYear,
                    )
                }
                setBirds(usingLocation = true)
                _uiState.value = _uiState.value.copy(pendingLocation = coordinates)
            }

            val capture = audio.newCapture(CaptureConfig(sampleRate = SAMPLE_RATE))
            try {
                listener.listen(capture.asFlow(), SAMPLE_RATE).collect { detections ->
                    remember(detections)
                }
            } catch (cancelled: CancellationException) {
                // Pressing STOP cancels this coroutine. That is the normal way a session
                // ends, not a fault — reporting it would put "StandaloneCoroutine was
                // cancelled" on screen every single time.
                throw cancelled
            } catch (failure: Exception) {
                setBirds(
                    phase = BirdPhase.Ready,
                    error = messageFor(failure, strings, strings.microphoneStopped),
                )
            }
        }
    }

    /** Keeps the best hearing of each species, so one bird is one entry however long it sings. */
    private fun remember(detections: List<BirdDetection>) {
        val heard = _uiState.value.listening.heard.associateBy { it.speciesIndex }.toMutableMap()
        detections.forEach { detection ->
            val existing = heard[detection.speciesIndex]
            if (existing == null || detection.probability > existing.probability) {
                heard[detection.speciesIndex] = detection
            }
        }
        _uiState.value = _uiState.value.copy(
            listening = _uiState.value.listening.copy(
                heard = heard.values.sortedByDescending { it.probability },
            ),
        )
    }

    /** Stops the microphone and shows everything the session heard. */
    fun stopListening() {
        listeningJob?.cancel()
        listeningJob = null
        val heard = _uiState.value.listening.heard
        setBirds(phase = BirdPhase.Ready)
        if (heard.isNotEmpty()) {
            val candidates = heard.map { it.toCandidate() }
            // Everything starts ticked: what it names is usually what was there, and
            // unticking is the exception.
            _uiState.value = _uiState.value.copy(selectedResults = candidates.indices.toSet())
            push(NatureScreen.BirdResults(candidates))
        }
    }

    fun toggleResult(index: Int) {
        val current = _uiState.value.selectedResults
        _uiState.value = _uiState.value.copy(
            selectedResults = if (index in current) current - index else current + index,
        )
    }

    /** Saves whatever is ticked on the results screen. */
    fun saveSelectedBirds() {
        val screen = _uiState.value.screen as? NatureScreen.BirdResults ?: return
        val selected = _uiState.value.selectedResults.sorted().mapNotNull { screen.candidates.getOrNull(it) }
        saveBirds(selected)
    }

    /**
     * Saves the species the user ticked — one sighting each, all sharing the moment the
     * session ended, because they were all heard in the same few minutes in the same
     * place. Each species' stock photo is fetched once, if it has one.
     */
    fun saveBirds(candidates: List<Candidate>) {
        if (candidates.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true)
            val coordinates = _uiState.value.pendingLocation
            // One lookup for the whole session: every species in it was heard in the
            // same place, at the same time.
            val place = coordinates?.let { placeNames.lookup(it.first, it.second) }
            val now = System.currentTimeMillis()
            var lastId = 0L
            candidates.forEach { candidate ->
                val photo = speciesPhotos.fetch(candidate.scientificName)
                lastId = database.observations().insert(
                    Observation(
                        kind = Kind.Bird,
                        scientificName = candidate.scientificName,
                        norwegianName = candidate.norwegianName,
                        commonName = candidate.commonName,
                        confidence = candidate.confidence,
                        observedAtMs = now,
                        latitude = coordinates?.first,
                        longitude = coordinates?.second,
                        placeName = place,
                        referencePhotoPath = photo,
                        birdNetId = candidate.birdNetId,
                    ),
                )
            }
            val saved = database.observations().byId(lastId)
            val summary = saved?.let { database.observations().speciesSummary(it.kind, it.speciesKey) }
            val current = _uiState.value
            _uiState.value = current.copy(
                busy = false,
                tab = NatureTab.Found,
                stacks = (current.stacks - NatureTab.Birds) +
                    (NatureTab.Found to listOfNotNull(saved?.let { NatureScreen.Detail(lastId) })),
                detail = if (saved != null && summary != null) DetailState(saved, summary) else null,
                listening = current.listening.copy(heard = emptyList()),
                selectedResults = emptySet(),
                pendingLocation = null,
            )
        }
    }

    private fun setBirds(
        phase: BirdPhase = _uiState.value.listening.phase,
        progress: Float = _uiState.value.listening.progress,
        heard: List<BirdDetection> = _uiState.value.listening.heard,
        usingLocation: Boolean = _uiState.value.listening.usingLocation,
        error: String? = _uiState.value.listening.error,
    ) {
        _uiState.value = _uiState.value.copy(
            listening = BirdState(phase, progress, heard, usingLocation, error),
        )
    }

    private var permissionPromptOpen = false
    private var askedForLocation = false

    /** True once per run of the tool, when location isn't granted yet. */
    suspend fun shouldAskForLocation(): Boolean {
        if (askedForLocation) return false
        askedForLocation = true
        return !locationGranted()
    }

    /** Call just before launching Light's permission prompt; see [onAppPause]. */
    fun permissionPromptOpening() {
        permissionPromptOpen = true
    }

    /**
     * The tool has left the screen.
     *
     * Two things have to happen here, and they are the same thing.
     *
     * The microphone stops. A listening session left running in the background is a
     * microphone and a neural network at ~45% of a core, in a pocket, on a phone whose
     * whole point is not doing that. Nothing in this tool runs when it is not on screen.
     *
     * And the tool goes back to FOUND. The process survives being left — LightOS keeps
     * it around — so without this, coming back lands wherever you happened to stop
     * reading, which is not where anyone means to arrive. Opening Nature means "show me
     * what I have found"; going to a camera or a half-scrolled species page is the tool
     * remembering something the user has already finished with.
     */
    override fun onAppPause() {
        listeningJob?.cancel()
        listeningJob = null
        // Light's permission prompt is its own activity, so it pauses the tool too. That is
        // not the user leaving: stay put, so the album reloads behind the prompt.
        if (permissionPromptOpen) {
            permissionPromptOpen = false
            return
        }
        val current = _uiState.value
        _uiState.value = current.copy(
            tab = LAUNCH_TAB,
            stacks = emptyMap(),
            visit = current.visit + 1,
            detail = null,
            listening = current.listening.copy(
                phase = if (current.listening.phase == BirdPhase.Listening) {
                    BirdPhase.Ready
                } else {
                    current.listening.phase
                },
                heard = emptyList(),
            ),
            selectedResults = emptySet(),
            pendingLocation = null,
            busy = false,
            error = null,
        )
    }

    override fun onCleared() {
        listeningJob?.cancel()
        birdClassifier.close()
        super.onCleared()
    }

    fun toggleShowPhotos() {
        viewModelScope.launch { preferences.setShowPhotos(!_uiState.value.showPhotos) }
    }

    fun setSortOrder(order: SortOrder) {
        viewModelScope.launch { preferences.setSortOrder(order) }
    }

    /** Settings → Use for. FOUND, where Settings lives, is never hidden, so no tab to leave. */
    fun setUseFor(useFor: UseFor) {
        viewModelScope.launch { preferences.setUseFor(useFor) }
    }

    /**
     * The key editor's submit. The key is checked with Pl@ntNet before it is kept: the editor
     * is replaced by the check's page, and a key Pl@ntNet refuses is never saved. If Pl@ntNet
     * cannot be reached the key is saved anyway; the first identification will tell.
     */
    fun savePlantNetKey(key: String) {
        val trimmed = key.trim()
        val current = _uiState.value
        val stack = current.stacks[current.tab].orEmpty().dropLast(1) + NatureScreen.KeyResult
        _uiState.value = current.copy(
            stacks = current.stacks + (current.tab to stack),
            keyCheck = KeyCheck.Checking,
            pendingKey = trimmed,
        )
        viewModelScope.launch {
            val result = if (trimmed.isEmpty()) KeyCheck.Rejected else plantIdentifier.checkKey(trimmed)
            if (result !is KeyCheck.Rejected) preferences.setPlantNetKey(trimmed)
            _uiState.value = _uiState.value.copy(keyCheck = result)
        }
    }

    /** A tap on the check's page: back to the editor after a refusal, otherwise onwards. */
    fun closeKeyCheck() {
        val current = _uiState.value
        when (current.keyCheck) {
            KeyCheck.Checking -> return
            KeyCheck.Rejected -> {
                val stack = current.stacks[current.tab].orEmpty().dropLast(1) + NatureScreen.PlantNetKey
                _uiState.value = current.copy(stacks = current.stacks + (current.tab to stack), keyCheck = null)
            }
            else -> {
                back()
                _uiState.value = _uiState.value.copy(keyCheck = null, pendingKey = null)
            }
        }
    }

    /** The key editor's own back: leaves without saving or checking anything. */
    fun cancelKeyEdit() {
        back()
        _uiState.value = _uiState.value.copy(pendingKey = null)
    }

    /** A pick on a [NatureScreen.Choose] page: set it and go back to Settings. */
    fun choose(apply: () -> Unit) {
        apply()
        back()
    }

    fun setLanguage(language: Language) {
        viewModelScope.launch { preferences.setLanguage(language) }
    }

    /**
     * A bottom-bar tap. Tapping the tab you are already in returns to its root, which is
     * the only way back out of a stack once the top bar's arrow is gone — and is what a
     * tab bar does everywhere else.
     */
    fun selectTab(tab: NatureTab) {
        val current = _uiState.value
        if (tab !in current.tabs) return
        _uiState.value = if (current.tab == tab) {
            current.copy(stacks = current.stacks - tab, error = null)
        } else {
            current.copy(tab = tab, error = null)
        }
    }

    /** Opens [screen] on top of the current tab. */
    fun push(screen: NatureScreen) {
        val current = _uiState.value
        val stack = current.stacks[current.tab].orEmpty() + screen
        _uiState.value = current.copy(
            stacks = current.stacks + (current.tab to stack),
            error = null,
        )
    }

    /** The top bar's back arrow: one step down the current tab's stack. */
    fun back() {
        val current = _uiState.value
        val stack = current.stacks[current.tab].orEmpty()
        if (stack.isEmpty()) return
        val leaving = stack.last()
        // Backing out of a result discards the photo that produced it. It was never
        // saved, and a capture nobody kept should not sit in the same directory as the
        // photos the collection draws.
        if (leaving is NatureScreen.Result) {
            leaving.mediaPath?.let { name ->
                viewModelScope.launch { withContext(Dispatchers.IO) { File(captures, name).delete() } }
            }
        }
        _uiState.value = current.copy(
            stacks = current.stacks + (current.tab to stack.dropLast(1)),
            // Leaving the species page drops what it loaded, so reopening it always
            // reads the table again rather than showing a count that has since changed.
            detail = if (leaving is NatureScreen.Detail) null else current.detail,
            pendingLocation = if (leaving is NatureScreen.Result) null else current.pendingLocation,
            error = null,
        )
    }

    /**
     * Opens one species' page. [observationId] is its first sighting — what the
     * collection lists — and everything else on the page is counted across all of them.
     */
    fun openSpecies(observationId: Long) {
        viewModelScope.launch {
            val observation = database.observations().byId(observationId) ?: return@launch
            val summary = database.observations()
                .speciesSummary(observation.kind, observation.speciesKey)
            val sightings = database.observations()
                .sightingsOf(observation.kind, observation.speciesKey)
            _uiState.value = _uiState.value.copy(
                detail = DetailState(observation, summary, sightings),
            )
            push(NatureScreen.Detail(observationId))
        }
    }

    /** Asks about one sighting rather than the whole species. */
    fun askDeleteSighting(id: Long) {
        val detail = _uiState.value.detail ?: return
        _uiState.value = _uiState.value.copy(detail = detail.copy(confirmingSightingId = id))
    }

    fun cancelDeleteSighting() {
        val detail = _uiState.value.detail ?: return
        _uiState.value = _uiState.value.copy(detail = detail.copy(confirmingSightingId = null))
    }

    /**
     * Deletes one sighting — for an identification that was simply wrong, where the
     * species itself still belongs. The species page reloads from what is left, and
     * closes itself if that was the last one.
     */
    fun confirmDeleteSighting() {
        val detail = _uiState.value.detail ?: return
        val id = detail.confirmingSightingId ?: return
        viewModelScope.launch {
            database.observations().deleteSighting(id)
            val remaining = database.observations()
                .sightingsOf(detail.observation.kind, detail.observation.speciesKey)
            if (remaining.isEmpty()) {
                back()
                return@launch
            }
            val first = remaining.last()
            val summary = database.observations()
                .speciesSummary(first.kind, first.speciesKey)
            _uiState.value = _uiState.value.copy(
                detail = DetailState(first, summary, remaining),
            )
        }
    }

    fun askDelete() {
        val detail = _uiState.value.detail ?: return
        _uiState.value = _uiState.value.copy(detail = detail.copy(confirmingDelete = true))
    }

    fun cancelDelete() {
        val detail = _uiState.value.detail ?: return
        _uiState.value = _uiState.value.copy(detail = detail.copy(confirmingDelete = false))
    }

    /**
     * Deletes the species outright — every sighting of it, not just the one this page
     * happens to be showing. That is what makes it disappear from the collection in one
     * action, and it is why the page asks first and says how many rows it will take.
     */
    fun confirmDelete() {
        val detail = _uiState.value.detail ?: return
        viewModelScope.launch {
            database.observations()
                .deleteSpecies(detail.observation.kind, detail.observation.speciesKey)
            back()
        }
    }

    /**
     * A photo has just been taken: keep it, ask Pl@ntNet what it is, and show what came
     * back. The location is read here, at the moment of the capture.
     */
    fun identifyPlantPhoto(jpeg: ByteArray) = identifyPlant(jpeg, fromAlbum = false)

    /**
     * PLANTS → ALBUM: the same as a fresh photo, except where it was taken: the photo's own
     * GPS tag if it has one, never where the phone is now (he may be at home looking at a
     * picture from a walk).
     */
    fun identifyAlbumPhoto(item: com.thelightphone.sdk.LightMedia.Item.Image) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, error = null)
            val bytes = media.readItem(item) { it.readBytes() }
            if (bytes == null) {
                _uiState.value = _uiState.value.copy(busy = false, error = strings.couldNotIdentifyPhoto)
                return@launch
            }
            identifyPlant(bytes, fromAlbum = true)
        }
    }

    private fun gpsTag(jpeg: ByteArray): Pair<Double, Double>? = runCatching {
        val latLong = FloatArray(2)
        if (android.media.ExifInterface(jpeg.inputStream()).getLatLong(latLong)) {
            latLong[0].toDouble() to latLong[1].toDouble()
        } else {
            null
        }
    }.getOrNull()

    private fun identifyPlant(jpeg: ByteArray, fromAlbum: Boolean) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true, error = null)
            val file = withContext(Dispatchers.IO) {
                captures.mkdirs()
                File(captures, "capture_${System.currentTimeMillis()}.jpg")
                    .apply { writeBytes(jpeg) }
            }
            val coordinates = if (fromAlbum) withContext(Dispatchers.IO) { gpsTag(jpeg) } else location()

            plantIdentifier.identify(file.path).fold(
                onSuccess = { candidates ->
                    _uiState.value = _uiState.value.copy(busy = false, pendingLocation = coordinates)
                    push(NatureScreen.Result(candidates, file.name))
                },
                onFailure = { failure ->
                    // Nothing was identified, so the photo is litter: an unsaved capture
                    // must not accumulate in files/captures where the collection's own
                    // photos live.
                    withContext(Dispatchers.IO) { file.delete() }
                    _uiState.value = _uiState.value.copy(
                        busy = false,
                        error = messageFor(failure, strings, strings.couldNotIdentifyPhoto),
                    )
                },
            )
        }
    }

    /** Saves a chosen candidate, then shows it under FOUND so the save is visible. */
    fun save(candidate: Candidate, mediaPath: String?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busy = true)
            // The Norwegian name is resolved now, for this one candidate — see
            // PlantIdentifier.enrich.
            val named = runCatching { plantIdentifier.enrich(candidate) }.getOrDefault(candidate)
            val coordinates = _uiState.value.pendingLocation
            val place = coordinates?.let { placeNames.lookup(it.first, it.second) }
            val observation = Observation(
                kind = named.kind,
                scientificName = named.scientificName,
                norwegianName = named.norwegianName,
                commonName = named.commonName,
                confidence = named.confidence,
                observedAtMs = System.currentTimeMillis(),
                latitude = coordinates?.first,
                longitude = coordinates?.second,
                placeName = place,
                capturedMediaPath = mediaPath,
                family = named.family,
                description = named.description,
                foundInNorway = named.foundInNorway,
            )
            val id = database.observations().insert(observation)
            // The capture tab is emptied on the way out, so coming back to PLANTS or BIRDS
            // starts a fresh capture rather than re-showing the result just saved. The
            // species list updates itself through the flow in init.
            val current = _uiState.value
            val captureTab = if (named.kind == Kind.Bird) NatureTab.Birds else NatureTab.Plants
            val saved = database.observations().byId(id)
            val summary = saved?.let {
                database.observations().speciesSummary(it.kind, it.speciesKey)
            }
            _uiState.value = current.copy(
                busy = false,
                tab = NatureTab.Found,
                stacks = (current.stacks - captureTab) +
                    (NatureTab.Found to listOf(NatureScreen.Detail(id))),
                detail = if (saved != null && summary != null) DetailState(saved, summary) else null,
                pendingLocation = null,
                error = null,
            )
        }
    }
}

/**
 * Norwegian collation, so æ, ø and å sort after z instead of alphabetically adjacent to
 * a, e and o — which is what a plain string comparison does and what would put "ørn"
 * between "opal" and "pil".
 */
private val NORWEGIAN: Collator = Collator.getInstance(Locale.forLanguageTag("nb-NO"))

private fun List<SpeciesEntry>.sortedBy(order: SortOrder, language: Language): List<SpeciesEntry> = when (order) {
    SortOrder.Alphabetical -> sortedWith { a, b -> NORWEGIAN.compare(a.displayName(language), b.displayName(language)) }
    SortOrder.Newest -> sortedByDescending { it.observedAtMs }
}

/** 48 kHz mono is what BirdNET was trained on; anything else would have to be resampled. */
private const val SAMPLE_RATE = 48_000

private fun BirdDetection.toCandidate(): Candidate = Candidate(
    kind = Kind.Bird,
    scientificName = scientificName,
    commonName = englishName,
    confidence = probability.toDouble(),
    norwegianName = norwegianName,
    birdNetId = speciesIndex,
)
