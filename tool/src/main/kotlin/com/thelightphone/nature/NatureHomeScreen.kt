package com.thelightphone.nature

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.thelightphone.nature.data.natureDatabase
import com.thelightphone.nature.birds.BirdClassifier
import com.thelightphone.nature.birds.BirdLabels
import com.thelightphone.nature.identify.PlantIdentifier
import com.thelightphone.nature.media.PhotoFiles
import com.thelightphone.nature.prefs.NaturePreferences
import com.thelightphone.nature.identify.KeyCheck
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.nature.text.NatureStrings
import com.thelightphone.nature.text.stringsFor
import com.thelightphone.sdk.acquireColourDisplay
import com.thelightphone.sdk.audio.DefaultLightAudio
import com.thelightphone.sdk.pauseColourDisplay
import com.thelightphone.sdk.releaseColourDisplay
import com.thelightphone.sdk.restoreGrayscaleIfLeftOff
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.rememberKeyboardOptions
import com.thelightphone.sdk.ui.LightTextInputEditor
import androidx.compose.foundation.text.input.rememberTextFieldState
import java.io.File
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

@InitialScreen
class NatureHomeScreen(private val sealedActivity: SealedLightActivity) :
    LightScreen<Unit, NatureViewModel>(sealedActivity) {

    override val viewModelClass: Class<NatureViewModel> get() = NatureViewModel::class.java

    /**
     * Colour, for as long as the tool is open.
     *
     * The LP3 is an ordinary colour screen; everything looks grey because LightOS runs
     * Android's accessibility monochromacy filter over the whole system. A photograph of
     * a magpie is worth little in grey, so the filter goes off while Nature is on screen
     * and back on the moment it is not — exactly what LightOS's own Camera and Album do.
     * Held for the whole tool rather than per page, because Nature navigates inside one
     * screen and its own interface is white on black either way.
     *
     * [restoreGrayscaleIfLeftOff] is the safety net for a process killed mid-photo: it
     * puts the filter back rather than leaving the whole phone in colour.
     */
    override fun willShow() {
        lightContext.restoreGrayscaleIfLeftOff()
        lightContext.acquireColourDisplay()
    }

    override fun willHide() = lightContext.releaseColourDisplay()

    override fun onAppPause() = lightContext.pauseColourDisplay()

    override fun createViewModel(): NatureViewModel {
        val database = lightContext.natureDatabase()
        return NatureViewModel(
            database = database,
            preferences = NaturePreferences(lightContext.dataStore),
            filesDir = lightContext.filesDir,
            plantIdentifier = PlantIdentifier(database.norwegianNames()),
            birdClassifier = BirdClassifier(BirdLabels.load(lightContext::readAsset)),
            audio = DefaultLightAudio(sealedActivity),
            // Light's location API (NatureLocation.kt). Without the permission, or with no
            // fresh fix, a find is saved with no location rather than not saved at all.
            location = ::lightLocation,
            media = lightContext.media,
        )
    }

    /** Where photos live on disk. Built once here because it needs the tool's files dir. */
    private val photoFiles by lazy { PhotoFiles(lightContext.filesDir) }

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val state by viewModel.uiState.collectAsState()
        val strings = stringsFor(state.language)

        // The first time PLANTS or BIRDS opens without location, ask Light once (per run of
        // the tool), so finds get a place. FOUND, where the tool opens, never asks.
        val locationLauncher = rememberPermissionRequestLauncher(FINE_LOCATION)
        LaunchedEffect(state.tab) {
            if (state.tab != NatureTab.Found && viewModel.shouldAskForLocation()) {
                viewModel.permissionPromptOpening()
                locationLauncher?.launch()
            }
        }

        LightTheme(colors = themeColors) {
            CompositionLocalProvider(LocalStrings provides strings) {
                // One photograph, full screen, is the only thing in the tool drawn outside the
                // chrome: see PhotoScreen for why, and for the way out it keeps.
                val photo = state.screen as? NatureScreen.Photo
                if (photo != null) {
                    PhotoScreen(
                        path = photo.path,
                        label = photo.label,
                        onClose = viewModel::back,
                    )
                    return@CompositionLocalProvider
                }
                if (state.screen is NatureScreen.PlantNetKey) {
                    // The SDK's editor is a whole screen with its own bar and keyboard.
                    val keyboardOptions = rememberKeyboardOptions()
                    val keyState = rememberTextFieldState(state.pendingKey ?: state.plantNetKey)
                    LightTextInputEditor(
                        title = strings.plantNetKeySetting,
                        state = keyState,
                        keyboardOptionsFlow = keyboardOptions,
                        onSubmit = { viewModel.savePlantNetKey(it.toString()) },
                        onBack = viewModel::cancelKeyEdit,
                        singleLine = true,
                        autoCapitalize = false,
                        modifier = Modifier.background(LightThemeTokens.colors.background),
                    )
                    return@CompositionLocalProvider
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LightThemeTokens.colors.background),
                ) {

                    // One chrome for every screen: same top bar shape, same three buttons in
                    // the same order, always. Only what sits between them changes.
                    NatureChrome(
                        state = state,
                        onBack = viewModel::back,
                        onSelectTab = viewModel::selectTab,
                        topLeft = if (state.screen is NatureScreen.FoundList) {
                            // One icon in both states, deliberately. A button that swaps
                            // its own symbol reads as two different buttons; this one is
                            // always "the list control", and the list below it shows which
                            // way it is set.
                            LightBarButton.LightIcon(
                                icon = LightIcons.LIST,
                                onClick = viewModel::toggleShowPhotos,
                                contentDescription = if (state.showPhotos) strings.hidePhotos else strings.showPhotos,
                            )
                        } else {
                            null
                        },
                        topRight = when {
                            // The gear belongs to FOUND, and only at its root — a sub-screen
                            // needs that slot for its own business, and settings are always
                            // one tap away again.
                            state.screen is NatureScreen.FoundList ->
                                LightBarButton.LightIcon(
                                    icon = LightIcons.SETTINGS,
                                    onClick = { viewModel.push(NatureScreen.Settings) },
                                    contentDescription = strings.settings,
                                )

                            // Delete lives on the species page and nowhere else. A long-press
                            // in the collection could not work: a row there holds a plant and
                            // a bird, so there would be no single thing to delete.
                            // Saving what a listening session heard: the only screen with a
                            // confirm action, and it goes where every other page's right-hand
                            // action goes.
                            state.screen is NatureScreen.BirdResults ->
                                LightBarButton.LightIcon(
                                    icon = LightIcons.ACCEPT,
                                    onClick = viewModel::saveSelectedBirds,
                                    contentDescription = strings.saveTicked,
                                    enabled = state.selectedResults.isNotEmpty() && !state.busy,
                                )

                            state.screen is NatureScreen.Detail &&
                                state.detail?.confirmingDelete == false &&
                                state.detail?.confirmingSightingId == null ->
                                LightBarButton.LightIcon(
                                    icon = LightIcons.TRASH,
                                    onClick = viewModel::askDelete,
                                    contentDescription = strings.deleteSpecies,
                                )

                            else -> null
                        },
                    ) {
                        when (val screen = state.screen) {
                            // Each capture screen owns its sensor and hands a file to the
                            // matching Identifier; both land on Result, which is written once.
                            // No key yet: say what it is and where to get one, and make the
                            // notice itself the way into the editor. No camera until then.
                            NatureScreen.PlantCapture -> if (state.plantNetKey.isBlank()) {
                                PlantNetKeyNotice(onEnterKey = { viewModel.push(NatureScreen.PlantNetKey) })
                            } else PlantCaptureScreen(
                                busy = state.busy,
                                error = state.error,
                                onCaptured = viewModel::identifyPlantPhoto,
                                onRetry = viewModel::clearError,
                                onClose = { viewModel.selectTab(NatureTab.Found) },
                                onOpenAlbum = { viewModel.push(NatureScreen.AlbumPick) },
                                onPermissionPrompt = viewModel::permissionPromptOpening,
                            )

                            NatureScreen.AlbumPick -> AlbumPickScreen(
                                media = viewModel.media,
                                busy = state.busy,
                                error = state.error,
                                onPick = viewModel::identifyAlbumPhoto,
                                onRetry = viewModel::clearError,
                                onPermissionPrompt = viewModel::permissionPromptOpening,
                            )

                            NatureScreen.BirdRecorder -> {
                                // Asks once per visit whether the models are there; it never
                                // interrupts a session in progress.
                                LaunchedEffect(Unit) { viewModel.prepareBirds() }
                                BirdScreen(
                                    state = state.listening,
                                    onDownloadModels = viewModel::downloadBirdModels,
                                    onStart = viewModel::startListening,
                                    onStop = viewModel::stopListening,
                                    onPermissionPrompt = viewModel::permissionPromptOpening,
                                )
                            }

                            is NatureScreen.BirdResults -> BirdResultsScreen(
                                candidates = screen.candidates,
                                selected = state.selectedResults,
                                busy = state.busy,
                                onToggle = viewModel::toggleResult,
                            )

                            // Keyed on the visit so the list starts at the top each time the
                            // tool is opened, rather than where it was left days ago.
                            NatureScreen.FoundList -> key(state.visit) {
                                FoundScreen(
                                    plants = state.plants,
                                    birds = state.birds,
                                    useFor = state.useFor,
                                    showPhotos = state.showPhotos,
                                    photos = photoFiles,
                                    onOpen = viewModel::openSpecies,
                                )
                            }

                            is NatureScreen.Result -> ResultScreen(
                                candidates = screen.candidates,
                                photo = screen.mediaPath?.let { File(File(lightContext.filesDir, "captures"), it) },
                                busy = state.busy,
                                onChoose = { candidate -> viewModel.save(candidate, screen.mediaPath) },
                            )

                            is NatureScreen.Detail -> {
                                val detail = state.detail
                                if (detail == null) {
                                    // Only while the row is being read back, or if it has
                                    // been deleted from under this screen.
                                    Placeholder("")
                                } else {
                                    DetailScreen(
                                        detail = detail,
                                        photos = photoFiles,
                                        onOpenPhoto = { file ->
                                            viewModel.push(
                                                NatureScreen.Photo(
                                                    path = file.path,
                                                    label = detail.observation.displayName(strings),
                                                ),
                                            )
                                        },
                                        onAskDelete = viewModel::askDelete,
                                        onCancelDelete = viewModel::cancelDelete,
                                        onConfirmDelete = viewModel::confirmDelete,
                                        onAskDeleteSighting = viewModel::askDeleteSighting,
                                        onCancelDeleteSighting = viewModel::cancelDeleteSighting,
                                        onConfirmDeleteSighting = viewModel::confirmDeleteSighting,
                                    )
                                }
                            }

                            NatureScreen.Settings -> SettingsScreen(
                                showPhotos = state.showPhotos,
                                sortOrder = state.sortOrder,
                                language = state.language,
                                useFor = state.useFor,
                                plantNetKey = state.plantNetKey,
                                onToggleShowPhotos = viewModel::toggleShowPhotos,
                                onOpenChoice = { viewModel.push(NatureScreen.Choose(it)) },
                                onEditPlantNetKey = { viewModel.push(NatureScreen.PlantNetKey) },
                            )

                            is NatureScreen.Choose -> ChoiceScreen(
                                choiceOptions(
                                    setting = screen.setting,
                                    useFor = state.useFor,
                                    sortOrder = state.sortOrder,
                                    language = state.language,
                                    strings = strings,
                                    onSetUseFor = { viewModel.choose { viewModel.setUseFor(it) } },
                                    onSetSortOrder = { viewModel.choose { viewModel.setSortOrder(it) } },
                                    onSetLanguage = { viewModel.choose { viewModel.setLanguage(it) } },
                                ),
                            )

                            // What Pl@ntNet said about the key just entered. The whole page
                            // is the button: on to where you were, or back to the editor.
                            NatureScreen.KeyResult -> KeyResultScreen(
                                text = when (val check = state.keyCheck) {
                                    is KeyCheck.Works -> strings.keyWorks(check.dailyIdentifications)
                                    KeyCheck.Rejected -> strings.keyRefused
                                    KeyCheck.Unreachable -> strings.keyUnchecked
                                    KeyCheck.Checking, null -> strings.keyChecking
                                },
                                onTap = viewModel::closeKeyCheck,
                            )

                            // Drawn above, outside the chrome.
                            is NatureScreen.Photo, NatureScreen.PlantNetKey -> Unit
                        }
                    }
                }
            }
        }
    }
}

