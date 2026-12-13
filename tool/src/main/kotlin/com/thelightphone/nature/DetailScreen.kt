package com.thelightphone.nature

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.thelightphone.nature.data.Kind
import com.thelightphone.nature.data.Observation
import com.thelightphone.nature.media.PhotoFiles
import com.thelightphone.nature.media.rememberThumbnail
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.nature.text.NatureStrings
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * How much of the page the picture may take.
 *
 * It is a ceiling rather than a fixed frame: the photo is drawn whole, so a landscape shot
 * comes out wide and short and a portrait one tall and narrow, and this is the tallest
 * either is allowed to be. Deliberately larger than the band it replaced — that one was
 * 11 units of *cropped* photo, which on a portrait capture meant a stripe across the
 * middle of the plant with its top and bottom thrown away.
 */
private const val PHOTO_HEIGHT_UNITS = 15f
private const val PHOTO_PX = 900

/**
 * One species: its picture, its names, when and where it was found, and what the source
 * tool knew about it. The shape follows Botany's and Fugl's own detail pages, because
 * those are the pages this tool replaces and there was nothing wrong with them — what
 * changed is that one screen now serves both kingdoms, branching only where the two
 * genuinely differ.
 */
@Composable
fun ColumnScope.DetailScreen(
    detail: DetailState,
    photos: PhotoFiles,
    onOpenPhoto: (File) -> Unit,
    onAskDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onAskDeleteSighting: (Long) -> Unit,
    onCancelDeleteSighting: () -> Unit,
    onConfirmDeleteSighting: () -> Unit,
) {
    val strings = LocalStrings.current

    if (detail.confirmingDelete) {
        ConfirmDelete(detail, onCancelDelete, onConfirmDelete)
        return
    }
    detail.confirmingSightingId?.let { id ->
        ConfirmDeleteSighting(
            sighting = detail.sightings.firstOrNull { it.id == id },
            name = detail.observation.displayName(strings),
            onCancel = onCancelDeleteSighting,
            onConfirm = onConfirmDeleteSighting,
        )
        return
    }

    val observation = detail.observation
    val file = photos.of(observation)
    val photo = rememberThumbnail(file, PHOTO_PX)

    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PHOTO_HEIGHT_UNITS.gridUnitsAsDp())
                // Tapping the picture opens it full screen, where it can be zoomed. Only
                // when there is a picture: a tap on an empty frame that appears to do
                // nothing is worse than a frame that is plainly not a button.
                .let { box ->
                    if (photo != null && file != null) box.lightClickable { onOpenPhoto(file) } else box
                },
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) {
                Image(
                    bitmap = photo,
                    contentDescription = observation.displayName(strings),
                    // Fit, not Crop: the species page is where you look at the thing you
                    // found, and a photo with its edges cut off is a photo of something
                    // else. The tiles in the collection stay cropped — they are a grid,
                    // and a grid of ragged rectangles stops being one.
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Wikimedia photos are freely licensed on condition that their source is named.
        if (photo != null && file?.name?.startsWith("wiki-") == true) {
            LightText(text = strings.photoFromWikimedia, variant = LightTextVariant.Detail, lighten = true)
        }

        LightText(
            text = observation.displayName(strings),
            variant = LightTextVariant.Subtitle,
            modifier = Modifier.padding(top = 0.6f.gridUnitsAsDp()),
        )
        // Each of the three names appears once. A plant saved under its English name has
        // that name as its headline, so repeating it below would read as a bug rather
        // than as a second name.
        observation.secondaryNames(strings).forEach { name ->
            LightText(text = name, variant = LightTextVariant.Detail, lighten = true)
        }

        LightText(
            text = foundLine(detail, strings),
            variant = LightTextVariant.Detail,
            lighten = true,
            modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
        )
        observation.placeLine()?.let {
            LightText(text = it, variant = LightTextVariant.Detail, lighten = true)
        }
        observation.confidence?.let { confidence ->
            // Fugl's own number, kept because a bird identified by ear at 55% and one at
            // 95% are not the same claim. Plants imported from Botany have none at all,
            // and an invented 100% would be a lie.
            LightText(
                text = strings.certainty((confidence * 100).toInt()),
                variant = LightTextVariant.Detail,
                lighten = true,
            )
        }

        Divider()

        when (observation.kind) {
            Kind.Plant -> {
                observation.family?.takeIf { it.isNotBlank() }?.let {
                    LabelledLine(strings.family, it)
                }
                observation.foundInNorway?.let {
                    LabelledLine(strings.growsInNorway, it.yesNo(strings))
                }
                observation.isPoisonous?.let {
                    LabelledLine(strings.poisonous, it.yesNo(strings))
                }
                observation.description?.takeIf { it.isNotBlank() }?.let { description ->
                    SectionLabel(strings.about)
                    LightText(text = description, variant = LightTextVariant.Copy, lighten = true)
                }
            }

            Kind.Bird -> {
                observation.birdNetId?.let {
                    LabelledLine(strings.birdNetId, it.toString())
                }
            }
        }

        // The log underneath the species. One line each, newest first, so a species seen
        // nine times can be read as nine occasions rather than a single number — and so
        // one wrong identification can be removed without taking the species with it.
        if (detail.sightings.size > 1) {
            SectionLabel(strings.eachTime)
            detail.sightings.forEach { sighting ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .lightClickable { onAskDeleteSighting(sighting.id) }
                        .padding(vertical = 0.25f.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LightText(
                        text = sighting.observedAtMs.asDate(strings),
                        variant = LightTextVariant.Detail,
                    )
                    LightText(
                        text = sighting.placeLine() ?: "",
                        variant = LightTextVariant.Detail,
                        lighten = true,
                    )
                }
            }
        }

        // Breathing room so the last line is not jammed against the bottom bar.
        Box(modifier = Modifier.height(2f.gridUnitsAsDp()))
    }
}

