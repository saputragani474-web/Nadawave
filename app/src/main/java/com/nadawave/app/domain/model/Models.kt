package com.nadawave.app.domain.model

import android.content.ContentUris
import android.net.Uri
import kotlinx.serialization.Serializable

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val dateAdded: Long,
    val mimeType: String,
    val contentUri: Uri
) {
    val albumArtUri: Uri
        get() = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        )
}

data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val songCount: Int,
    val albumArtUri: Uri
)

data class ArtistGroup(
    val name: String,
    val songCount: Int,
    val albumCount: Int
)

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

enum class VisualizerStyle(val label: String) {
    BARS("Bars Klasik"),
    CIRCULAR("Circular Orbit"),
    WAVE("Mirrored Wave"),
    PARTICLES("Aurora Particles")
}

enum class CoverQuality(val label: String, val maxPx: Int) {
    LOW("Hemat Memori (256px)", 256),
    BALANCED("Seimbang (512px)", 512),
    HIGH("Tinggi (Original)", 0)
}

enum class AccentPreset(val label: String, val colorHex: Long) {
    VIOLET("Nada Violet", 0xFF7C5CFF),
    CYAN("Ocean Cyan", 0xFF00C2D1),
    CORAL("Sunset Coral", 0xFFFF6B6B),
    EMERALD("Forest Emerald", 0xFF10B981),
    AMBER("Warm Amber", 0xFFF59E0B)
}

enum class EqPreset(val label: String, val bandLevels: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    POP("Pop", listOf(-1f, 2.5f, 4f, 1.5f, -1.5f)),
    ROCK("Rock", listOf(4f, 2f, -1.5f, 2.5f, 4.5f)),
    JAZZ("Jazz", listOf(3f, 1.5f, -1f, 2f, 3.5f)),
    CLASSICAL("Classical", listOf(3.5f, 2f, 0f, 2.5f, 4f)),
    HIP_HOP("Hip-Hop", listOf(5f, 3.5f, 0f, 1f, 3f)),
    METAL("Metal", listOf(4.5f, 1f, -2.5f, 3f, 5f)),
    VOCAL("Vocal", listOf(-2f, 1f, 4.5f, 3f, -1f)),
    BASS_BOOST("Bass Boost", listOf(6f, 4f, 0f, 0f, 0f))
}

enum class SmartPlaylistType(val id: String, val title: String, val subtitle: String) {
    TOP_SONGS("smart_top_songs", "Top 25 Lagu Teratas", "Lagu yang paling sering Anda putar"),
    RECENTLY_ADDED("smart_recent_added", "Baru Ditambahkan", "Koleksi terbaru di perangkat Anda"),
    FAVORITES_MIX("smart_favorites", "Favorit Pilihan", "Semua lagu yang Anda tandai suka"),
    FORGOTTEN_GEMS("smart_forgotten", "Lama Tidak Diputar", "Temukan kembali lagu yang jarang disentuh")
}

data class ListeningStats(
    val totalPlays: Int,
    val totalListeningMs: Long,
    val topSongs: List<Pair<Song, Int>>,
    val topArtists: List<Pair<String, Int>>
)

@Serializable
data class BackupPayload(
    val version: Int = 2,
    val exportedAt: Long,
    val playlists: List<BackupPlaylist> = emptyList(),
    val favoriteSongIds: List<Long> = emptyList(),
    val songStats: List<BackupSongStat> = emptyList(),
    val lyrics: List<BackupLyric> = emptyList(),
    val preferences: BackupPreferences = BackupPreferences()
)

@Serializable
data class BackupPlaylist(
    val name: String,
    val createdAt: Long,
    val songIds: List<Long>
)

@Serializable
data class BackupSongStat(
    val songId: Long,
    val playCount: Int,
    val lastPlayedAt: Long
)

@Serializable
data class BackupLyric(
    val songId: Long,
    val lrcContent: String
)

@Serializable
data class BackupPreferences(
    val darkTheme: Boolean = true,
    val accentPreset: String = AccentPreset.VIOLET.name,
    val visualizerStyle: String = VisualizerStyle.BARS.name,
    val crossfadeSeconds: Int = 0,
    val coverQuality: String = CoverQuality.BALANCED.name,
    val karaokeMode: Boolean = false
)
