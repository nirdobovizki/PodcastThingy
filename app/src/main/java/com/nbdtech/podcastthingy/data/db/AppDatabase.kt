package com.nbdtech.podcastthingy.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PodcastEntity::class, EpisodeEntity::class],
    version = 8,
    autoMigrations = [
        // Version 2 adds the per-podcast error flags.
        AutoMigration(from = 1, to = 2),
        // Version 3 adds the episode's downloaded file.
        AutoMigration(from = 2, to = 3),
        // Version 4 adds podcasts kept without subscribing and the episode download state.
        AutoMigration(from = 3, to = 4),
        // Version 5 adds saved covers and per-episode artwork.
        AutoMigration(from = 4, to = 5),
        // Version 6 adds the resume position.
        AutoMigration(from = 5, to = 6),
        // Version 7 adds when an episode was played.
        AutoMigration(from = 6, to = 7),
        // Version 8 adds the measured loudness.
        AutoMigration(from = 7, to = 8),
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
