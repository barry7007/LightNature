package com.thelightphone.nature

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.thelightphone.nature.media.rememberThumbnail
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightThemeTokens
import java.io.File

/** Decoded larger than the screen, so there is something left to see when zoomed in. */
private const val VIEWER_PX = 1600

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 6f

/** What a double-tap zooms to: close enough to be worth it, far enough to keep your place. */
private const val DOUBLE_TAP_SCALE = 2.5f

/**
 * One photograph, filling the screen, zoomable.
 *
 * This is the only screen in the tool that does not wear the three-button bar, and the
 * reason is the picture: the species page already shows it cropped into the layout, and
 * the whole point of coming here is the pixels the layout had no room for. What it keeps
 * is the rule the bar exists to enforce — there is a way out, it is at the bottom, and it
 * is one tap — which is also exactly the shape of the SDK's own [
 * com.thelightphone.sdk.ui.LightFullscreenModal].
 *
 * The photo is drawn whole rather than cropped: nothing here is cut off. Zoom is a pinch,
 * or a double-tap for the same thing with one finger, and while zoomed in a drag moves
 * around inside the picture and cannot push it off the screen.
 */
@Composable
fun PhotoScreen(path: String, label: String, onClose: () -> Unit) {
    val strings = LocalStrings.current
    val image = rememberThumbnail(remember(path) { File(path) }, VIEWER_PX)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightThemeTokens.colors.background),
    ) {
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) ZoomableImage(image, label)
        }

        LightBottomBar(
            items = listOf(
                LightBarButton.LightIcon(
                    icon = LightIcons.CLOSE,
                    onClick = onClose,
                    contentDescription = strings.closePhoto,
                ),
            ),
        )
    }
}

/**
 * The picture, and the two gestures that move it.
 *
 * The gestures sit on the container and the transform on the image inside it, never both
 * on the same node: a node that scales its own hit-testing reports pan in its own moving
 * coordinates, and the drag drifts as you use it.
 */
@Composable
private fun ZoomableImage(image: ImageBitmap, label: String) {
    var scale by remember(image) { mutableStateOf(MIN_SCALE) }
    var offset by remember(image) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    /**
     * How far the picture may be pushed before its own edge would come inside the screen.
     * Measured against where the picture actually is — a portrait photo letterboxed into
     * a landscape space has nothing to pan sideways until it is zoomed past the gap.
     */
    fun limit(atScale: Float): Offset {
        if (box.width == 0 || box.height == 0) return Offset.Zero
        val boxWidth = box.width.toFloat()
        val boxHeight = box.height.toFloat()
        val aspect = image.width.toFloat() / image.height.toFloat()
        val drawnWidth = if (aspect > boxWidth / boxHeight) boxWidth else boxHeight * aspect
        val drawnHeight = if (aspect > boxWidth / boxHeight) boxWidth / aspect else boxHeight
        return Offset(
            x = maxOf(0f, (drawnWidth * atScale - boxWidth) / 2f),
            y = maxOf(0f, (drawnHeight * atScale - boxHeight) / 2f),
        )
    }

    fun clamped(candidate: Offset, atScale: Float): Offset {
        val limit = limit(atScale)
        return Offset(
            x = candidate.x.coerceIn(-limit.x, limit.x),
            y = candidate.y.coerceIn(-limit.y, limit.y),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(image) {
                detectTapGestures(
                    onDoubleTap = {
                        // One finger has to be able to do this too. The LP3 is a phone
                        // you use with the hand that is not holding the binoculars.
                        if (scale > MIN_SCALE) {
                            scale = MIN_SCALE
                            offset = Offset.Zero
                        } else {
                            scale = DOUBLE_TAP_SCALE
                            offset = clamped(offset, DOUBLE_TAP_SCALE)
                        }
                    },
                )
            }
            .pointerInput(image) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    // The offset grows with the zoom so the part you were looking at stays
                    // roughly under your fingers, then the pan is added on top.
                    offset = clamped(offset * (next / scale) + pan, next)
                    scale = next
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = image,
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                ),
        )
    }
}