/**
 * Top bar, screen, bottom bar — the frame every screen is drawn inside.
 *
 * The LP3 gives third-party tools no system back button, so both bars are load-bearing.
 * The rule is: **the bottom bar never changes**. Its three buttons are the three
 * destinations, in the same places, on every screen, so there is always a way out of
 * anywhere and it is always in the same spot. Anything screen-specific — back, a gear, a
 * toggle — goes in the top bar, which is what [LightTopBar] is for.
 */
@Composable
private fun NatureChrome(
    state: NatureUiState,
    onBack: () -> Unit,
    onSelectTab: (NatureTab) -> Unit,
    topRight: LightBarButton? = null,
    /** Top-left when there is nothing to go back to — the back arrow wins the slot. */
    topLeft: LightBarButton? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val strings = LocalStrings.current

    Column(modifier = Modifier.fillMaxSize()) {
        LightTopBar(
            leftButton = if (state.canGoBack) {
                LightBarButton.LightIcon(
                    icon = LightIcons.BACK,
                    onClick = onBack,
                    contentDescription = strings.back,
                )
            } else {
                topLeft
            },
            center = LightTopBarCenter.Text(titleOf(state.screen, strings)),
            rightButton = topRight,
            modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
        )

        Column(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)

        LightBottomBar(
            items = state.tabs.map { tab ->
                LightBarButton.Text(text = labelOf(tab, strings), onClick = { onSelectTab(tab) })
            },
        )
    }
}

