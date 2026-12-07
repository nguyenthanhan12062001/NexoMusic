package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import com.example.data.model.Track
import com.example.data.model.resolveTrackFallbackArtworkRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object ArtworkAmbientCache {
    private val cache = LruCache<String, Int>(48)

    fun get(key: String): Color? = cache.get(key)?.let { Color(it) }

    fun put(key: String, color: Color) {
        cache.put(key, color.toArgb())
    }
}

/**
 * Extracts a balanced, moody ambient accent color from the active track's artwork
 * (custom URI or bundled fallback drawable) on a background dispatcher, cached in memory,
 * and smoothly animated across track changes.
 */
@Composable
fun rememberAlbumAmbientColor(track: Track?): State<Color> {
    val context = LocalContext.current
    val fallbackColor = MaterialTheme.colorScheme.primary
    val fallbackRes = resolveTrackFallbackArtworkRes(track?.artworkResName)
    val cacheKey = remember(track?.id, track?.artworkUri, fallbackRes) {
        "${track?.artworkUri.orEmpty()}#$fallbackRes"
    }

    var targetColor by remember(cacheKey, fallbackColor) {
        mutableStateOf(ArtworkAmbientCache.get(cacheKey) ?: fallbackColor)
    }

    LaunchedEffect(cacheKey, fallbackColor) {
        val cached = ArtworkAmbientCache.get(cacheKey)
        if (cached != null) {
            targetColor = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            extractDominantAmbientColor(
                context = context,
                artworkUri = track?.artworkUri,
                fallbackRes = fallbackRes,
            )
        }
        val resolved = extracted ?: fallbackColor
        ArtworkAmbientCache.put(cacheKey, resolved)
        targetColor = resolved
    }

    return animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 480),
        label = "albumAmbientColor",
    )
}

private fun extractDominantAmbientColor(
    context: Context,
    artworkUri: String?,
    @DrawableRes fallbackRes: Int,
): Color? {
    val bitmap = decodeSmallBitmapFromUri(context, artworkUri)
        ?: decodeSmallBitmapFromRes(context, fallbackRes)
        ?: return null

    return try {
        computeBalancedAmbientColor(bitmap)
    } finally {
        bitmap.recycle()
    }
}

private fun decodeSmallBitmapFromUri(context: Context, uriString: String?): Bitmap? {
    if (uriString.isNullOrBlank()) return null
    return runCatching {
        val uri = Uri.parse(uriString)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        val sampleSize = calculateSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 32)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }.getOrNull()
}

private fun decodeSmallBitmapFromRes(context: Context, @DrawableRes resId: Int): Bitmap? {
    return runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        val sampleSize = calculateSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 32)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeResource(context.resources, resId, decodeOpts)
    }.getOrNull()
}

private fun calculateSampleSize(width: Int, height: Int, targetSize: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= targetSize && height / (sample * 2) >= targetSize) {
        sample *= 2
    }
    return sample
}

private fun computeBalancedAmbientColor(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null

    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    // Quantize into 24 hue buckets to pick the richest prominent chromatic tone
    val bucketWeights = FloatArray(24)
    val bucketR = FloatArray(24)
    val bucketG = FloatArray(24)
    val bucketB = FloatArray(24)
    val hsv = FloatArray(3)

    for (pixel in pixels) {
        ColorUtils.colorToHSL(pixel, hsv)
        val sat = hsv[1]
        val light = hsv[2]
        // Skip near-black, near-white, and flat gray pixels when searching for color
        if (sat < 0.14f || light < 0.08f || light > 0.92f) continue

        val bucket = ((hsv[0] / 360f) * 24f).toInt().coerceIn(0, 23)
        val weight = sat * (1f - kotlin.math.abs(light - 0.5f))
        bucketWeights[bucket] += weight
        bucketR[bucket] += android.graphics.Color.red(pixel) * weight
        bucketG[bucket] += android.graphics.Color.green(pixel) * weight
        bucketB[bucket] += android.graphics.Color.blue(pixel) * weight
    }

    var bestBucket = -1
    var bestWeight = 0f
    for (i in bucketWeights.indices) {
        if (bucketWeights[i] > bestWeight) {
            bestWeight = bucketWeights[i]
            bestBucket = i
        }
    }

    if (bestBucket < 0 || bestWeight <= 0f) return null

    val avgR = (bucketR[bestBucket] / bestWeight).toInt().coerceIn(0, 255)
    val avgG = (bucketG[bestBucket] / bestWeight).toInt().coerceIn(0, 255)
    val avgB = (bucketB[bestBucket] / bestWeight).toInt().coerceIn(0, 255)
    val argb = android.graphics.Color.rgb(avgR, avgG, avgB)

    // Tune HSL so ambient backgrounds are rich and refined, never neon or muddy
    ColorUtils.colorToHSL(argb, hsv)
    hsv[1] = hsv[1].coerceIn(0.36f, 0.72f)
    hsv[2] = hsv[2].coerceIn(0.36f, 0.58f)
    return Color(ColorUtils.HSLToColor(hsv))
}
