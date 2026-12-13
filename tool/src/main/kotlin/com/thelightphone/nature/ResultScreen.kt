package com.thelightphone.nature

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import com.thelightphone.nature.identify.Candidate
import com.thelightphone.nature.media.rememberThumbnail
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.io.File

private const val PHOTO_HEIGHT_UNITS = 9f
private const val PHOTO_PX = 480

/**
 * What Pl@ntNet made of the photo: its best guesses, most confident first, with the
 * photo above them so the two can be compared.
 *
 * Tapping a name saves it — there is no separate SAVE step, because choosing which plant
 * this is *is* the decision. Backing out saves nothing and throws the photo away.
 *
 * Several candidates rather than one: a leaf photographed from above is often genuinely
 * ambiguous, and Botany's single answer had no way to say so.
 */
@Composable
fun ColumnScope.ResultScreen(
    candidates: List<Candidate>,
    photo: File?,
    busy: Boolean,
    onChoose: (Candidate) -> Unit,
) {
    val strings = LocalStrings.current
    val bitmap = rememberThumbnail(photo, PHOTO_PX)

    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(PHOTO_HEIGHT_UNITS.gridUnitsAsDp()),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = strings.photoJustTaken,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (busy) {
            LightText(
                text = strings.saving,
                variant = LightTextVariant.Copy,
                modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
            )
            return@LightScrollView
        }

        LightText(
            text = if (candidates.size > 1) strings.whichOneIsIt else strings.bestMatch,
            variant = LightTextVariant.Fine,
            modifier = Modifier.padding(top = 0.8f.gridUnitsAsDp(), bottom = 0.4f.gridUnitsAsDp()),
        )

        candidates.forEach { candidate ->
            CandidateRow(candidate, onChoose)
        }
    }
}

@Composable
private fun CandidateRow(candidate: Candidate, onChoose: (Candidate) -> Unit) {
    val strings = LocalStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lightClickable { onChoose(candidate) }
            .padding(vertical = 0.5f.gridUnitsAsDp()),
    ) {
        // The Norwegian name is not known yet — it is looked up for the one candidate
        // that gets saved — so this list leads with the names Pl@ntNet supplied.
        LightText(
            text = candidate.commonName ?: candidate.scientificName,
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