/** A screen that isn't built yet, drawn inside the real chrome. */
@Composable
private fun ColumnScope.Placeholder(body: String) {
    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(start = 1f.gridUnitsAsDp()),
    ) {
        LightText(text = body, variant = LightTextVariant.Copy)
    }
}

/**
 * The words in the top bar and on the three buttons.
 *
 * They live here rather than on [NatureScreen] and [NatureTab] because those are
 * navigation, not language: the day a screen is renamed in one language it must not be
 * possible to forget the other, and a `when` over a sealed type is what the compiler
 * checks for you.
 */
private fun titleOf(screen: NatureScreen, strings: NatureStrings): String = when (screen) {
    NatureScreen.PlantCapture -> strings.titlePlants
    NatureScreen.BirdRecorder -> strings.titleBirds
    NatureScreen.FoundList -> strings.titleFound
    is NatureScreen.Result -> strings.titleResult
    is NatureScreen.Detail -> strings.titleSpecies
    is NatureScreen.BirdResults -> strings.titleHeard
    NatureScreen.Settings -> strings.titleSettings
    NatureScreen.AlbumPick -> strings.titleAlbum
    NatureScreen.PlantNetKey, NatureScreen.KeyResult -> strings.plantNetKeySetting
    is NatureScreen.Choose -> choiceTitle(screen.setting, strings)
    // Never asked for: the photo screen wears no top bar.
    is NatureScreen.Photo -> screen.label
}

private fun labelOf(tab: NatureTab, strings: NatureStrings): String = when (tab) {
    NatureTab.Plants -> strings.tabPlants
    NatureTab.Birds -> strings.tabBirds
    NatureTab.Found -> strings.tabFound
}
