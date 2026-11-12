package com.nbdtech.podcastthingy.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.nbdtech.podcastthingy.data.backup.BackupEpisode
import com.nbdtech.podcastthingy.data.download.AddedEpisode
import com.nbdtech.podcastthingy.data.download.DownloadRules
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PodcastDao {

    @Query("SELECT * FROM podcasts WHERE subscribed = 1 ORDER BY title COLLATE NOCASE")
    abstract fun observePodcasts(): Flow<List<PodcastEntity>>

    @Query(
        """SELECT podcasts.*, MAX(episodes.publishedAt) AS latestEpisodeAt
           FROM podcasts LEFT JOIN episodes ON episodes.podcastId = podcasts.id
           WHERE podcasts.subscribed = 1
           GROUP BY podcasts.id
           ORDER BY podcasts.title COLLATE NOCASE""",
    )
    abstract fun observePodcastList(): Flow<List<PodcastListItem>>

    @Query("SELECT feedUrl FROM podcasts WHERE subscribed = 1")
    abstract fun observeFeedUrls(): Flow<List<String>>

    @Query("SELECT * FROM podcasts WHERE id = :podcastId")
    abstract fun observePodcast(podcastId: Long): Flow<PodcastEntity?>

    /** Newest first; episodes without a date go last. */
    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId ORDER BY publishedAt IS NULL, publishedAt DESC")
    abstract fun observeEpisodes(podcastId: Long): Flow<List<EpisodeEntity>>

    /** The stored episodes of the podcast with this feed, subscribed or not; empty when there is none. */
    @Query(
        """SELECT episodes.* FROM episodes JOIN podcasts ON podcasts.id = episodes.podcastId
           WHERE podcasts.feedUrl = :feedUrl""",
    )
    abstract fun observeEpisodesOfFeed(feedUrl: String): Flow<List<EpisodeEntity>>

    /** The queue: every downloaded episode not played yet, in no particular order. */
    @Query(
        """SELECT episodes.*, podcasts.title AS podcastTitle, podcasts.artworkUrl AS podcastArtworkUrl,
                  podcasts.coverPath AS podcastCoverPath
           FROM episodes JOIN podcasts ON podcasts.id = episodes.podcastId
           WHERE episodes.filePath IS NOT NULL AND episodes.played = 0""",
    )
    abstract fun observeQueueEpisodes(): Flow<List<QueueEpisode>>

    /** One episode with its podcast's title and cover; null when it doesn't exist. */
    @Query(
        """SELECT episodes.*, podcasts.title AS podcastTitle, podcasts.artworkUrl AS podcastArtworkUrl,
                  podcasts.coverPath AS podcastCoverPath
           FROM episodes JOIN podcasts ON podcasts.id = episodes.podcastId
           WHERE episodes.id = :episodeId""",
    )
    abstract suspend fun episodeWithPodcast(episodeId: Long): QueueEpisode?

    @Query("UPDATE episodes SET positionMs = :positionMs WHERE id = :episodeId")
    abstract suspend fun savePosition(episodeId: Long, positionMs: Long)

    /** Like [savePosition], but a played episode keeps the start position finishing it gave it. */
    @Query("UPDATE episodes SET positionMs = :positionMs WHERE id = :episodeId AND played = 0")
    abstract suspend fun savePositionUnlessPlayed(episodeId: Long, positionMs: Long)

    @Query("SELECT id FROM episodes WHERE filePath IS NOT NULL")
    abstract suspend fun downloadedEpisodeIds(): List<Long>

    /** The episode's file is gone: it's no longer on the device. */
    @Query("UPDATE episodes SET filePath = NULL WHERE id = :episodeId")
    abstract suspend fun clearFilePath(episodeId: Long)

    /** Skip all queued episodes of a podcast: they leave the queue as played. */
    @Query(
        """UPDATE episodes SET played = 1, playedAt = :playedAt
           WHERE podcastId = :podcastId AND filePath IS NOT NULL AND played = 0""",
    )
    abstract suspend fun markQueuedPlayed(podcastId: Long, playedAt: Long)

    @Query("SELECT * FROM episodes WHERE played = 1 AND filePath IS NOT NULL")
    abstract suspend fun playedOnDevice(): List<EpisodeEntity>

    /** The episode's file and saved cover were deleted: it's no longer on the device. */
    @Query("UPDATE episodes SET filePath = NULL, coverPath = NULL WHERE id = :episodeId")
    abstract suspend fun clearDownload(episodeId: Long)

    @Query("SELECT * FROM podcasts WHERE subscribed = 1 ORDER BY title COLLATE NOCASE")
    abstract suspend fun subscribedPodcasts(): List<PodcastEntity>

    @Query("SELECT * FROM podcasts WHERE feedUrl = :feedUrl")
    abstract suspend fun podcastByFeedUrl(feedUrl: String): PodcastEntity?

    @Query("SELECT * FROM podcasts WHERE id = :podcastId")
    abstract suspend fun podcastById(podcastId: Long): PodcastEntity?

    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId")
    abstract suspend fun episodesOf(podcastId: Long): List<EpisodeEntity>

    @Query("SELECT guid FROM episodes WHERE podcastId = :podcastId")
    abstract suspend fun guidsOf(podcastId: Long): List<String>

    /** For a backup: the newest episode downloaded or played from the podcast. */
    @Query(
        """SELECT guid FROM episodes WHERE podcastId = :podcastId AND (filePath IS NOT NULL OR played = 1)
           ORDER BY publishedAt DESC LIMIT 1""",
    )
    abstract suspend fun lastDownloadedGuid(podcastId: Long): String?

    /** For a backup: the episodes on the device. */
    @Query(
        """SELECT p.feedUrl AS feedUrl, e.guid AS guid, e.played AS played, e.positionMs AS positionMs
           FROM episodes e JOIN podcasts p ON p.id = e.podcastId WHERE e.filePath IS NOT NULL""",
    )
    abstract suspend fun episodesOnDevice(): List<BackupEpisode>

    @Query("SELECT * FROM episodes WHERE podcastId = :podcastId AND guid = :guid")
    abstract suspend fun episodeByGuid(podcastId: Long, guid: String): EpisodeEntity?

    @Query("SELECT filePath FROM episodes WHERE podcastId = :podcastId AND filePath IS NOT NULL")
    abstract suspend fun filePathsOf(podcastId: Long): List<String>

    @Query("SELECT coverPath FROM episodes WHERE podcastId = :podcastId AND coverPath IS NOT NULL")
    abstract suspend fun episodeCoverPathsOf(podcastId: Long): List<String>

    @Query("UPDATE podcasts SET artworkUrl = :artworkUrl WHERE id = :podcastId")
    abstract suspend fun setPodcastArtworkUrl(podcastId: Long, artworkUrl: String)

    @Query("UPDATE podcasts SET coverPath = :coverPath WHERE id = :podcastId")
    abstract suspend fun setPodcastCoverPath(podcastId: Long, coverPath: String)

    @Query("UPDATE episodes SET coverPath = :coverPath WHERE id = :episodeId")
    abstract suspend fun setEpisodeCoverPath(episodeId: Long, coverPath: String)

    @Query("UPDATE episodes SET artworkUrl = :artworkUrl WHERE podcastId = :podcastId AND guid = :guid")
    protected abstract suspend fun setEpisodeArtworkUrl(podcastId: Long, guid: String, artworkUrl: String)

    /** The next episode waiting to download, newest first; failed ones wait for the next full run. */
    @Query(
        """SELECT * FROM episodes WHERE downloadRequested = 1 AND filePath IS NULL AND downloadFailed = 0
           ORDER BY publishedAt IS NULL, publishedAt DESC LIMIT 1""",
    )
    abstract suspend fun nextPendingDownload(): EpisodeEntity?

    @Query("SELECT COUNT(*) FROM episodes WHERE downloadRequested = 1 AND filePath IS NULL AND downloadFailed = 0")
    abstract suspend fun pendingDownloadCount(): Int

    /** Every episode still waiting to download, failed ones too. */
    @Query("SELECT id FROM episodes WHERE downloadRequested = 1 AND filePath IS NULL")
    abstract suspend fun requestedDownloadIds(): List<Long>

    /** Whether the episode still waits to download; null when it doesn't exist. */
    @Query("SELECT downloadRequested FROM episodes WHERE id = :episodeId")
    abstract suspend fun isDownloadRequested(episodeId: Long): Boolean?

    /** When the podcast's newest episode was published; null when it has no episode with a date. */
    @Query("SELECT MAX(publishedAt) FROM episodes WHERE podcastId = :podcastId")
    protected abstract suspend fun newestPublishedAt(podcastId: Long): Long?

    /** [playedAt] is when it was played, or null when marking it as not played. */
    @Query("UPDATE episodes SET played = :played, playedAt = :playedAt WHERE id = :episodeId")
    abstract suspend fun setPlayed(episodeId: Long, played: Boolean, playedAt: Long?)

    /** Downloading an episode marks it as not played. */
    @Query(
        """UPDATE episodes SET downloadRequested = 1, downloadFailed = 0, played = 0, playedAt = NULL
           WHERE id IN (:episodeIds)""",
    )
    abstract suspend fun requestDownloads(episodeIds: List<Long>)

    /** A newly downloaded file is measured again for Normalize volume. */
    @Query(
        """UPDATE episodes SET filePath = :filePath, downloadRequested = 0, downloadFailed = 0, loudnessLufs = NULL,
           loudnessFailed = 0 WHERE id = :episodeId""",
    )
    abstract suspend fun setDownloaded(episodeId: Long, filePath: String)

    /**
     * The next downloaded episode whose loudness isn't measured yet, other than [skippedIds]; ones still to be played
     * first, newest first.
     */
    @Query(
        """SELECT * FROM episodes WHERE filePath IS NOT NULL AND loudnessLufs IS NULL AND loudnessFailed = 0
           AND id NOT IN (:skippedIds) ORDER BY played, publishedAt DESC LIMIT 1""",
    )
    abstract suspend fun nextUnmeasuredEpisode(skippedIds: List<Long>): EpisodeEntity?

    @Query("UPDATE episodes SET loudnessLufs = :loudnessLufs WHERE id = :episodeId")
    abstract suspend fun setLoudness(episodeId: Long, loudnessLufs: Double)

    @Query("UPDATE episodes SET loudnessFailed = 1 WHERE id = :episodeId")
    abstract suspend fun setLoudnessFailed(episodeId: Long)

    @Query("UPDATE episodes SET downloadFailed = 1 WHERE id = :episodeId")
    abstract suspend fun setEpisodeDownloadFailed(episodeId: Long)

    /** Cancel all downloads: nothing not yet on the device stays waiting. */
    @Query("UPDATE episodes SET downloadRequested = 0 WHERE filePath IS NULL")
    abstract suspend fun clearPendingDownloads()

    /** Lets failed downloads try again; called at the start of a full download run. */
    @Query("UPDATE episodes SET downloadFailed = 0 WHERE downloadFailed = 1")
    abstract suspend fun clearEpisodeDownloadFailures()

    @Query("UPDATE podcasts SET downloadFailed = :failed WHERE id = :podcastId")
    abstract suspend fun setPodcastDownloadFailed(podcastId: Long, failed: Boolean)

    @Query("UPDATE podcasts SET feedUpdateFailed = :failed WHERE id = :podcastId")
    abstract suspend fun setFeedUpdateFailed(podcastId: Long, failed: Boolean)

    // Debug menu only.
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

    @Query("UPDATE podcasts SET subscribed = 1 WHERE id = :podcastId")
    protected abstract suspend fun markSubscribed(podcastId: Long)

    /** Returns the new row id, or -1 when a podcast with the same feed URL already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertPodcast(podcast: PodcastEntity): Long

    /** Returns each episode's new row id, or -1 for episodes already stored. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertEpisodes(episodes: List<EpisodeEntity>): List<Long>

    /**
     * Subscribes to the podcast, storing it and any of its episodes not stored yet, and requests downloads of its
     * [downloadCount] newest episodes not published before [publishedAfter]. A podcast kept only for episodes
     * downloaded from Search becomes subscribed. Returns false, doing nothing, when already subscribed.
     */
    @Transaction
    open suspend fun subscribe(
        podcast: PodcastEntity,
        episodes: List<EpisodeEntity>,
        downloadCount: Int,
        publishedAfter: Long? = null,
    ): Boolean {
        val existing = podcastByFeedUrl(podcast.feedUrl)
        if (existing != null && existing.subscribed) return false
        val podcastId = if (existing != null) {
            markSubscribed(existing.id)
            existing.id
        } else {
            insertPodcast(podcast.copy(subscribed = true))
        }
        insertEpisodes(episodes.map { it.copy(podcastId = podcastId) })
        requestDownloads(DownloadRules.newestEpisodeIds(episodesOf(podcastId), downloadCount, publishedAfter))
        return true
    }

    /**
     * Stores the podcast without subscribing (unless it's already stored), stores its episodes, and requests a
     * download of the episode with [guid]. Returns false when that episode isn't in [episodes].
     */
    @Transaction
    open suspend fun requestDownloadWithoutSubscribing(
        podcast: PodcastEntity,
        episodes: List<EpisodeEntity>,
        guid: String,
    ): Boolean {
        val podcastId = podcastByFeedUrl(podcast.feedUrl)?.id ?: insertPodcast(podcast.copy(subscribed = false))
        insertEpisodes(episodes.map { it.copy(podcastId = podcastId) })
        val episode = episodeByGuid(podcastId, guid) ?: return false
        requestDownloads(listOf(episode.id))
        return true
    }

    /**
     * Stores episodes found by a feed refresh and requests downloads of the new ones published since the newest one
     * stored before (see [DownloadRules.refreshedToDownload]). Episodes already stored get the feed's current episode
     * artwork.
     */
    @Transaction
    open suspend fun addRefreshedEpisodes(podcastId: Long, episodes: List<EpisodeEntity>) {
        val withPodcast = episodes.map { it.copy(podcastId = podcastId) }
        val newestStoredAt = newestPublishedAt(podcastId)
        val rowIds = insertEpisodes(withPodcast)
        val added = withPodcast.zip(rowIds)
            .filter { (_, rowId) -> rowId != -1L }
            .map { (episode, rowId) -> AddedEpisode(rowId, episode.publishedAt) }
        requestDownloads(DownloadRules.refreshedToDownload(added, newestStoredAt))
        for (episode in withPodcast) {
            val artworkUrl = episode.artworkUrl ?: continue
            setEpisodeArtworkUrl(podcastId, episode.guid, artworkUrl)
        }
    }
}
