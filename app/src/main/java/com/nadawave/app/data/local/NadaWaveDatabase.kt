package com.nadawave.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        FavoriteEntity::class,
        SongStatEntity::class,
        LyricEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NadaWaveDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun statsDao(): StatsDao
    abstract fun lyricDao(): LyricDao

    companion object {
        @Volatile
        private var INSTANCE: NadaWaveDatabase? = null

        fun getInstance(context: Context): NadaWaveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NadaWaveDatabase::class.java,
                    "nadawave_database.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
