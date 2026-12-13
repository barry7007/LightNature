package com.thelightphone.nature

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import com.thelightphone.nature.data.SpeciesEntry
import com.thelightphone.nature.media.PhotoFiles
import com.thelightphone.nature.media.rememberThumbnail
import com.thelightphone.nature.prefs.UseFor
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.nature.text.NatureStrings
import com.thelightphone.sdk.ui.LightLazyScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

// The LP3's screen is 27 grid units wide. One unit of padding each side and one
// between the columns leaves two 12-unit columns.
private const val COLUMN_GAP_UNITS = 1f
private const val SIDE_PADDING_UNITS = 1f
private const val PHOTO_HEIGHT_UNITS = 8f
private const val NAME_HEIGHT_UNITS = 2f
private const val ROW_GAP_UNITS = 1f

/** Row height has to be uniform: the SDK's lazy list sizes its scrollbar from it. */
private const val ROW_UNITS_WITH_PHOTOS = PHOTO_HEIGHT_UNITS + NAME_HEIGHT_UNITS + ROW_GAP_UNITS
private const val ROW_UNITS_NAMES_ONLY = NAME_HEIGHT_UNITS + ROW_GAP_UNITS

/** Long side to decode to. The tile is ~12 units ≈ 480 px on this screen. */
private const val THUMBNAIL_PX = 480

/**
 * Everything found, in two columns: plants on the left, birds on the right, in the same
 * order as the buttons below them.
 *
 * The two columns share one scroll rather than scrolling separately, so the page reads
 * as one page — the *n*th plant always sits beside the *n*th bird. That is why the list
 * is built as rows of two cells rather than as two lists side by side, and why a column
 * that has run out draws an empty cell instead of pulling the next item up: the moment
 * one side slides past the other, the alignment that makes this readable is gone.
 *
 * One row per species, never one per sighting. How many times a species was found is on
 * its own page, where there is room to say it properly.
 *
 * With only one kingdom switched on (Settings → Use for) there is nothing to align, so the
 * same two columns simply read left to right, top to bottom: same tiles, half the scroll.
 */
@Composable
fun ColumnScope.FoundScreen(
    plants: List<SpeciesEntry>,
    birds: List<SpeciesEntry>,
    useFor: UseFor,
    showPhotos: Boolean,
    photos: PhotoFiles,
    onOpen: (Long) -> Unit,
) {
    val strings = LocalStrings.current
    // Each row is a pair of cells: (plant, bird) side by side, or with one kingdom the next
    // two of that kingdom. Built once here so the list below has one shape either way.
    val single: List<SpeciesEntry>? = when (useFor) {
        UseFor.Both -> null
        UseFor.Plants -> plants
        UseFor.Birds -> birds
    }
    val singleEmptyText = if (useFor == UseFor.Birds) strings.noBirdsYet else strings.noPlantsYet
    val rowCount = if (single != null) {
        ((single.size + 1) / 2).coerceAtLeast(1)
    } else {
        maxOf(plants.size, birds.size).coerceAtLeast(1)
    }

    LightLazyScrollView(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        uniformItemHeightGridUnits = if (showPhotos) ROW_UNITS_WITH_PHOTOS else ROW_UNITS_NAMES_ONLY,
    ) {
        items(rowCount) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SIDE_PADDING_UNITS.gridUnitsAsDp()),
                horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP_UNITS.gridUnitsAsDp()),
            ) {
                if (single != null) {
                    Cell(
                        entry = single.getOrNull(index * 2),
                        emptyText = if (index == 0 && single.isEmpty()) singleEmptyText else null,
                        showPhotos = showPhotos,
                        photos = photos,
                        onOpen = onOpen,
                    )
                    Cell(
                        entry = single.getOrNull(index * 2 + 1),
                        emptyText = null,
                        showPhotos = showPhotos,
                        photos = photos,
                        onOpen = onOpen,
                    )
                } else {
                    Cell(
                        entry = plants.getOrNull(index),
                        emptyText = if (index == 0 && plants.isEmpty()) strings.noPlantsYet else null,
                        showPhotos = showPhotos,
                        photos = photos,
                        onOpen = onOpen,
                    )
                    Cell(
                        entry = birds.getOrNull(index),
                        emptyText = if (index == 0 && birds.isEmpty()) strings.noBirdsYet else null,
                        showPhotos = showPhotos,
                        photos = photos,
                        onOpen = onOpen,
                    )
                }
            }
        }
    }
}

/**
 * One species, or nothing at all.
 *
 * A cell with no entry still occupies its half of the row. That blank is what keeps the
 * two columns level when one kingdom is ahead of the other — with 15 plants and 5 birds
 * there are ten of them, and they are doing their job.
 */
@Composable
private fun RowScope.Cell(
    entry: SpeciesEntry?,
    emptyText: String?,
    showPhotos: Boolean,
    photos: PhotoFiles,
    onOpen: (Long) -> Unit,
) {
    val strings = LocalStrings.current
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(bottom = ROW_GAP_UNITS.gridUnitsAsDp())
            .let { if (entry != null) it.lightClickable { onOpen(entry.id) } else it },
    ) {
        if (entry == null) {
            if (emptyText != null) {
                LightText(text = emptyText, variant = LightTextVariant.Detail, maxLines = 1)
            }
            return@Column
        }

        if (showPhotos) {
            val thumbnail = rememberThumbnail(photos.of(entry), THUMBNAIL_PX)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PHOTO_HEIGHT_UNITS.gridUnitsAsDp()),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail,
                        contentDescription = entry.displayName(strings.language).ifEmpty { strings.unknownSpecies },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // No picture, or not decoded yet: the space stays, because a tile that
                // appears and shoves its neighbours down is worse than a quiet gap.
            }
        }

        // One line, always. A name that wrapped would make its row taller than the row
        // beside it and the columns would stop lining up — the one thing this layout
        // exists to guarantee. Full names live on the detail page.
        LightText(
            text = entry.displayName(strings.language).ifEmpty { strings.unknownSpecies },
            variant = LightTextVariant.Detail,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(NAME_HEIGHT_UNITS.gridUnitsAsDp()),
        )
    }
}
