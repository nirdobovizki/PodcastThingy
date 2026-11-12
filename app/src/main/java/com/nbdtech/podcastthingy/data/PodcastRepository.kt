package com.nbdtech.podcastthingy.data

import android.util.Xml
import com.nbdtech.podcastthingy.data.backup.Backup
import com.nbdtech.podcastthingy.data.backup.BackupEpisode
import com.nbdtech.podcastthingy.data.backup.BackupPodcast
import com.nbdtech.podcastthingy.data.backup.RestorePlan
import com.nbdtech.podcastthingy.data.backup.StoredEpisode
import com.nbdtech.podcastthingy.data.covers.CoverStore
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.db.PodcastDao
import com.nbdtech.podcastthingy.data.db.PodcastEntity
import com.nbdtech.podcastthingy.data.db.PodcastListItem
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.download.DebugOverrides
import com.nbdtech.podcastthingy.data.download.DownloadRules
import com.nbdtech.podcastthingy.data.download.DownloadStarter
import com.nbdtech.podcastthingy.data.download.PlayedEpisode
import com.nbdtech.podcastthingy.data.download.StopDownload
import com.nbdtech.podcastthingy.data.loudness.EpisodeLoudness
import com.nbdtech.podcastthingy.data.settings.SettingsPrefs
import com.nbdtech.podcastthingy.data.feed.ParsedEpisode
import com.nbdtech.podcastthingy.data.feed.ParsedFeed
import com.nbdtech.podcastthingy.data.feed.RssParser
import com.nbdtech.podcastthingy.data.feed.SamePodcast
import com.nbdtech.podcastthingy.data.queue.QueueEdits
import com.nbdtech.podcastthingy.data.queue.QueueItem
import com.nbdtech.podcastthingy.data.queue.QueueState
import com.nbdtech.podcastthingy.data.search.ItunesSearchParser
import com.nbdtech.podcastthingy.data.search.SearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.nbdtech.podcastthingy.playback.PlaybackPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.xmlpull.v1.XmlPullParserException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.ZonedDateTime

