package com.example.lyrics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.Track
import com.example.data.model.resolveTrackFallbackArtworkRes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LyricsCardExporter {

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350

    suspend fun exportAndShare(
        context: Context,
        track: Track,
        selectedLines: List<String>,
        chooserTitle: String,
    ): Boolean {
        val uri = renderCardToCacheUri(context, track, selectedLines) ?: return false
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "${track.title} — ${track.artist}\n\n${selectedLines.joinToString("\n")}",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private suspend fun renderCardToCacheUri(
        context: Context,
        track: Track,
        selectedLines: List<String>,
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val cleanLines = selectedLines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(6)
            if (cleanLines.isEmpty()) return@withContext null

            val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Monochrome Spatial gradient backdrop
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    CARD_WIDTH.toFloat(),
                    CARD_HEIGHT.toFloat(),
                    intArrayOf(0xFF0A0A0D.toInt(), 0xFF15151C.toInt(), 0xFF09090B.toInt()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

            // Subtle ambient highlight
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x16FFFFFF
            }
            canvas.drawCircle(CARD_WIDTH * 0.85f, CARD_HEIGHT * 0.16f, 340f, glowPaint)

            // Glass card frame
            val cardRect = RectF(64f, 64f, CARD_WIDTH - 64f, CARD_HEIGHT - 64f)
            val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF16161B.toInt()
            }
            val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = 0x33FFFFFF
            }
            canvas.drawRoundRect(cardRect, 44f, 44f, cardFillPaint)
            canvas.drawRoundRect(cardRect, 44f, 44f, cardBorderPaint)

            // Header: Album Art + Title + Artist
            val artSize = 148f
            val artLeft = 120f
            val artTop = 128f
            val artBitmap = loadTrackArtworkBitmap(context, track)
            if (artBitmap != null) {
                val saveCount = canvas.save()
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(
                        RectF(artLeft, artTop, artLeft + artSize, artTop + artSize),
                        24f,
                        24f,
                        android.graphics.Path.Direction.CW,
                    )
                }
                canvas.clipPath(clipPath)
                val srcRatio = artBitmap.width.toFloat() / artBitmap.height.coerceAtLeast(1)
                val destRect = if (srcRatio >= 1f) {
                    val scaledW = artSize * srcRatio
                    val offsetX = (scaledW - artSize) / 2f
                    RectF(artLeft - offsetX, artTop, artLeft + artSize + offsetX, artTop + artSize)
                } else {
                    val scaledH = artSize / srcRatio
                    val offsetY = (scaledH - artSize) / 2f
                    RectF(artLeft, artTop - offsetY, artLeft + artSize, artTop + artSize + offsetY)
                }
                canvas.drawBitmap(artBitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.restoreToCount(saveCount)
                artBitmap.recycle()
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF7F7FA.toInt()
                textSize = 42f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFA1A1AA.toInt()
                textSize = 31f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }

            val metaLeft = artLeft + artSize + 34f
            val metaMaxWidth = (CARD_WIDTH - 120f - metaLeft).toInt().coerceAtLeast(200)
            val titleLayout = StaticLayout.Builder.obtain(
                track.title,
                0,
                track.title.length,
                titlePaint,
                metaMaxWidth,
            ).setMaxLines(2).build()
            canvas.save()
            canvas.translate(metaLeft, artTop + 22f)
            titleLayout.draw(canvas)
            canvas.restore()

            val artistY = artTop + 22f + titleLayout.height + 10f
            val artistLayout = StaticLayout.Builder.obtain(
                track.artist,
                0,
                track.artist.length,
                artistPaint,
                metaMaxWidth,
            ).setMaxLines(1).build()
            canvas.save()
            canvas.translate(metaLeft, artistY)
            artistLayout.draw(canvas)
            canvas.restore()

            // Hairline divider below header
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x26FFFFFF
                strokeWidth = 2f
            }
            canvas.drawLine(120f, 326f, CARD_WIDTH - 120f, 326f, dividerPaint)

            // Large quote mark
            val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x38FFFFFF
                textSize = 110f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            canvas.drawText("“", 116f, 444f, quotePaint)

            // Lyric lines body
            val lyricsBody = cleanLines.joinToString("\n\n")
            val lyricTextSize = when {
                lyricsBody.length > 220 -> 40f
                lyricsBody.length > 140 -> 46f
                else -> 54f
            }
            val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF4F4F5.toInt()
                textSize = lyricTextSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val lyricWidth = CARD_WIDTH - 240
            val lyricLayout = StaticLayout.Builder.obtain(
                lyricsBody,
                0,
                lyricsBody.length,
                lyricPaint,
                lyricWidth,
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(12f, 1.12f)
                .setMaxLines(12)
                .build()

            val availableBodyTop = 440f
            val availableBodyBottom = CARD_HEIGHT - 200f
            val centeredY = availableBodyTop +
                ((availableBodyBottom - availableBodyTop - lyricLayout.height).coerceAtLeast(0f) / 2f)
            canvas.save()
            canvas.translate(120f, centeredY)
            lyricLayout.draw(canvas)
            canvas.restore()

            // Footer Nexo Music watermark + Format badge
            canvas.drawLine(120f, CARD_HEIGHT - 164f, CARD_WIDTH - 120f, CARD_HEIGHT - 164f, dividerPaint)
            val footerBrandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE4E4E7.toInt()
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val footerTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF8E8E98.toInt()
                textSize = 24f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            canvas.drawText(context.getString(R.string.app_name), 120f, CARD_HEIGHT - 110f, footerBrandPaint)
            canvas.drawText("${track.formatLabel} • Offline Audio", CARD_WIDTH - 120f, CARD_HEIGHT - 110f, footerTagPaint)

            val outDir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
            val outFile = File(outDir, "nexo_lyric_card.png")
            outFile.outputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }
            bitmap.recycle()

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile,
            )
        }.getOrNull()
    }

    private fun loadTrackArtworkBitmap(context: Context, track: Track): Bitmap? {
        val rawUri = track.artworkUri?.takeIf { it.isNotBlank() }
        if (rawUri != null) {
            runCatching {
                val uri = Uri.parse(rawUri)
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    return BitmapFactory.decodeStream(stream, null, opts)
                }
            }
        }
        val fallbackRes = resolveTrackFallbackArtworkRes(track.artworkResName)
        return BitmapFactory.decodeResource(context.resources, fallbackRes)
    }
}
