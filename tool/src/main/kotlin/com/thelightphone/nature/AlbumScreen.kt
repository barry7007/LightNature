package com.thelightphone.nature

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import com.thelightphone.nature.text.LocalStrings
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.thelightphone.sdk.LightMedia
import com.thelightphone.sdk.checkPermission
import com.thelightphone.sdk.rememberPermissionRequestLauncher
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.getOrNull
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val READ_MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES"
private const val ALBUM_LIMIT = 60
private const val THUMB_EDGE = 320
private const val COLUMNS = 3

/**
 * PLANTS → ALBUM (2026-11-13): identify a plant from a photo already in the LightOS album,
 * not only from the live camera. Listing and reading go through Light's [LightMedia]; the
 * thumbnails are decoded small here, because LightMedia.decodeImage works at 1080 px and a
 * grid of those would fill the heap.
 *
 * Needs READ_MEDIA_IMAGES. Since LightOS 596 (beta) the permission is on LightOS's grant list,
 * so a missing grant opens Light's own "Allow?" prompt once, and the album reloads when the
 * prompt closes. The no-access message is tappable to ask again. (592 could not grant it
 * in-app; adb `pm grant com.nature.lp3 android.permission.READ_MEDIA_IMAGES` still works.)
 */
@Composable
fun ColumnScope.AlbumPickScreen(
    media: LightMedia,
    busy: Boolean,
    error: String?,
    onPick: (LightMedia.Item.Image) -> Unit,
    onRetry: () -> Unit,
    onPermissionPrompt: () -> Unit,
) {
    val strings = LocalStrings.current
    if (busy) {
        AlbumMessage(strings.identifying)
        return
    }
    if (error != null) {
        AlbumMessage("$error\n\n${strings.tapToTryAgain}", onTap = onRetry)
        return
    }

    var items by remember { mutableStateOf<List<LightMedia.Item.Image>?>(null) }
    var denied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberPermissionRequestLauncher(READ_MEDIA_IMAGES)
    var asked by remember { mutableStateOf(false) }
    var awaitingPrompt by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    fun ask() {
        asked = true
        awaitingPrompt = true
        onPermissionPrompt()
        permissionLauncher?.launch()
    }
    LaunchedEffect(attempt) {
        // Ask LightOS first: without the grant Android 14 doesn't throw, it just lists nothing,
        // which would read as an empty album.
        val granted = checkPermission(READ_MEDIA_IMAGES).getOrNull()?.permissionResult ==
            LightServiceMethod.GetPermission.Result.Granted
        val result = if (granted) {
            withContext(Dispatchers.IO) { runCatching { media.loadImages(ALBUM_LIMIT).items } }
        } else {
            Result.failure(SecurityException("READ_MEDIA_IMAGES not granted"))
        }
        denied = result.exceptionOrNull() is SecurityException
        items = result.getOrDefault(emptyList())
        if (denied && !asked) ask()
    }
    // Light's prompt is its own activity: reload once it closes and the album is back on top.
    LifecycleResumeEffect(Unit) {
        if (awaitingPrompt) {
            awaitingPrompt = false
            attempt++
        }
        onPauseOrDispose { }
    }

    val list = items
    when {
        list == null -> AlbumMessage(strings.albumLoading)
        denied -> AlbumMessage(strings.albumNoAccess, onTap = ::ask)
        list.isEmpty() -> AlbumMessage(strings.albumEmpty)
        else -> LightScrollView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 0.5f.gridUnitsAsDp()),
        ) {
            list.chunked(COLUMNS).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 0.25f.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.spacedBy(0.25f.gridUnitsAsDp()),
                ) {
                    row.forEach { item ->
                        Thumbnail(media, item, Modifier.weight(1f).aspectRatio(1f).lightClickable { onPick(item) })
                    }
                    repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(media: LightMedia, item: LightMedia.Item.Image, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, item.id) { value = decodeThumbnail(media, item) }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(bitmap = it, contentDescription = item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Two passes over the stream: bounds first, then a sampled decode near [THUMB_EDGE]. */
private suspend fun decodeThumbnail(media: LightMedia, item: LightMedia.Item.Image): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    media.readItem(item) { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= THUMB_EDGE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return media.readItem(item) { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
}

@Composable
private fun ColumnScope.AlbumMessage(text: String, onTap: (() -> Unit)? = null) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .let { if (onTap != null) it.lightClickable(onClick = onTap) else it }
            .padding(horizontal = 1f.gridUnitsAsDp()),
        contentAlignment = Alignment.Center,
    ) {
        LightText(text = text, variant = LightTextVariant.Copy, align = TextAlign.Center)
    }
}
