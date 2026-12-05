package com.nadawave.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName WHERE playlistId = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observePlaylistSongs(playlistId: Long): Flow<List<PlaylistSongCrossRef>>

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistSongsOnce(playlistId: Long): List<PlaylistSongCrossRef>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistSong(ref: PlaylistSongCrossRef)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long)

    @Transaction
    suspend fun updateSongPositions(playlistId: Long, orderedSongIds: List<Long>) {
        orderedSongIds.forEachIndexed { index, songId ->
            updateSinglePosition(playlistId, songId, index)
        }
    }

    @Query("UPDATE playlist_songs SET position = :position WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun updateSinglePosition(playlistId: Long, songId: Long, position: Int)
}

@Dao
interface FavoriteDao {
    @Query("SELECT songId FROM favorites ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Query("SELECT songId FROM favorites ORDER BY addedAt DESC")
    suspend fun getFavoriteIdsOnce(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun removeFavorite(songId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    suspend fun isFavorite(songId: Long): Boolean
}

@Dao
interface StatsDao {
    @Query("SELECT * FROM song_stats")
    fun observeAllStats(): Flow<List<SongStatEntity>>

    @Query("SELECT * FROM song_stats")
    suspend fun getAllStatsOnce(): List<SongStatEntity>

    @Query("SELECT * FROM song_stats WHERE songId = :songId")
    suspend fun getStatForSong(songId: Long): SongStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStat(stat: SongStatEntity)

    @Transaction
    suspend fun recordPlay(songId: Long, timestamp: Long = System.currentTimeMillis()) {
        val current = getStatForSong(songId)
        val updated = SongStatEntity(
            songId = songId,
            playCount = (current?.playCount ?: 0) + 1,
            lastPlayedAt = timestamp
        )
        upsertStat(updated)
    }
}

@Dao
interface LyricDao {
    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    fun observeLyric(songId: Long): Flow<LyricEntity?>

    @Query("SELECT * FROM lyrics")
    suspend fun getAllLyricsOnce(): List<LyricEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyric(lyric: LyricEntity)

    @Query("DELETE FROM lyrics WHERE songId = :songId")
    suspend fun deleteLyric(songId: Long)
}
