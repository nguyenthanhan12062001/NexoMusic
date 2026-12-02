package com.example

import android.app.Application
import com.example.data.repository.NexoRepository
import com.example.player.PlaybackController

class NexoApplication : Application() {

    lateinit var repository: NexoRepository
        private set

    lateinit var playbackController: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        repository = NexoRepository(this)
        playbackController = PlaybackController(this)
    }
}