/**
 * The one destructive thing in the tool, so it says plainly what it is about to take.
 *
 * Delete means the whole species, every sighting of it — that is what makes it leave the
 * collection in one action. The count is in the question because "delete Kråke" and
 * "delete nine records of Kråke" feel like different decisions.
 */
@Composable
private fun ColumnScope.ConfirmDelete(
    detail: DetailState,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val strings = LocalStrings.current
    val name = detail.observation.displayName(strings)
    val sightings = detail.summary.sightings
    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        LightText(
            text = strings.deleteSpeciesQuestion(name, sightings),
            variant = LightTextVariant.Copy,
            modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
        )
        LightText(
            text = strings.cannotBeUndone,
            variant = LightTextVariant.Detail,
            lighten = true,
            modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2f.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.spacedBy(3f.gridUnitsAsDp()),
        ) {
            LightText(
                text = strings.cancelButton,
                variant = LightTextVariant.Button,
                modifier = Modifier.lightClickable(onClick = onCancel),
            )
            LightText(
                text = strings.deleteButton,
                variant = LightTextVariant.Button,
                modifier = Modifier.lightClickable(onClick = onConfirm),
            )
        }
    }
}

/**
 * Removing one occasion rather than the species — the wrong call in an otherwise right
 * list. Says which one, since the only thing distinguishing them is when and where.
 */
@Composable
private fun ColumnScope.ConfirmDeleteSighting(
    sighting: Observation?,
    name: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val strings = LocalStrings.current
    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        LightText(
            text = strings.deleteSightingQuestion(
                name = name,
                date = sighting?.observedAtMs?.asDate(strings) ?: strings.thisDay,
                place = sighting?.placeLine(),
            ),
            variant = LightTextVariant.Copy,
            modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
        )
        LightText(
            text = strings.otherSightingsStay,
            variant = LightTextVariant.Detail,
            lighten = true,
            modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2f.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.spacedBy(3f.gridUnitsAsDp()),
        ) {
            LightText(
                text = strings.cancelButton,
                variant = LightTextVariant.Button,
                modifier = Modifier.lightClickable(onClick = onCancel),
            )
            LightText(
                text = strings.deleteButton,
                variant = LightTextVariant.Button,
                modifier = Modifier.lightClickable(onClick = onConfirm),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    LightText(
        text = text.uppercase(),
        variant = LightTextVariant.Fine,
        modifier = Modifier.padding(top = 1f.gridUnitsAsDp(), bottom = 0.2f.gridUnitsAsDp()),
    )
}

@Composable
private fun LabelledLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 0.2f.gridUnitsAsDp()),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        LightText(text = label, variant = LightTextVariant.Detail)
        LightText(text = value, variant = LightTextVariant.Detail, lighten = true)
    }
}

@Composable
private fun Divider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1f.gridUnitsAsDp())
            .height(1.dp)
            .background(LightThemeTokens.colors.content.copy(alpha = 0.14f)),
    )
}

private fun Boolean.yesNo(strings: NatureStrings): String = if (this) strings.yes else strings.no

/**
 * Norwegian, then English, then Latin — same order as the collection, and the same order
 * whichever language the interface is in. A species' name is not interface text: the
 * Norwegian name is the one Artsdatabanken gave it and the one stored on the row, and
 * hiding it because the buttons say SETTINGS rather than INNSTILLINGER would lose
 * information rather than translate it. Every name it has is on the page regardless.
 */
internal fun Observation.displayName(strings: NatureStrings): String =
    norwegianName ?: commonName ?: scientificName ?: strings.unknownSpecies

/** The names not already used as the headline, in the same order, without repeats. */
private fun Observation.secondaryNames(strings: NatureStrings): List<String> =
    listOfNotNull(norwegianName, commonName, scientificName)
        .filter { !it.equals(displayName(strings), ignoreCase = true) }
        .distinct()

private fun foundLine(detail: DetailState, strings: NatureStrings): String {
    val first = detail.summary.firstSeenMs.asDate(strings)
    if (detail.summary.sightings <= 1) return strings.found(first)
    val last = detail.summary.lastSeenMs.asDate(strings)
    // A morning's worth of gulls all carry the same date, and "14 Aug to 14 Aug" reads
    // like a bug rather than like one morning.
    return if (first == last) {
        strings.foundTimesOn(detail.summary.sightings, first)
    } else {
        strings.foundTimesBetween(detail.summary.sightings, first, last)
    }
}

/**
 * Where it was found: the place name when one was resolved, and the coordinates only when
 * it was not. Both are stored; showing "Majorstuen, Oslo" *and* six decimal places would be
 * saying the same thing twice, and the name is the half a person reads.
 *
 * Null for everything imported from Botany, which recorded no location at all.
 */
private fun Observation.placeLine(): String? {
    placeName?.takeIf { it.isNotBlank() }?.let { return it }
    val lat = latitude ?: return null
    val lon = longitude ?: return null
    return "%.4f, %.4f".format(lat, lon)
}

/**
 * "18 Sep 2026" in English, "18. sep. 2026" in Norwegian — the pattern and the locale
 * both come from the language. Built per call rather than held in a constant because the
 * language can change while the tool is open.
 */
private fun Long.asDate(strings: NatureStrings): String =
    Instant.ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(strings.datePattern, strings.language.locale))