/** [episodesDirectory] is where downloaded episode files are kept. [scope] is what the shared [queue] runs in. */
class PodcastRepository(
    private val dao: PodcastDao,
    private val http: OkHttpClient,
    private val episodesDirectory: File,
    private val covers: CoverStore,
    private val downloads: DownloadStarter,
    private val playbackPrefs: PlaybackPrefs,
    private val settingsPrefs: SettingsPrefs,
    private val scope: CoroutineScope,
) {

    private companion object {
        const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
        const val BYTES_PER_GIGABYTE = 1024L * 1024 * 1024
        const val HEADER_RANGE = "Range"
        const val HEADER_IF_RANGE = "If-Range"
        const val HEADER_ETAG = "ETag"
        const val HEADER_LAST_MODIFIED = "Last-Modified"
        const val RANGE_FROM_PREFIX = "bytes="
        const val RANGE_TO_END = "-"
        const val PODCAST_COVER_PREFIX = "podcast-"
        const val EPISODE_COVER_PREFIX = "episode-"

        // How much of an episode its loudness is measured from: a few seconds of decoding on a phone.
        const val LOUDNESS_ESTIMATE_SECONDS = 180.0
    }

    // Changes to the queue's order and the played list happen one at a time, each from the latest of both.
    private val queueEdits = Mutex()

    /** Subscribed podcasts only. */
    val podcasts: Flow<List<PodcastEntity>> = dao.observePodcasts()

    val podcastList: Flow<List<PodcastListItem>> = dao.observePodcastList()

    val subscribedFeedUrls: Flow<Set<String>> = dao.observeFeedUrls().map { it.toSet() }

    /**
     * The queue in its stored order (spec: Queue), the current episode first. A queued episode whose file is missing
     * leaves the queue, except the one on top: the Player shows it with an error instead.
     *
     * Worked out once for everything that follows it (the screens, the widget, the playback service, the car), not
     * once for each: it changes every few seconds while playing, with the saved position. Nothing is kept once
     * nobody follows it, so reading it later gets it fresh.
     */
    val queue: Flow<List<QueueEpisode>> = combine(
        dao.observeQueueEpisodes(),
        playbackPrefs.queue,
        settingsPrefs.settings,
    ) { episodes, stored, settings ->
        val byId = episodes.associateBy { it.episode.id }
        val order = QueueEdits.arrange(stored, queueItems(episodes), settings.queueSpacing)
        val ordered = order.map { id -> byId.getValue(id) }
        removeMissingFiles(ordered.drop(1))
        ordered
    }.shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    /** The episode the Player shows: the queue's top, which is the current episode while it's queued. */
    val playerEpisode: Flow<QueueEpisode?> = queue.map { it.firstOrNull() }

    /** One episode with its podcast's title and cover, or null when it doesn't exist. */
    suspend fun episodeWithPodcast(episodeId: Long): QueueEpisode? = dao.episodeWithPodcast(episodeId)

    /**
     * Where playback of the episode stopped; it resumes there. Not saved for an episode already finished: it's still
     * in the player, pausing, while the next one gets ready.
     */
    suspend fun savePosition(episodeId: Long, positionMs: Long) {
        dao.savePositionUnlessPlayed(episodeId, positionMs)
    }

    /**
     * Next: [currentEpisodeId] stays queued but is pushed down. Returns the episode to play, or null, changing
     * nothing, when it's the only episode in the queue (or no longer the current one).
     */
    suspend fun skipToNext(currentEpisodeId: Long): Long? = queueEdits.withLock {
        val result = QueueEdits.next(queueState(), currentEpisodeId, settingsPrefs.settings.first().skipPushDown)
            ?: return null
        playbackPrefs.setQueue(result.queue, result.played)
        result.queue.first()
    }

    /**
     * The episode played to the end ([playedToEnd]), or the user isn't interested: it's marked played and leaves
     * the queue. Returns the episode to play next, now the first in the queue, or null when the queue is empty.
     */
    suspend fun finishEpisode(episodeId: Long, playedToEnd: Boolean): Long? = queueEdits.withLock {
        val result = QueueEdits.finish(queueState(), episodeId)
        // Marked played before the stored order drops it: an episode missing from the stored order would show last.
        dao.setPlayed(episodeId, true, System.currentTimeMillis())
        // Previous starts it again from the beginning; not interested keeps where it stopped.
        if (playedToEnd) dao.savePosition(episodeId, 0)
        playbackPrefs.setQueue(result.queue, result.played)
        result.queue.firstOrNull()
    }

    /**
     * Previous: the most recently played episode still on the device becomes the first in the queue. It's marked
     * not played if it was played, so it rejoins the queue. Returns null when there's nothing to go back to.
     */
    suspend fun previousEpisode(): Long? = queueEdits.withLock {
        val available = dao.downloadedEpisodeIds().toSet()
        val result = QueueEdits.previous(queueState(), available)
        // Stored before it's marked not played, so it rejoins the queue on top.
        playbackPrefs.setQueue(result.state.queue, result.state.played)
        val previousEpisodeId = result.episodeId ?: return null
        dao.setPlayed(previousEpisodeId, false, playedAt = null)
        previousEpisodeId
    }

    /**
     * Playing a chosen episode: it becomes the first in the queue. The episode it replaces, now second, goes into
     * the played list Previous uses, unless [addReplacedToPlayed] is false.
     */
    suspend fun makeCurrent(episodeId: Long, addReplacedToPlayed: Boolean) = queueEdits.withLock {
        val state = queueState()
        val played = QueueEdits.play(state, episodeId)
        val result = if (addReplacedToPlayed) played else played.copy(played = state.played)
        if (result != state) playbackPrefs.setQueue(result.queue, result.played)
    }

    // The queue as it is now, and the played list.
    private suspend fun queueState(): QueueState {
        val items = queueItems(dao.observeQueueEpisodes().first())
        val queue = QueueEdits.arrange(playbackPrefs.queue.first(), items, settingsPrefs.settings.first().queueSpacing)
        return QueueState(queue, playbackPrefs.history.first())
    }

    /** "Download again" for an episode whose file is missing. */
    suspend fun downloadAgain(episodeId: Long) {
        dao.clearFilePath(episodeId)
        requestDownload(episodeId)
    }

    private fun queueItems(episodes: List<QueueEpisode>): List<QueueItem> =
        episodes.map { QueueItem(it.episode.id, it.episode.podcastId, it.episode.publishedAt) }

    // A file deleted outside the app: the episode is no longer on the device, so it leaves the queue.
    private suspend fun removeMissingFiles(episodes: List<QueueEpisode>) {
        val missing = withContext(Dispatchers.IO) {
            episodes.filter { item -> item.episode.filePath?.let { !File(it).exists() } ?: false }
        }
        missing.forEach { dao.clearFilePath(it.episode.id) }
    }

    /** Delete from the queue (same as "not interested"): marks the episode as played. */
    suspend fun removeFromQueue(episodeId: Long) {
        dao.setPlayed(episodeId, true, System.currentTimeMillis())
    }

    /** Undo of [removeFromQueue]: the episode goes back to [position], where it was. */
    suspend fun restoreToQueue(episodeId: Long, position: Int) = queueEdits.withLock {
        val state = queueState()
        // Stored before it's marked not played, so it rejoins the queue there.
        playbackPrefs.setQueue(QueueEdits.insert(state.queue, episodeId, position), state.played)
        dao.setPlayed(episodeId, false, playedAt = null)
    }

    /** Mark as not played (Episode List): the episode goes to the end of the queue. */
    suspend fun markNotPlayed(episodeId: Long) = queueEdits.withLock {
        val state = queueState()
        playbackPrefs.setQueue(QueueEdits.addToEnd(state.queue, episodeId), state.played)
        dao.setPlayed(episodeId, false, playedAt = null)
    }

    /** "Skip all queued episodes" on the Podcasts screen. */
    suspend fun skipQueuedEpisodes(podcastId: Long) {
        dao.markQueuedPlayed(podcastId, System.currentTimeMillis())
    }

    /** Emits null when the podcast doesn't exist, for example after unsubscribing. */
    fun podcast(podcastId: Long): Flow<PodcastEntity?> = dao.observePodcast(podcastId)

    /** Newest first. */
    fun episodes(podcastId: Long): Flow<List<EpisodeEntity>> = dao.observeEpisodes(podcastId)

    /** The stored episodes of a feed (empty when nothing is stored), to show download state in Search. */
    fun episodesOfFeed(feedUrl: String): Flow<List<EpisodeEntity>> = dao.observeEpisodesOfFeed(feedUrl)

    suspend fun setPlayed(episodeId: Long, played: Boolean) {
        dao.setPlayed(episodeId, played, if (played) System.currentTimeMillis() else null)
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

    /** Debug menu only: deletes the episode's file but not its record, as if it were deleted outside the app. */
    suspend fun deleteFileForTesting(episodeId: Long) {
        val filePath = dao.episodeWithPodcast(episodeId)?.episode?.filePath ?: return
        withContext(Dispatchers.IO) { File(filePath).delete() }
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
     * The feed URL the podcast is subscribed under: [feedUrl] itself, or the URL of the same podcast subscribed under
     * another address (see [SamePodcast]). Null when it isn't subscribed.
     */
    suspend fun subscribedFeedUrlOf(feedUrl: String, feed: ParsedFeed): String? {
        val podcasts = dao.subscribedPodcasts()
        if (podcasts.any { it.feedUrl == feedUrl }) return feedUrl
        return podcasts
            .filter { SamePodcast.sameTitle(feed.title, it.title) }
            .firstOrNull { SamePodcast.matches(feed, it.title, dao.guidsOf(it.id)) }
            ?.feedUrl
    }

    /**
     * Stores the podcast and all its episodes, all as not played, and downloads the newest ones that aren't too old.
     * [fallbackArtworkUrl] is used when the feed has no artwork. Returns false, doing nothing, when already
     * subscribed, under this or another feed URL.
     */
    suspend fun subscribe(feedUrl: String, feed: ParsedFeed, fallbackArtworkUrl: String?): Boolean {
        if (subscribedFeedUrlOf(feedUrl, feed) != null) return false
        val settings = settingsPrefs.settings.first()
        val subscribed = dao.subscribe(
            podcastEntity(feedUrl, feed, fallbackArtworkUrl),
            feed.episodes.map { episodeEntity(it) },
            settings.episodesOnSubscribe,
            DownloadRules.subscribeCutoff(ZonedDateTime.now(), settings.subscribeMaxAgeMonths),
        )
        if (!subscribed) return false
        downloads.startDownloads()
        dao.podcastByFeedUrl(feedUrl)?.let { refreshPodcastCover(it.id) }
        return true
    }

    /** Everything a backup holds, as things are now. */
    suspend fun backup(): Backup {
        val podcasts = dao.subscribedPodcasts().map { podcast ->
            BackupPodcast(podcast.feedUrl, podcast.title, dao.lastDownloadedGuid(podcast.id))
        }
        return Backup(
            settings = settingsPrefs.settings.first(),
            speed = playbackPrefs.speed.first(),
            podcasts = podcasts,
            episodes = dao.episodesOnDevice(),
        )
    }

    /** Restoring a backup: its settings and playback speed replace the current ones. */
    suspend fun restoreSettings(backup: Backup) {
        settingsPrefs.update { backup.settings }
        playbackPrefs.setSpeed(backup.speed)
    }

    /**
     * Restoring a backup: subscribes to the podcast from its loaded [feed] (unless already subscribed, under any
     * URL) without the usual new-subscription downloads, then downloads what RestorePlan says, given the backup's
     * [onDevice] episodes of this podcast. Returns false when it was already subscribed.
     */
    suspend fun restorePodcast(podcast: BackupPodcast, feed: ParsedFeed, onDevice: List<BackupEpisode>): Boolean {
        val subscribedUrl = subscribedFeedUrlOf(podcast.feedUrl, feed)
        if (subscribedUrl == null) {
            val entity = podcastEntity(podcast.feedUrl, feed, fallbackArtworkUrl = null)
            dao.subscribe(entity, feed.episodes.map { episodeEntity(it) }, downloadCount = 0)
        }
        val stored = dao.podcastByFeedUrl(subscribedUrl ?: podcast.feedUrl)
            ?: throw IllegalStateException("Podcast ${podcast.feedUrl} missing right after subscribing")
        val episodes = dao.episodesOf(stored.id)
        val plan = RestorePlan.create(
            episodes.map { StoredEpisode(it.id, it.guid, it.publishedAt) },
            podcast.lastDownloadedGuid,
            onDevice,
        )
        // Episodes already on this device stay as they are.
        val notOnDevice = episodes.filter { it.filePath == null }.map { it.id }.toSet()
        dao.requestDownloads(plan.download.filter { it in notOnDevice })
        // After requesting, since requesting a download marks the episode as not played.
        for (state in plan.states.filter { it.id in notOnDevice }) {
            dao.setPlayed(state.id, state.played, if (state.played) System.currentTimeMillis() else null)
            dao.savePosition(state.id, state.positionMs)
        }
        downloads.startDownloads()
        if (subscribedUrl == null) refreshPodcastCover(stored.id)
        return subscribedUrl == null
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
            if (DebugOverrides.failNextFeed) {
                DebugOverrides.failNextFeed = false
                throw IOException("Debug menu: failing this feed update")
            }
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
     * is recorded on the episode and its podcast instead of being thrown. A download stopped part way, by the system
     * or by [onProgress] throwing [StopDownload], keeps what it has: the next download of the episode goes on from
     * there when the server can send the rest of the same file.
     */
    suspend fun download(episode: EpisodeEntity, onProgress: suspend (Int?) -> Unit): Boolean {
        val file = File(episodesDirectory, episode.id.toString() + DownloadRules.fileExtension(episode.audioUrl))
        val partialFile = File(episodesDirectory, episode.id.toString() + DownloadRules.PARTIAL_FILE_EXTENSION)
        val resumeFile = File(episodesDirectory, episode.id.toString() + DownloadRules.RESUME_FILE_EXTENSION)
        val succeeded = try {
            if (DebugOverrides.failNextEpisode) {
                DebugOverrides.failNextEpisode = false
                throw IOException("Debug menu: failing this episode download")
            }
            withContext(Dispatchers.IO) { downloadTo(episode.audioUrl, partialFile, resumeFile, file, onProgress) }
            true
        } catch (e: CancellationException) {
            // Cancel all downloads cleared the episode's request first: its partly downloaded file goes. A run the
            // system stopped keeps it, and the episode still waits.
            withContext(NonCancellable) {
                if (dao.isDownloadRequested(episode.id) != true) {
                    partialFile.delete()
                    resumeFile.delete()
                }
            }
            throw e
        } catch (e: IOException) {
            false
        } catch (e: IllegalArgumentException) {
            // OkHttp rejects URLs that aren't http or https.
            false
        }
        if (succeeded) {
            // A new download recalculates the queue's order, the current episode staying first. Stored before the
            // episode joins the queue, so it shows in its place at once.
            queueEdits.withLock {
                val state = queueState()
                val items = queueItems(dao.observeQueueEpisodes().first())
                    .filter { it.id != episode.id } + QueueItem(episode.id, episode.podcastId, episode.publishedAt)
                val spacing = settingsPrefs.settings.first().queueSpacing
                playbackPrefs.setQueue(QueueEdits.recalculate(state.queue, items, spacing), state.played)
                dao.setDownloaded(episode.id, file.absolutePath)
            }
            dao.setPodcastDownloadFailed(episode.podcastId, false)
            // The episode's own cover is saved with it; without one it shows the podcast's.
            val artworkUrl = episode.artworkUrl
            if (artworkUrl != null) {
                covers.save(artworkUrl, EPISODE_COVER_PREFIX + episode.id, current = null)
                    ?.let { dao.setEpisodeCoverPath(episode.id, it.path) }
            }
        } else {
            withContext(Dispatchers.IO) {
                partialFile.delete()
                resumeFile.delete()
            }
            dao.setEpisodeDownloadFailed(episode.id)
            dao.setPodcastDownloadFailed(episode.podcastId, true)
        }
        return succeeded
    }

    /** Deletes the partly downloaded files of episodes that no longer wait to download. */
    suspend fun deleteStalePartialFiles() {
        val pending = dao.requestedDownloadIds().toSet()
        withContext(Dispatchers.IO) {
            val fileNames = episodesDirectory.list()?.toList() ?: emptyList()
            DownloadRules.stalePartialFiles(fileNames, pending).forEach { File(episodesDirectory, it).delete() }
        }
    }

    /** Deletes played episodes from the device, all but the ones played last (Keep played episodes setting). */
    suspend fun deleteOldPlayedEpisodes() {
        val played = dao.playedOnDevice()
        val toDelete = DownloadRules.playedToDelete(
            played.map { PlayedEpisode(it.id, it.playedAt) },
            settingsPrefs.settings.first().playedEpisodesKept,
        ).toSet()
        for (episode in played.filter { it.id in toDelete }) {
            withContext(Dispatchers.IO) {
                episode.filePath?.let { File(it).delete() }
                episode.coverPath?.let { File(it).delete() }
            }
            dao.clearDownload(episode.id)
        }
    }

    /**
     * Measures the loudness of every downloaded episode not measured yet, one at a time, for Normalize volume.
     * Episodes downloaded meanwhile are measured too. A file that can't be measured (unreadable, not audio, or
     * silent) is marked and skipped after. When the platform decoder fails, which can be temporary, the episode is
     * skipped for now and tried again next time, without holding up the others.
     */
    suspend fun measureLoudness() {
        val decoderFailedIds = mutableListOf<Long>()
        while (true) {
            val episode = dao.nextUnmeasuredEpisode(decoderFailedIds) ?: return
            try {
                measureAndSaveLoudness(episode)
            } catch (e: CancellationException) {
                // CancellationException is an IllegalStateException; it mustn't count as a decoder failure.
                throw e
            } catch (e: IllegalStateException) {
                // The platform decoder failed; go on with the others, and try this episode again next time.
                decoderFailedIds.add(episode.id)
            }
        }
    }

    /**
     * The loudness of an episode not measured yet, measured and saved now, for playing it. Null when it can't be
     * measured; the episode then plays as it is.
     */
    suspend fun estimateLoudness(episode: EpisodeEntity): Double? {
        if (episode.loudnessFailed) return null
        return try {
            measureAndSaveLoudness(episode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            // The platform decoder failed; it's tried again next time.
            null
        }
    }

    /**
     * Measures and saves the loudness of an episode right after it downloaded, like [estimateLoudness], so it plays
     * at the normalized volume without waiting for a measurement first.
     */
    suspend fun measureDownloadedLoudness(episodeId: Long) {
        dao.episodeWithPodcast(episodeId)?.let { estimateLoudness(it.episode) }
    }

    // An episode's loudness is measured from its start only (LOUDNESS_ESTIMATE_SECONDS), which is close enough and
    // takes seconds instead of minutes, then saved. A file that can't be measured is marked so it isn't tried again;
    // the decoder's IllegalStateException, which can be temporary, is thrown.
    private suspend fun measureAndSaveLoudness(episode: EpisodeEntity): Double? {
        val filePath = episode.filePath
        val loudness = if (filePath == null) {
            null
        } else {
            try {
                withContext(Dispatchers.Default) { EpisodeLoudness.measure(File(filePath), LOUDNESS_ESTIMATE_SECONDS) }
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                // No decoder for this kind of audio.
                null
            }
        }
        if (loudness != null) dao.setLoudness(episode.id, loudness) else dao.setLoudnessFailed(episode.id)
        return loudness
    }

    /** Below the minimum free space, new episodes aren't downloaded. */
    suspend fun isLowOnSpace(): Boolean {
        val minFreeBytes = settingsPrefs.settings.first().minFreeGigabytes * BYTES_PER_GIGABYTE
        return withContext(Dispatchers.IO) {
            episodesDirectory.mkdirs()
            DebugOverrides.lowSpace || episodesDirectory.usableSpace < minFreeBytes
        }
    }

    // Writes to a partial file first so an interrupted download never looks complete. A partial file left by a
    // download stopped part way is added to, when the server confirms its file is still the one [resumeFile] names
    // and sends only the rest; otherwise the download starts over.
    private suspend fun downloadTo(
        url: String,
        partialFile: File,
        resumeFile: File,
        file: File,
        onProgress: suspend (Int?) -> Unit,
    ) {
        episodesDirectory.mkdirs()
        val validator = if (resumeFile.exists()) resumeFile.readText() else null
        val resume = DownloadRules.resume(partialFile.length(), validator)
        val builder = Request.Builder().url(url)
        if (resume != null) {
            builder.header(HEADER_RANGE, RANGE_FROM_PREFIX + resume.fromByte + RANGE_TO_END)
            builder.header(HEADER_IF_RANGE, resume.validator)
        }
        http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            val body = responseBody(response)
            val startByte = DownloadRules.startByte(resume, response.code)
            val remainingBytes = body.contentLength()
            // Stays unknown when the server doesn't say how much it sends.
            val totalBytes = if (remainingBytes < 0) remainingBytes else startByte + remainingBytes
            if (startByte == 0L) {
                val newValidator =
                    DownloadRules.validator(response.header(HEADER_ETAG), response.header(HEADER_LAST_MODIFIED))
                if (newValidator != null) resumeFile.writeText(newValidator) else resumeFile.delete()
            }
            var downloadedBytes = startByte
            body.byteStream().use { input ->
                FileOutputStream(partialFile, startByte > 0).use { output ->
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
        resumeFile.delete()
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
