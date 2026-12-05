
package com.nadawave.app.ui.player

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nadawave.app.service.MusicController
import com.nadawave.app.domain.model.Song
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PlayerViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val musicController = MusicController(application)

    val playbackState =
        musicController.playbackState

    init {
        viewModelScope.launch {
            musicController.connect()
        }
    }

    fun playSong(songs: List<Song>, index: Int) {
        musicController.playSongs(songs, index)
    }

    fun playPause() {
        musicController.togglePlayPause()
    }

    fun next() {
        musicController.skipNext()
    }

    fun previous() {
        musicController.skipPrevious()
    }

    fun seek(position: Long) {
        musicController.seekTo(position)
    }

    fun shuffle() {
        musicController.toggleShuffle()
    }

    fun repeat() {
        musicController.cycleRepeatMode()
    }

    override fun onCleared() {
        musicController.release()
        super.onCleared()
    }
}
