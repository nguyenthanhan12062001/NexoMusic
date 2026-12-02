package com.example.player

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.example.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Custom Media3 BitmapLoader for lock screen and media notification artwork.
 * Resolves artworkUri -> MediaStore thumbnail -> embedded audio file cover -> Nexo default drawable
 * so lock screen & notification backgrounds never appear blank when a track lacks cover art.
 */
@OptIn(UnstableApi::class)
class NexoBitmapLoader(
    private val context: Context,
) : BitmapLoader {

    private val appContext = context.applicationContext
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))
    private val cache = LruCache<String, Bitmap>(16)

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/", ignoreCase = true)
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        return executor.submit<Bitmap> {
            decodeBytesScaled(data, MAX_ARTWORK_DIM_PX)
                ?: decodeFallbackDrawable(R.drawable.img_album_cat_headphones)
        }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val key = "uri:$uri"
        cache.get(key)?.takeIf { !it.isRecycled }?.let { return Futures.immediateFuture(it) }
        return executor.submit<Bitmap> {
            val loaded = loadFromUri(uri) ?: decodeFallbackDrawable(R.drawable.img_album_cat_headphones)
            cache.put(key, loaded)
            loaded
        }
    }

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap> {
        val fallbackResId = metadata.extras
            ?.getInt(NexoPlaybackService.KEY_FALLBACK_ART_RES, 0)
            ?.takeIf { it != 0 }
            ?: R.drawable.img_album_cat_headphones
        val audioUriStr = metadata.extras?.getString(NexoPlaybackService.KEY_AUDIO_URI)
        val cacheKey = "${metadata.artworkUri}|$audioUriStr|$fallbackResId|${metadata.artworkData?.size ?: 0}"

        cache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return Futures.immediateFuture(it) }

        return executor.submit<Bitmap> {
            val bitmap = resolveMetadataBitmap(metadata, audioUriStr, fallbackResId)
            cache.put(cacheKey, bitmap)
            bitmap
        }
    }

    private fun resolveMetadataBitmap(
        metadata: MediaMetadata,
        audioUriStr: String?,
        @DrawableRes fallbackResId: Int,
    ): Bitmap {
        // 1. Embedded artworkData in MediaMetadata
        metadata.artworkData?.let { bytes ->
            decodeBytesScaled(bytes, MAX_ARTWORK_DIM_PX)?.let { return it }
        }

        // 2. Explicit artworkUri (if not already the android.resource fallback, or real art)
        metadata.artworkUri?.let { artUri ->
            if (artUri.scheme != ContentResolver.SCHEME_ANDROID_RESOURCE) {
                loadFromUri(artUri)?.let { return it }
            }
        }

        // 3. Fallback to audio file thumbnail (API 29+) or embedded ID3/FLAC/M4A cover art
        if (!audioUriStr.isNullOrBlank()) {
            val audioUri = Uri.parse(audioUriStr)
            if (audioUri.scheme != ContentResolver.SCHEME_ANDROID_RESOURCE) {
                loadAudioThumbnailOrEmbedded(audioUri)?.let { return it }
            }
        }

        // 4. Explicit android.resource artworkUri if provided
        metadata.artworkUri?.let { artUri ->
            if (artUri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) {
                loadFromUri(artUri)?.let { return it }
            }
        }

        // 5. Guaranteed Nexo Music default cover artwork
        return decodeFallbackDrawable(fallbackResId)
    }

    private fun loadFromUri(uri: Uri): Bitmap? {
        if (uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) {
            val resId = uri.lastPathSegment?.toIntOrNull()
            if (resId != null && resId != 0) {
                return decodeDrawableResource(resId)
            }
        }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_DIM_PX)
            }
            val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            decoded?.let { scaleToMaxDimension(it, MAX_ARTWORK_DIM_PX) }
        }.getOrNull()
    }

    private fun loadAudioThumbnailOrEmbedded(audioUri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && audioUri.scheme == ContentResolver.SCHEME_CONTENT) {
            val thumb = runCatching {
                appContext.contentResolver.loadThumbnail(
                    audioUri,
                    Size(MAX_ARTWORK_DIM_PX, MAX_ARTWORK_DIM_PX),
                    null,
                )
            }.getOrNull()
            if (thumb != null) return scaleToMaxDimension(thumb, MAX_ARTWORK_DIM_PX)
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, audioUri)
            val embedded = retriever.embeddedPicture
            embedded?.let { decodeBytesScaled(it, MAX_ARTWORK_DIM_PX) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeFallbackDrawable(@DrawableRes resId: Int): Bitmap {
        return decodeDrawableResource(resId)
            ?: decodeDrawableResource(R.drawable.img_album_cat_headphones)
            ?: Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    }

    private fun decodeDrawableResource(@DrawableRes resId: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(appContext.resources, resId, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_DIM_PX)
            }
            BitmapFactory.decodeResource(appContext.resources, resId, opts)
                ?.let { scaleToMaxDimension(it, MAX_ARTWORK_DIM_PX) }
        }.getOrNull()
    }

    private fun decodeBytesScaled(data: ByteArray, maxDim: Int): Bitmap? {
        if (data.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            }
            BitmapFactory.decodeByteArray(data, 0, data.size, opts)
                ?.let { scaleToMaxDimension(it, maxDim) }
        }.getOrNull()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while ((width / inSampleSize) > maxDim * 2 || (height / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim || largest <= 0) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun release() {
        cache.evictAll()
        executor.shutdownNow()
    }

    companion object {
        private const val MAX_ARTWORK_DIM_PX = 512
    }
}
