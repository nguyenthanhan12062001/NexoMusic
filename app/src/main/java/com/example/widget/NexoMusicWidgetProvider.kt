package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.widget.RemoteViews
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.MainActivity
import com.example.R
import com.example.player.NexoPlaybackService
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NexoMusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                updateAllWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_PLAY_PAUSE && action != ACTION_NEXT && action != ACTION_PREV) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, NexoPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            try {
                val controller = future.get()
                when (action) {
                    ACTION_PLAY_PAUSE -> {
                        if (controller.isPlaying) {
                            controller.pause()
                        } else {
                            if (controller.playbackState == androidx.media3.common.Player.STATE_IDLE) {
                                controller.prepare()
                            }
                            controller.play()
                        }
                    }
                    ACTION_NEXT -> {
                        if (controller.hasNextMediaItem()) {
                            controller.seekToNextMediaItem()
                        } else if (controller.mediaItemCount > 0) {
                            controller.seekToDefaultPosition(0)
                        }
                        if (controller.playbackState == androidx.media3.common.Player.STATE_IDLE) {
                            controller.prepare()
                        }
                        controller.play()
                    }
                    ACTION_PREV -> {
                        if (controller.currentPosition > 3500L) {
                            controller.seekTo(0L)
                        } else if (controller.hasPreviousMediaItem()) {
                            controller.seekToPreviousMediaItem()
                        } else if (controller.mediaItemCount > 0) {
                            controller.seekToDefaultPosition(controller.mediaItemCount - 1)
                        }
                    }
                }
            } catch (_: Throwable) {
            } finally {
                MediaController.releaseFuture(future)
                pendingResult.finish()
            }
        }, MoreExecutors.directExecutor())
    }

    companion object {
        private const val PREFS_NAME = "nexo_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_ARTWORK_URI = "artwork_uri"
        private const val KEY_FALLBACK_RES = "fallback_res"

        private const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        private const val ACTION_PREV = "com.example.widget.ACTION_PREV"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun requestWidgetUpdate(
            context: Context,
            title: String?,
            artist: String?,
            isPlaying: Boolean,
            artworkUri: String?,
            fallbackResId: Int,
        ) {
            val appContext = context.applicationContext
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TITLE, title.orEmpty())
                .putString(KEY_ARTIST, artist.orEmpty())
                .putBoolean(KEY_IS_PLAYING, isPlaying)
                .putString(KEY_ARTWORK_URI, artworkUri.orEmpty())
                .putInt(KEY_FALLBACK_RES, fallbackResId)
                .apply()

            scope.launch {
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, NexoMusicWidgetProvider::class.java)
                )
                if (ids.isNotEmpty()) {
                    updateAllWidgets(appContext, manager, ids)
                }
            }
        }

        private fun updateAllWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_TITLE, "").orEmpty()
                .ifBlank { context.getString(R.string.app_name) }
            val artist = prefs.getString(KEY_ARTIST, "").orEmpty()
                .ifBlank { context.getString(R.string.now_playing_empty_track) }
            val isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false)
            val artworkUri = prefs.getString(KEY_ARTWORK_URI, "").orEmpty()
            val fallbackRes = prefs.getInt(KEY_FALLBACK_RES, R.drawable.img_album_cat_headphones)
                .takeIf { it != 0 } ?: R.drawable.img_album_cat_headphones

            val roundedArt = decodeRoundedArtwork(context, artworkUri, fallbackRes)

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_nexo_player)
                views.setTextViewText(R.id.widget_title, title)
                views.setTextViewText(R.id.widget_artist, artist)
                views.setImageViewResource(
                    R.id.widget_play_pause_btn,
                    if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                )
                if (roundedArt != null) {
                    views.setImageViewBitmap(R.id.widget_artwork, roundedArt)
                } else {
                    views.setImageViewResource(R.id.widget_artwork, fallbackRes)
                }

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(NexoPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
                }
                val openAppPi = PendingIntent.getActivity(
                    context,
                    2001,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_root, openAppPi)
                views.setOnClickPendingIntent(R.id.widget_prev_btn, buildActionPendingIntent(context, ACTION_PREV, 2002))
                views.setOnClickPendingIntent(R.id.widget_play_pause_btn, buildActionPendingIntent(context, ACTION_PLAY_PAUSE, 2003))
                views.setOnClickPendingIntent(R.id.widget_next_btn, buildActionPendingIntent(context, ACTION_NEXT, 2004))

                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int,
        ): PendingIntent {
            val intent = Intent(context, NexoMusicWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun decodeRoundedArtwork(
            context: Context,
            artworkUriStr: String,
            fallbackRes: Int,
        ): Bitmap? {
            val targetSize = 144
            val rawBitmap = runCatching {
                val uri = artworkUriStr.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                if (uri != null && uri.scheme != "android.resource") {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } else {
                    null
                }
            }.getOrNull() ?: runCatching {
                BitmapFactory.decodeResource(context.resources, fallbackRes)
            }.getOrNull() ?: return null

            return runCatching {
                val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val shader = BitmapShader(rawBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val scale = maxOf(
                    targetSize.toFloat() / rawBitmap.width.coerceAtLeast(1),
                    targetSize.toFloat() / rawBitmap.height.coerceAtLeast(1),
                )
                val dx = (targetSize - rawBitmap.width * scale) / 2f
                val dy = (targetSize - rawBitmap.height * scale) / 2f
                val matrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(dx, dy)
                }
                shader.setLocalMatrix(matrix)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.shader = shader
                }
                canvas.drawRoundRect(
                    RectF(0f, 0f, targetSize.toFloat(), targetSize.toFloat()),
                    24f,
                    24f,
                    paint,
                )
                out
            }.getOrNull()
        }
    }
}
