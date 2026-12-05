package com.nadawave.app.service

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.nadawave.app.MainActivity
import com.nadawave.app.NadaWaveApplication
import com.nadawave.app.widget.NadaWaveWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private lateinit var primaryPlayer: ExoPlayer
    private lateinit var secondaryPlayer: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sleepTimerJob: Job? = null
    private var crossfadeMonitorJob: Job? = null
    private var isCrossfading = false
    private var userBaseVolume = 1.0f

    private val app by lazy { application as NadaWaveApplication }

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        primaryPlayer = buildExoPlayer(audioAttributes)
        secondaryPlayer = buildExoPlayer(audioAttributes)

        primaryPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEffectsIfPermitted(audioSessionId)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val songId = mediaItem?.mediaId?.toLongOrNull()
                if (songId != null) {
                    serviceScope.launch {
                        app.musicRepository.recordSongPlayed(songId)
                    }
                }
                syncWidgetWithPlayer()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncWidgetWithPlayer()
                if (isPlaying) {
                    startCrossfadeMonitor()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    attachEffectsIfPermitted(primaryPlayer.audioSessionId)
                }
                syncWidgetWithPlayer()
            }
        })

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, primaryPlayer, LibrarySessionCallback())
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    private fun buildExoPlayer(audioAttributes: AudioAttributes): ExoPlayer {
        return ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
    }

    private fun attachEffectsIfPermitted(sessionId: Int) {
        val hasPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        effectsManager.attachToAudioSession(sessionId, hasPerm)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            NadaWaveWidgetProvider.ACTION_PLAY_PAUSE -> {
                if (primaryPlayer.isPlaying) primaryPlayer.pause() else primaryPlayer.play()
            }
            NadaWaveWidgetProvider.ACTION_NEXT -> {
                if (primaryPlayer.hasNextMediaItem()) primaryPlayer.seekToNextMediaItem()
            }
            NadaWaveWidgetProvider.ACTION_PREV -> {
                if (primaryPlayer.hasPreviousMediaItem()) primaryPlayer.seekToPreviousMediaItem()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    private fun startCrossfadeMonitor() {
        if (crossfadeMonitorJob?.isActive == true) return
        crossfadeMonitorJob = serviceScope.launch {
            while (isActive) {
                delay(250L)
                if (!primaryPlayer.isPlaying || isCrossfading) continue
                val crossfadeSec = app.preferencesRepository.userPrefsFlow.first().crossfadeSeconds
                if (crossfadeSec <= 0) continue

                val duration = primaryPlayer.duration
                val position = primaryPlayer.currentPosition
                if (duration > 0 && primaryPlayer.hasNextMediaItem()) {
                    val remainingMs = duration - position
                    val crossfadeMs = crossfadeSec * 1000L
                    if (remainingMs in 400..crossfadeMs) {
                        performCrossfadeTransition(crossfadeMs)
                    }
                }
            }
        }
    }

    private suspend fun performCrossfadeTransition(crossfadeMs: Long) {
        if (isCrossfading) return
        val nextIndex = primaryPlayer.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return
        val nextItem = primaryPlayer.getMediaItemAt(nextIndex)

        isCrossfading = true
        try {
            secondaryPlayer.setMediaItem(nextItem)
            secondaryPlayer.volume = 0f
            secondaryPlayer.playbackParameters = primaryPlayer.playbackParameters
            secondaryPlayer.prepare()
            secondaryPlayer.play()

            val steps = 20
            val stepDelay = (crossfadeMs / steps).coerceAtLeast(30L)
            for (step in 1..steps) {
                val fraction = step.toFloat() / steps
                primaryPlayer.volume = (userBaseVolume * (1f - fraction)).coerceIn(0f, 1f)
                secondaryPlayer.volume = (userBaseVolume * fraction).coerceIn(0f, 1f)
                delay(stepDelay)
            }

            val resumePos = secondaryPlayer.currentPosition
            secondaryPlayer.pause()
            secondaryPlayer.clearMediaItems()

            primaryPlayer.seekTo(nextIndex, resumePos)
            primaryPlayer.volume = userBaseVolume
        } finally {
            primaryPlayer.volume = userBaseVolume
            isCrossfading = false
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            primaryPlayer.volume = userBaseVolume
            return
        }
        sleepTimerJob = serviceScope.launch {
            val totalMs = minutes * 60_000L
            val fadeOutMs = 10_000L.coerceAtMost(totalMs / 2)
            val waitBeforeFade = (totalMs - fadeOutMs).coerceAtLeast(0L)

            delay(waitBeforeFade)
            val steps = 20
            val stepDelay = (fadeOutMs / steps).coerceAtLeast(100L)
            for (i in 1..steps) {
                val ratio = 1f - (i.toFloat() / steps)
                primaryPlayer.volume = (userBaseVolume * ratio).coerceIn(0f, 1f)
                delay(stepDelay)
            }
            primaryPlayer.pause()
            primaryPlayer.volume = userBaseVolume
            app.preferencesRepository.setSleepTimerMinutes(0)
        }
    }

    fun setPlayerVolume(volume: Float) {
        userBaseVolume = volume.coerceIn(0f, 1f)
        if (!isCrossfading) {
            primaryPlayer.volume = userBaseVolume
        }
    }

    private fun syncWidgetWithPlayer() {
        val meta = primaryPlayer.mediaMetadata
        val title = meta.title?.toString() ?: "Tidak ada lagu diputar"
        val artist = meta.artist?.toString() ?: "NadaWave Offline Player"
        currentWidgetTitle = title
        currentWidgetArtist = artist
        currentWidgetIsPlaying = primaryPlayer.isPlaying
        NadaWaveWidgetProvider.pushStateUpdate(this, title, artist, primaryPlayer.isPlaying)
    }

    private inner class LibrarySessionCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SessionCommand(CMD_START_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(CMD_SET_VOLUME, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_START_SLEEP_TIMER -> {
                    val mins = args.getInt(ARG_MINUTES, 0)
                    startSleepTimer(mins)
                }
                CMD_SET_VOLUME -> {
                    val vol = args.getFloat(ARG_VOLUME, 1f)
                    setPlayerVolume(vol)
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        // Android Auto: Root Media Browser
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootExtras = Bundle().apply {
                putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
            }
            val rootItem = MediaItem.Builder()
                .setMediaId(NODE_ROOT)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("NadaWave")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build()
                )
                .build()
            return Futures.immediateFuture(
                LibraryResult.ofItem(
                    rootItem,
                    LibraryParams.Builder().setExtras(rootExtras).build()
                )
            )
        }

        // Android Auto: Daftar Kategori & Lagu
        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val items: List<MediaItem> = when (parentId) {
                    NODE_ROOT -> listOf(
                        buildBrowsableFolder(NODE_SONGS, "Semua Lagu", MediaMetadata.MEDIA_TYPE_FOLDER_MUSIC),
                        buildBrowsableFolder(NODE_FAVORITES, "Favorit", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                        buildBrowsableFolder(NODE_TOP_SONGS, "Top Lagu Teratas", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                    )
                    NODE_SONGS -> {
                        app.musicRepository.scanSongs().map { it.toMediaItem() }
                    }
                    NODE_FAVORITES -> {
                        val all = app.musicRepository.scanSongs()
                        val favIds = app.musicRepository.observeFavoriteIds().first()
                        all.filter { favIds.contains(it.id) }.map { it.toMediaItem() }
                    }
                    NODE_TOP_SONGS -> {
                        val all = app.musicRepository.scanSongs()
                        val stats = app.musicRepository.observeStats().first()
                        all.filter { (stats[it.id]?.playCount ?: 0) > 0 }
                            .sortedByDescending { stats[it.id]?.playCount ?: 0 }
                            .take(25)
                            .map { it.toMediaItem() }
                    }
                    else -> emptyList()
                }
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
            }
            return future
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> {
            val future = SettableFuture.create<List<MediaItem>>()
            serviceScope.launch {
                val allSongsMap = app.musicRepository.scanSongs().associateBy { it.id.toString() }
                val resolved = mediaItems.map { item ->
                    allSongsMap[item.mediaId]?.toMediaItem() ?: item
                }
                future.set(resolved)
            }
            return future
        }
    }

    private fun buildBrowsableFolder(id: String, title: String, type: Int): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(type)
                    .build()
            )
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!primaryPlayer.playWhenReady || primaryPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        crossfadeMonitorJob?.cancel()
        sleepTimerJob?.cancel()
        serviceScope.cancel()
        effectsManager.releaseEffects()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        secondaryPlayer.release()
        super.onDestroy()
    }

    companion object {
        val effectsManager = AudioEffectsManager()

        const val CMD_START_SLEEP_TIMER = "com.nadawave.app.CMD_START_SLEEP_TIMER"
        const val ARG_MINUTES = "minutes"
        const val CMD_SET_VOLUME = "com.nadawave.app.CMD_SET_VOLUME"
        const val ARG_VOLUME = "volume"

        private const val NODE_ROOT = "nadawave_root"
        private const val NODE_SONGS = "nadawave_songs"
        private const val NODE_FAVORITES = "nadawave_favorites"
        private const val NODE_TOP_SONGS = "nadawave_top_songs"

        @Volatile var currentWidgetTitle: String? = null
        @Volatile var currentWidgetArtist: String? = null
        @Volatile var currentWidgetIsPlaying: Boolean = false
    }
}

fun com.nadawave.app.domain.model.Song.toMediaItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setArtworkUri(albumArtUri)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .build()

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(contentUri)
        .setMediaMetadata(metadata)
        .build()
}
