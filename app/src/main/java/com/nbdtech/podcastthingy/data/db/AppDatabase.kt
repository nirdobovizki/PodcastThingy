package com.nbdtech.podcastthingy.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PodcastEntity::class, EpisodeEntity::class],
    version = 4,
    autoMigrations = [
        // Version 2 adds the per-podcast error flags.
        AutoMigration(from = 1, to = 2),
        // Version 3 adds the episode's downloaded file.
        AutoMigration(from = 2, to = 3),
        // Version 4 adds podcasts kept without subscribing and the episode download state.
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun podcastDao(): PodcastDao

    companion object {
        private const val DATABASE_NAME = "podcast_thingy.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_NAME).build()
    }
}
