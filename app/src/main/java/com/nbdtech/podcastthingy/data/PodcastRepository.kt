package com.nbdtech.podcastthingy.data

import android.util.Xml
import com.nbdtech.podcastthingy.data.covers.CoverStore
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.db.PodcastDao
import com.nbdtech.podcastthingy.data.db.PodcastEntity
import com.nbdtech.podcastthingy.data.db.PodcastListItem
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.download.DownloadRules
import com.nbdtech.podcastthingy.data.download.DownloadStarter
import com.nbdtech.podcastthingy.data.feed.ParsedEpisode
import com.nbdtech.podcastthingy.data.feed.ParsedFeed
import com.nbdtech.podcastthingy.data.feed.RssParser
import com.nbdtech.podcastthingy.data.queue.QueueItem
import com.nbdtech.podcastthingy.data.queue.QueueOrder
import com.nbdtech.podcastthingy.data.search.ItunesSearchParser
import com.nbdtech.podcastthingy.data.search.SearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.nbdtech.podcastthingy.playback.PlaybackPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.xmlpull.v1.XmlPullParserException
import java.io.File
import java.io.IOException

/** [episodesDirectory] is where downloaded episode files are kept. */
class PodcastRepository(
    private val dao: PodcastDao,
    private val http: OkHttpClient,
    private val episodesDirectory: File,
    private val covers: CoverStore,
    private val downloads: DownloadStarter,
    private val playbackPrefs: PlaybackPrefs,
) {

    private companion object {
        // These three become settings in step 12.
        const val NEW_SUBSCRIPTION_DOWNLOADS = 5
        const val QUEUE_SPACING = 3
        const val SKIP_PUSH_DOWN = 3
        const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
        const val PARTIAL_FILE_EXTENSION = ".part"
        const val PODCAST_COVER_PREFIX = "podcast-"
        const val EPISODE_COVER_PREFIX = "episode-"
    }

    /** Subscribed podcasts only. */
    val podcasts: Flow<List<PodcastEntity>> = dao.observePodcasts()

    val podcastList: Flow<List<PodcastListItem>> = dao.observePodcastList()

    val subscribedFeedUrls: Flow<Set<String>> = dao.observeFeedUrls().map { it.toSet() }

    /**
     * The queue in playback order, recalculated whenever it changes, with the current episode pinned on top. Skipped
     * episodes arrive with Next in step 9.
     */
    val queue: Flow<List<QueueEpisode>> =
        combine(dao.observeQueueEpisodes(), playbackPrefs.currentEpisodeId) { episodes, currentEpisodeId ->
            val byId = episodes.associateBy { it.episode.id }
            val items = episodes.map { QueueItem(it.episode.id, it.episode.podcastId, it.episode.publishedAt) }
            QueueOrder.order(items, QUEUE_SPACING, currentEpisodeId, skippedEpisodeIds = emptyList(), SKIP_PUSH_DOWN)
                .map { id -> byId.getValue(id) }
        }

    /** The episode the Player shows: the queue's top, which is the current episode while it's queued. */
    val playerEpisode: Flow<QueueEpisode?> = queue.map { it.firstOrNull() }

    /** One episode with its podcast's title and cover, or null when it doesn't exist. */
    suspend fun episodeWithPodcast(episodeId: Long): QueueEpisode? =
        dao.observeEpisodeWithPodcast(episodeId).first()

    /** Where playback of the episode stopped; it resumes there. */
    suspend fun savePosition(episodeId: Long, positionMs: Long) {
        dao.savePosition(episodeId, positionMs)
    }

    /** Delete from the queue (same as "not interested"): marks the episode as played. */
    suspend fun removeFromQueue(episodeId: Long) {
        dao.setPlayed(episodeId, true)
    }

    /** Undo of [removeFromQueue]: the recalculated order puts the episode back where it was. */
    suspend fun restoreToQueue(episodeId: Long) {
        dao.setPlayed(episodeId, false)
    }

    /** "Skip all queued episodes" on the Podcasts screen. */
    suspend fun skipQueuedEpisodes(podcastId: Long) {
        dao.markQueuedPlayed(podcastId)
    }

    /** Emits null when the podcast doesn't exist, for example after unsubscribing. */
    fun podcast(podcastId: Long): Flow<PodcastEntity?> = dao.observePodcast(podcastId)

    /** Newest first. */
    fun episodes(podcastId: Long): Flow<List<EpisodeEntity>> = dao.observeEpisodes(podcastId)

    /** The stored episodes of a feed (empty when nothing is stored), to show download state in Search. */
    fun episodesOfFeed(feedUrl: String): Flow<List<EpisodeEntity>> = dao.observeEpisodesOfFeed(feedUrl)

    suspend fun setPlayed(episodeId: Long, played: Boolean) {
        dao.setPlayed(episodeId, played)
    }

    /** Downloads the episode, marking it as not played. */
    suspend fun requestDownload(episodeId: Long) {
        dao.requestDownloads(listOf(episodeId))
        downloads.startDownloads()
    }

    /** Downloads one episode from Search without subscribing to its podcast. */
    suspend fun requestDownloadWithoutSubscribing(
        feedUrl: String,
        feed: ParsedFeed,
        fallbackArtworkUrl: String?,
        guid: String,
    ) {
        val requested = dao.requestDownloadWithoutSubscribing(
            podcastEntity(feedUrl, feed, fallbackArtworkUrl),
            feed.episodes.map { episodeEntity(it) },
            guid,
        )
        if (!requested) return
        downloads.startDownloads()
        // The episode joins the queue, so its podcast's cover is needed too.
        val podcast = dao.podcastByFeedUrl(feedUrl)
        if (podcast != null && podcast.coverPath == null) refreshPodcastCover(podcast.id)
    }

    /**
     * Saves the podcast's cover on the device, or replaces the saved one if it changed. The previous cover stays
     * until the new one is saved; failures keep it.
     */
    suspend fun refreshPodcastCover(podcastId: Long) {
        val podcast = dao.podcastById(podcastId) ?: return
        val artworkUrl = podcast.artworkUrl ?: return
        val current = podcast.coverPath?.let { File(it) }
        val saved = covers.save(artworkUrl, PODCAST_COVER_PREFIX + podcastId, current) ?: return
        if (dao.podcastById(podcastId) == null) {
            // Unsubscribed while the cover downloaded.
            covers.delete(listOf(saved.path))
            return
        }
        dao.setPodcastCoverPath(podcastId, saved.path)
        if (current != null) covers.delete(listOf(current.path))
    }

    /** Cancel all downloads: clears every waiting download. The caller stops the running download. */
    suspend fun clearPendingDownloads() {
        dao.clearPendingDownloads()
    }

    /** Debug menu only: makes the episode look downloaded without a real file. */
    suspend fun setFakeDownloaded(episodeId: Long, downloaded: Boolean) {
        dao.setFilePath(episodeId, if (downloaded) "debug-fake-download" else null)
    }

    /** Removes the podcast, its episodes, their downloaded files and the saved covers. */
    suspend fun unsubscribe(podcastId: Long) {
        val files = dao.filePathsOf(podcastId)
        val coverFiles = dao.episodeCoverPathsOf(podcastId) + listOfNotNull(dao.podcastById(podcastId)?.coverPath)
        dao.deletePodcast(podcastId)
        withContext(Dispatchers.IO) { files.forEach { File(it).delete() } }
        covers.delete(coverFiles)
    }

    /** Debug menu only: adds a podcast whose feed update failed, as if its feed URL stopped working. */
    suspend fun addBrokenFeedPodcast() {
        val id = System.currentTimeMillis()
        val podcast = PodcastEntity(
            feedUrl = "https://debug.invalid/broken-feed-$id.xml",
            title = "Broken feed $id",
            author = "",
            description = "",
            artworkUrl = null,
            feedUpdateFailed = true,
        )
        dao.subscribe(podcast, emptyList(), downloadCount = 0)
    }

    /** Debug menu only. */
    suspend fun markAllDownloadsFailed() {
        dao.markAllDownloadsFailed()
    }

    /** Debug menu only. */
    suspend fun clearAllErrors() {
        dao.clearAllErrors()
    }

    /** Throws IOException on network failure, JSONException on an unreadable response. */
    suspend fun search(term: String): List<SearchResult> = withContext(Dispatchers.IO) {
        get(ItunesSearchParser.searchUrl(term)) { response ->
            ItunesSearchParser.parse(responseBody(response).string())
        }
    }

    /** Throws IOException on network failure, XmlPullParserException on an unreadable feed. */
    suspend fun fetchFeed(feedUrl: String): ParsedFeed = withContext(Dispatchers.IO) {
        get(feedUrl) { response ->
            responseBody(response).byteStream().use { RssParser.parse(Xml.newPullParser(), it) }
        }
    }

    /**
     * Stores the podcast and all its episodes, all as not played, and downloads the newest ones.
     * [fallbackArtworkUrl] is used when the feed has no artwork. Does nothing when already subscribed.
     */
    suspend fun subscribe(feedUrl: String, feed: ParsedFeed, fallbackArtworkUrl: String?) {
        val subscribed = dao.subscribe(
            podcastEntity(feedUrl, feed, fallbackArtworkUrl),
            feed.episodes.map { episodeEntity(it) },
            NEW_SUBSCRIPTION_DOWNLOADS,
        )
        if (!subscribed) return
        downloads.startDownloads()
        dao.podcastByFeedUrl(feedUrl)?.let { refreshPodcastCover(it.id) }
    }

    // Used by the download worker.

    suspend fun subscribedPodcasts(): List<PodcastEntity> = dao.subscribedPodcasts()

    suspend fun clearEpisodeDownloadFailures() {
        dao.clearEpisodeDownloadFailures()
    }

    suspend fun nextPendingDownload(): EpisodeEntity? = dao.nextPendingDownload()

    suspend fun pendingDownloadCount(): Int = dao.pendingDownloadCount()

    suspend fun podcastTitle(podcastId: Long): String = dao.podcastById(podcastId)?.title ?: ""

    /**
     * Stores new episodes from the podcast's feed and marks them for download, and refreshes the podcast's cover;
     * records whether the update failed. Returns false when it failed.
     */
    suspend fun refreshFeed(podcast: PodcastEntity): Boolean {
        val feed = try {
            fetchFeed(podcast.feedUrl)
        } catch (e: IOException) {
            null
        } catch (e: XmlPullParserException) {
            null
        } catch (e: IllegalArgumentException) {
            // OkHttp rejects URLs that aren't http or https.
            null
        }
        if (feed == null) {
            dao.setFeedUpdateFailed(podcast.id, true)
            return false
        }
        dao.addRefreshedEpisodes(podcast.id, feed.episodes.map { episodeEntity(it) })
        dao.setFeedUpdateFailed(podcast.id, false)
        val artworkUrl = feed.artworkUrl
        if (artworkUrl != null && artworkUrl != podcast.artworkUrl) dao.setPodcastArtworkUrl(podcast.id, artworkUrl)
        refreshPodcastCover(podcast.id)
        return true
    }

    /**
     * Downloads the episode's audio file, reporting progress in percent (null when the size isn't known). A failure
     * is recorded on the episode and its podcast instead of being thrown.
     */
    suspend fun download(episode: EpisodeEntity, onProgress: suspend (Int?) -> Unit) {
        val file = File(episodesDirectory, episode.id.toString() + DownloadRules.fileExtension(episode.audioUrl))
        val partialFile = File(episodesDirectory, episode.id.toString() + PARTIAL_FILE_EXTENSION)
        val succeeded = try {
            withContext(Dispatchers.IO) { downloadTo(episode.audioUrl, partialFile, file, onProgress) }
            true
        } catch (e: CancellationException) {
            // Downloads were cancelled: drop the partly downloaded file.
            partialFile.delete()
            throw e
        } catch (e: IOException) {
            false
        } catch (e: IllegalArgumentException) {
            // OkHttp rejects URLs that aren't http or https.
            false
        }
        if (succeeded) {
            dao.setDownloaded(episode.id, file.absolutePath)
            dao.setPodcastDownloadFailed(episode.podcastId, false)
            // The episode's own cover is saved with it; without one it shows the podcast's.
            val artworkUrl = episode.artworkUrl
            if (artworkUrl != null) {
                covers.save(artworkUrl, EPISODE_COVER_PREFIX + episode.id, current = null)
                    ?.let { dao.setEpisodeCoverPath(episode.id, it.path) }
            }
        } else {
            withContext(Dispatchers.IO) { partialFile.delete() }
            dao.setEpisodeDownloadFailed(episode.id)
            dao.setPodcastDownloadFailed(episode.podcastId, true)
        }
    }

    // Writes to a partial file first so an interrupted download never looks complete.
    private suspend fun downloadTo(url: String, partialFile: File, file: File, onProgress: suspend (Int?) -> Unit) {
        episodesDirectory.mkdirs()
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            val body = responseBody(response)
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            body.byteStream().use { input ->
                partialFile.outputStream().use { output ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        onProgress(DownloadRules.percent(downloadedBytes, totalBytes))
                    }
                }
            }
        }
        if (!partialFile.renameTo(file)) throw IOException("Can't rename $partialFile to $file")
    }

    private fun podcastEntity(feedUrl: String, feed: ParsedFeed, fallbackArtworkUrl: String?) = PodcastEntity(
        feedUrl = feedUrl,
        title = feed.title,
        author = feed.author,
        description = feed.description,
        artworkUrl = feed.artworkUrl ?: fallbackArtworkUrl,
    )

    /** The podcast id is filled in when the episode is stored. */
    private fun episodeEntity(episode: ParsedEpisode) = EpisodeEntity(
        podcastId = 0,
        guid = episode.guid,
        title = episode.title,
        publishedAt = episode.publishedAt,
        durationSeconds = episode.durationSeconds,
        audioUrl = episode.audioUrl,
        artworkUrl = episode.artworkUrl,
    )

    private fun <T> get(url: String, read: (Response) -> T): T {
        val request = Request.Builder().url(url).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            return read(response)
        }
    }

    private fun responseBody(response: Response) =
        response.body ?: throw IOException("Empty response from ${response.request.url}")
}
