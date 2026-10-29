package com.nbdtech.podcastthingy.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PodcastDao {

    @Query("SELECT * FROM podcasts ORDER BY title COLLATE NOCASE")
    abstract fun observePodcasts(): Flow<List<PodcastEntity>>

    @Query("SELECT feedUrl FROM podcasts")
    abstract fun observeFeedUrls(): Flow<List<String>>

    /** Returns the new row id, or -1 when a podcast with the same feed URL already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertPodcast(podcast: PodcastEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertEpisodes(episodes: List<EpisodeEntity>)

    /** Does nothing when the podcast is already subscribed. */
    @Transaction
    open suspend fun insertPodcastWithEpisodes(podcast: PodcastEntity, episodes: List<EpisodeEntity>) {
        val podcastId = insertPodcast(podcast)
        if (podcastId == -1L) return
        insertEpisodes(episodes.map { it.copy(podcastId = podcastId) })
    }
}
