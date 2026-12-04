package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.repository.NexoRepository
import com.example.player.PlaybackController
import java.io.File

class NexoApplication : Application(), ImageLoaderFactory {

    lateinit var repository: NexoRepository
        private set

    lateinit var playbackController: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        repository = NexoRepository(this)
        playbackController = PlaybackController(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .crossfade(180)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .build()
    }
}
