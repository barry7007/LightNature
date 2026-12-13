package com.thelightphone.nature

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.thelightphone.nature.identify.Candidate
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.nature.text.speciesName
import com.thelightphone.sdk.checkPermission
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.getOrNull
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

private const val MICROPHONE = "android.permission.RECORD_AUDIO"

/**
 * The BIRDS tab: listen, and see what turns up.
 *
 * Nothing starts by itself. Opening the tab arms the microphone but does not switch it
 * on — a tool that begins recording because a button was tapped by accident is not one
 * you want in your pocket.
 *
 * While it listens it keeps listening: species appear in the list as they are recognised
 * and stay there, each showing its best moment so far. Stopping is what produces the
 * results to save.
 */
@Composable
fun ColumnScope.BirdScreen(
    state: BirdState,
    onDownloadModels: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onPermissionPrompt: () -> Unit,
) {
    val strings = LocalStrings.current
    val launcher = rememberPermissionRequestLauncher(MICROPHONE)
    var micGranted by remember { mutableStateOf<Boolean?>(null) }
    var recheck by remember { mutableStateOf(0) }
    var awaitingPrompt by remember { mutableStateOf(false) }

    LaunchedEffect(state.phase, recheck) {
        micGranted = checkPermission(MICROPHONE).getOrNull()?.permissionResult ==
            LightServiceMethod.GetPermission.Result.Granted
    }
    // Light's prompt is its own activity: look again once BIRDS is back on top.
    LifecycleResumeEffect(Unit) {
        if (awaitingPrompt) {
            awaitingPrompt = false
            recheck++
        }
        onPauseOrDispose { }
    }

    when (state.phase) {
        BirdPhase.NeedsModels -> Centered {
            LightText(
                text = state.error ?: strings.modelsIntro,
                variant = LightTextVariant.Copy,
                align = TextAlign.Center,
            )
            Action(strings.download, onDownloadModels)
        }

        BirdPhase.Downloading -> Centered {
            LightText(
                text = strings.downloading((state.progress * 100).toInt()),
                variant = LightTextVariant.Copy,
                align = TextAlign.Center,
            )
        }

        BirdPhase.Ready -> Centered {
            if (micGranted == false) {
                LightText(
                    text = strings.microphoneNeeded,
                    variant = LightTextVariant.Copy,
                    align = TextAlign.Center,
                )
                Action(strings.allow) {
                    awaitingPrompt = true
                    onPermissionPrompt()
                    launcher?.launch()
                }
            } else {
                state.error?.let {
                    LightText(text = it, variant = LightTextVariant.Detail, align = TextAlign.Center)
                }
                LightIcon(icon = LightIcons.MICROPHONE, size = 4f, contentDescription = null)
                Action(strings.listen, onStart)
            }
        }

        BirdPhase.Listening -> Listening(state, onStop)
    }
}

@Composable
private fun ColumnScope.Listening(state: BirdState, onStop: () -> Unit) {
    val strings = LocalStrings.current
    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 1f.gridUnitsAsDp(), vertical = 0.5f.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightText(
                // Says plainly whether the place-and-season prior is in play, because it
                // changes the answers and its absence is invisible otherwise.
                text = if (state.usingLocation) strings.listening else strings.listeningNoLocation,
                variant = LightTextVariant.Detail,
            )
            LightText(
                text = strings.stop,
                variant = LightTextVariant.Button,
                modifier = Modifier.lightClickable(onClick = onStop),
            )
        }

        LightScrollView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 1f.gridUnitsAsDp()),
        ) {
            if (state.heard.isEmpty()) {
                LightText(
                    text = strings.nothingHeardYet,
                    variant = LightTextVariant.Detail,
                    lighten = true,
                )
            }
            state.heard.forEach { detection ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 0.3f.gridUnitsAsDp())) {
                    LightText(
                        text = speciesName(strings.language, detection.norwegianName, detection.englishName, detection.scientificName).orEmpty(),
                        variant = LightTextVariant.Copy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LightText(
                        text = strings.percent((detection.probability * 100).toInt()),
                        variant = LightTextVariant.Detail,
                        lighten = true,
                    )
                }
            }
        }
    }
}

/**
 * What a listening session heard, ready to keep.
 *
 * Everything is ticked to begin with — the common case is that the birds it names are
 * the birds that were there — and anything doubtful can be unticked before saving.
 */
@Composable
fun ColumnScope.BirdResultsScreen(
    candidates: List<Candidate>,
    selected: Set<Int>,
    busy: Boolean,
    onToggle: (Int) -> Unit,
) {
    val strings = LocalStrings.current
    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        if (busy) {
            LightText(text = strings.saving, variant = LightTextVariant.Copy)
            return@LightScrollView
        }
        LightText(
            text = strings.heardSpecies(candidates.size),
            variant = LightTextVariant.Fine,
            modifier = Modifier.padding(bottom = 0.4f.gridUnitsAsDp()),
        )
        candidates.forEachIndexed { index, candidate ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightClickable { onToggle(index) }
                    .padding(vertical = 0.4f.gridUnitsAsDp()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LightIcon(
                    icon = if (index in selected) LightIcons.SELECT_ON else LightIcons.SELECT_OFF,
                    size = 2f,
                    contentDescription = null,
                )
                Column(modifier = Modifier.padding(start = 1f.gridUnitsAsDp())) {
                    LightText(
                        text = speciesName(strings.language, candidate.norwegianName, candidate.commonName, candidate.scientificName).orEmpty(),
                        variant = LightTextVariant.Copy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LightText(
                        text = "${candidate.scientificName} · ${strings.percent((candidate.confidence * 100).toInt())}",
                        variant = LightTextVariant.Detail,
                        lighten = true,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Centered(content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 2f.gridUnitsAsDp()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1f.gridUnitsAsDp()),
            content = content,
        )
    }
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    LightText(
        text = label,
        variant = LightTextVariant.Button,
        modifier = Modifier.lightClickable(onClick = onClick).padding(top = 1f.gridUnitsAsDp()),
    )
}
