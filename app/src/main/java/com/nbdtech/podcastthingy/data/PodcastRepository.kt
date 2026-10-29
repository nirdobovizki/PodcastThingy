package com.nbdtech.podcastthingy.data

import android.util.Xml
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.db.PodcastDao
import com.nbdtech.podcastthingy.data.db.PodcastEntity
import com.nbdtech.podcastthingy.data.db.PodcastListItem
import com.nbdtech.podcastthingy.data.feed.ParsedFeed
import com.nbdtech.podcastthingy.data.feed.RssParser
import com.nbdtech.podcastthingy.data.search.ItunesSearchParser
import com.nbdtech.podcastthingy.data.search.SearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

class PodcastRepository(private val dao: PodcastDao, private val http: OkHttpClient) {

    val podcasts: Flow<List<PodcastEntity>> = dao.observePodcasts()

    val podcastList: Flow<List<PodcastListItem>> = dao.observePodcastList()

    val subscribedFeedUrls: Flow<Set<String>> = dao.observeFeedUrls().map { it.toSet() }

    /** Emits null when the podcast doesn't exist, for example after unsubscribing. */
    fun podcast(podcastId: Long): Flow<PodcastEntity?> = dao.observePodcast(podcastId)

    /** Newest first. */
    fun episodes(podcastId: Long): Flow<List<EpisodeEntity>> = dao.observeEpisodes(podcastId)

    suspend fun setPlayed(episodeId: Long, played: Boolean) {
        dao.setPlayed(episodeId, played)
    }

    /** Debug menu only: makes the episode look downloaded without a real file, until step 6. */
    suspend fun setFakeDownloaded(episodeId: Long, downloaded: Boolean) {
        dao.setFilePath(episodeId, if (downloaded) "debug-fake-download" else null)
    }

    /** Removes the podcast and its episodes. */
    suspend fun unsubscribe(podcastId: Long) {
        dao.deletePodcast(podcastId)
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
        dao.insertPodcastWithEpisodes(podcast, emptyList())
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
     * Stores the podcast and all its episodes, all as not played. [fallbackArtworkUrl] is used when the feed has no
     * artwork. Does nothing when already subscribed.
     */
    suspend fun subscribe(feedUrl: String, feed: ParsedFeed, fallbackArtworkUrl: String?) {
        val podcast = PodcastEntity(
            feedUrl = feedUrl,
            title = feed.title,
            author = feed.author,
            description = feed.description,
            artworkUrl = feed.artworkUrl ?: fallbackArtworkUrl,
        )
        val episodes = feed.episodes.map {
            EpisodeEntity(
                podcastId = 0,
                guid = it.guid,
                title = it.title,
                publishedAt = it.publishedAt,
                durationSeconds = it.durationSeconds,
                audioUrl = it.audioUrl,
            )
        }
        dao.insertPodcastWithEpisodes(podcast, episodes)
    }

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
