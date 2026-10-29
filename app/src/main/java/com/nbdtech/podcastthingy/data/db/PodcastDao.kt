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

    @Query(
        """SELECT podcasts.*, MAX(episodes.publishedAt) AS latestEpisodeAt
           FROM podcasts LEFT JOIN episodes ON episodes.podcastId = podcasts.id
           GROUP BY podcasts.id
           ORDER BY podcasts.title COLLATE NOCASE""",
    )
    abstract fun observePodcastList(): Flow<List<PodcastListItem>>

    @Query("SELECT feedUrl FROM podcasts")
    abstract fun observeFeedUrls(): Flow<List<String>>

    @Query("SELECT * FROM podcasts WHERE id = :podcastId")
    abstract fun observePodcast(podcastId: Long): Flow<PodcastEntity?>

    /** Newest first; episodes without a date go last. */
    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId ORDER BY publishedAt IS NULL, publishedAt DESC")
    abstract fun observeEpisodes(podcastId: Long): Flow<List<EpisodeEntity>>

    @Query("UPDATE episodes SET played = :played WHERE id = :episodeId")
    abstract suspend fun setPlayed(episodeId: Long, played: Boolean)

    // Debug menu only, until downloading arrives in step 6.
    @Query("UPDATE episodes SET filePath = :filePath WHERE id = :episodeId")
    abstract suspend fun setFilePath(episodeId: Long, filePath: String?)

    /** Its episodes are deleted with it. */
    @Query("DELETE FROM podcasts WHERE id = :podcastId")
    abstract suspend fun deletePodcast(podcastId: Long)

    // Debug menu only.
    @Query("UPDATE podcasts SET downloadFailed = 1")
    abstract suspend fun markAllDownloadsFailed()

    // Debug menu only.
    @Query("UPDATE podcasts SET feedUpdateFailed = 0, downloadFailed = 0")
    abstract suspend fun clearAllErrors()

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
