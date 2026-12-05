package com.nadawave.app.data.repository

import android.content.Context
import android.net.Uri
import com.nadawave.app.data.local.FavoriteEntity
import com.nadawave.app.data.local.LyricEntity
import com.nadawave.app.data.local.NadaWaveDatabase
import com.nadawave.app.data.local.PlaylistEntity
import com.nadawave.app.data.local.PlaylistSongCrossRef
import com.nadawave.app.data.local.SongStatEntity
import com.nadawave.app.data.local.UserPreferencesRepository
import com.nadawave.app.data.media.MediaStoreScanner
import com.nadawave.app.domain.model.AccentPreset
import com.nadawave.app.domain.model.BackupLyric
import com.nadawave.app.domain.model.BackupPayload
import com.nadawave.app.domain.model.BackupPlaylist
import com.nadawave.app.domain.model.BackupPreferences
import com.nadawave.app.domain.model.BackupSongStat
import com.nadawave.app.domain.model.CoverQuality
import com.nadawave.app.domain.model.ListeningStats
import com.nadawave.app.domain.model.LyricLine
import com.nadawave.app.domain.model.SmartPlaylistType
import com.nadawave.app.domain.model.Song
import com.nadawave.app.domain.model.VisualizerStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MusicRepository(
    private val context: Context,
    private val db: NadaWaveDatabase,
    val prefsRepo: UserPreferencesRepository
) {
    private val scanner = MediaStoreScanner(context)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun scanSongs(): List<Song> = scanner.scanAudioFiles()

    fun observePlaylists(): Flow<List<PlaylistEntity>> = db.playlistDao().observePlaylists()

    fun observePlaylistSongs(playlistId: Long, allSongs: List<Song>): Flow<List<Song>> {
        val songMap = allSongs.associateBy { it.id }
        return db.playlistDao().observePlaylistSongs(playlistId).map { refs ->
            refs.mapNotNull { songMap[it.songId] }
        }
    }

    suspend fun createPlaylist(name: String): Long =
        db.playlistDao().insertPlaylist(PlaylistEntity(name = name.trim()))

    suspend fun renamePlaylist(playlistId: Long, newName: String) =
        db.playlistDao().renamePlaylist(playlistId, newName.trim())

    suspend fun deletePlaylist(playlistId: Long) =
        db.playlistDao().deletePlaylist(playlistId)

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        val nextPos = db.playlistDao().getMaxPosition(playlistId) + 1
        db.playlistDao().insertPlaylistSong(
            PlaylistSongCrossRef(playlistId = playlistId, songId = songId, position = nextPos)
        )
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) =
        db.playlistDao().removeSongFromPlaylist(playlistId, songId)

    suspend fun reorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) =
        db.playlistDao().updateSongPositions(playlistId, orderedSongIds)

    fun observeFavoriteIds(): Flow<Set<Long>> =
        db.favoriteDao().observeFavoriteIds().map { it.toSet() }

    suspend fun toggleFavorite(songId: Long) {
        if (db.favoriteDao().isFavorite(songId)) {
            db.favoriteDao().removeFavorite(songId)
        } else {
            db.favoriteDao().addFavorite(FavoriteEntity(songId = songId))
        }
    }

    fun observeStats(): Flow> =
        db.statsDao().observeAllStats().map { list -> list.associateBy { it.songId } }

    suspend fun recordSongPlayed(songId: Long) = db.statsDao().recordPlay(songId)

    fun computeListeningStats(
        allSongs: List<Song>,
        statsMap: Map<Long, SongStatEntity>
    ): ListeningStats {
        val songMap = allSongs.associateBy { it.id }
        var totalPlays = 0
        var totalMs = 0L
        val artistCounts = mutableMapOf<String, Int>()
        val scoredSongs = mutableListOf<Pair<Song, Int>>()

        statsMap.values.forEach { stat ->
            if (stat.playCount > 0) {
                totalPlays += stat.playCount
                val song = songMap[stat.songId]
                if (song != null) {
                    totalMs += song.duration * stat.playCount
                    scoredSongs.add(song to stat.playCount)
                    artistCounts[song.artist] = (artistCounts[song.artist] ?: 0) + stat.playCount
                }
            }
        }

        val topSongs = scoredSongs.sortedByDescending { it.second }.take(15)
        val topArtists = artistCounts.entries
            .sortedByDescending { it.value }
            .take(10)
            .map { it.key to it.value }

        return ListeningStats(
            totalPlays = totalPlays,
            totalListeningMs = totalMs,
            topSongs = topSongs,
            topArtists = topArtists
        )
    }

    fun buildSmartPlaylistSongs(
        type: SmartPlaylistType,
        allSongs: List<Song>,
        favoriteIds: Set<Long>,
        statsMap: Map<Long, SongStatEntity>
    ): List<Song> {
        return when (type) {
            SmartPlaylistType.TOP_SONGS -> allSongs
                .filter { (statsMap[it.id]?.playCount ?: 0) > 0 }
                .sortedByDescending { statsMap[it.id]?.playCount ?: 0 }
                .take(25)
            SmartPlaylistType.RECENTLY_ADDED -> allSongs
                .sortedByDescending { it.dateAdded }
                .take(25)
            SmartPlaylistType.FAVORITES_MIX -> allSongs
                .filter { favoriteIds.contains(it.id) }
            SmartPlaylistType.FORGOTTEN_GEMS -> allSongs
                .sortedBy { statsMap[it.id]?.lastPlayedAt ?: 0L }
                .take(25)
        }
    }

    fun observeLyrics(songId: Long): Flow<List<LyricLine>> =
        db.lyricDao().observeLyric(songId).map { entity ->
            entity?.lrcContent?.let { parseLrc(it) } ?: emptyList()
        }

    suspend fun importLrcFromUri(songId: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            } ?: return@withContext false
            db.lyricDao().upsertLyric(LyricEntity(songId = songId, lrcContent = content))
            true
        }.getOrDefault(false)
    }

    fun parseLrc(raw: String): List<LyricLine> {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")
        val lines = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val match = regex.find(line.trim())
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val text = match.groupValues[4].trim()
                val totalMs = min * 60_000L + sec * 1_000L + ms
                if (text.isNotEmpty()) {
                    lines.add(LyricLine(timestampMs = totalMs, text = text))
                }
            }
        }
        return lines.sortedBy { it.timestampMs }
    }

    suspend fun exportBackupJson(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val playlists = db.playlistDao().getAllPlaylistsOnce().map { pl ->
                val refs = db.playlistDao().getPlaylistSongsOnce(pl.playlistId)
                BackupPlaylist(
                    name = pl.name,
                    createdAt = pl.createdAt,
                    songIds = refs.map { it.songId }
                )
            }
            val favorites = db.favoriteDao().getFavoriteIdsOnce()
            val stats = db.statsDao().getAllStatsOnce().map {
                BackupSongStat(songId = it.songId, playCount = it.playCount, lastPlayedAt = it.lastPlayedAt)
            }
            val lyrics = db.lyricDao().getAllLyricsOnce().map {
                BackupLyric(songId = it.songId, lrcContent = it.lrcContent)
            }
            val prefs = prefsRepo.userPrefsFlow.first()
            val payload = BackupPayload(
                exportedAt = System.currentTimeMillis(),
                playlists = playlists,
                favoriteSongIds = favorites,
                songStats = stats,
                lyrics = lyrics,
                preferences = BackupPreferences(
                    darkTheme = prefs.darkTheme,
                    accentPreset = prefs.accentPreset.name,
                    visualizerStyle = prefs.visualizerStyle.name,
                    crossfadeSeconds = prefs.crossfadeSeconds,
                    coverQuality = prefs.coverQuality.name,
                    karaokeMode = prefs.karaokeMode
                )
            )
            val serialized = json.encodeToString(payload)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                it.write(serialized)
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    suspend fun importBackupJson(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            } ?: return@withContext false
            val payload = json.decodeFromString<BackupPayload>(raw)

            payload.playlists.forEach { bp ->
                val newId = db.playlistDao().insertPlaylist(
                    PlaylistEntity(name = bp.name, createdAt = bp.createdAt)
                )
                bp.songIds.forEachIndexed { idx, songId ->
                    db.playlistDao().insertPlaylistSong(
                        PlaylistSongCrossRef(playlistId = newId, songId = songId, position = idx)
                    )
                }
            }
            payload.favoriteSongIds.forEach { songId ->
                db.favoriteDao().addFavorite(FavoriteEntity(songId = songId))
            }
            payload.songStats.forEach { st ->
                db.statsDao().upsertStat(
                    SongStatEntity(songId = st.songId, playCount = st.playCount, lastPlayedAt = st.lastPlayedAt)
                )
            }
            payload.lyrics.forEach { ly ->
                db.lyricDao().upsertLyric(LyricEntity(songId = ly.songId, lrcContent = ly.lrcContent))
            }

            prefsRepo.setDarkTheme(payload.preferences.darkTheme)
            runCatching { AccentPreset.valueOf(payload.preferences.accentPreset) }
                .getOrNull()?.let { prefsRepo.setAccentPreset(it) }
            runCatching { VisualizerStyle.valueOf(payload.preferences.visualizerStyle) }
                .getOrNull()?.let { prefsRepo.setVisualizerStyle(it) }
            prefsRepo.setCrossfadeSeconds(payload.preferences.crossfadeSeconds)
            runCatching { CoverQuality.valueOf(payload.preferences.coverQuality) }
                .getOrNull()?.let { prefsRepo.setCoverQuality(it) }
            prefsRepo.setKaraokeMode(payload.preferences.karaokeMode)
            true
        }.getOrDefault(false)
    }
}
