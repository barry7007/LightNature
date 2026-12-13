package com.thelightphone.nature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Small, decoded-once pictures for the Found page.
 *
 * The LP3 caps every app at 256 MB of heap however large the photo is, and the plant
 * captures are 0.5-0.75 MB JPEGs that decode to several megabytes each. Fifteen of them
 * at full size is how an app dies on this phone. So nothing is ever decoded at its
 * stored size: [load] asks BitmapFactory for the dimensions first, then decodes at the
 * smallest power-of-two reduction that still covers the tile it will be drawn into.
 *
 * The cache is bounded in bytes rather than entries, because the whole risk here is
 * total bytes, and it is keyed by file *and* target size so a list thumbnail and a
 * detail-page image never evict each other.
 */
object Thumbnails {

    // Room for the grid's thumbnails *and* one photo decoded for the fullscreen viewer,
    // which on its own is several megabytes. Sized so opening a photo does not throw away
    // the whole collection's thumbnails on the way in, and the way back out.
    private const val CACHE_BYTES = 16 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** Decodes [file] scaled down to roughly [targetPx] on its longest side. */
    suspend fun load(file: File, targetPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "${file.path}@$targetPx"
        cache.get(key)?.let { return@withContext it.asImageBitmap() }
        if (!file.exists()) return@withContext null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return@withContext null

        var sample = 1
        while (longest / (sample * 2) >= targetPx) sample *= 2

        val bitmap = BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                // The tool draws in grayscale on a black screen; 2 bytes a pixel is
                // indistinguishable here and halves what the cache holds.
                inPreferredConfig = Bitmap.Config.RGB_565
            },
        ) ?: return@withContext null

        cache.put(key, bitmap)
        bitmap.asImageBitmap()
    }
}

/**
 * Loads a thumbnail without blocking composition. Returns null while decoding and when
 * the file is missing — a caller draws its own placeholder for both, because from the
 * screen's point of view they are the same situation: no picture yet.
 */
@Composable
fun rememberThumbnail(file: File?, targetPx: Int): ImageBitmap? {
    var bitmap by remember(file?.path, targetPx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file?.path, targetPx) {
        bitmap = file?.let { Thumbnails.load(it, targetPx) }
    }
    return bitmap
}
