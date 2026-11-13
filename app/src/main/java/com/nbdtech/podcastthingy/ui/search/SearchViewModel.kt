package com.nbdtech.podcastthingy.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.feed.ParsedFeed
import com.nbdtech.podcastthingy.data.search.SearchResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONException
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

sealed interface ResultsState {
    data object Idle : ResultsState
    data object Loading : ResultsState
    data object Error : ResultsState
    data class Loaded(val results: List<SearchResult>) : ResultsState
}

sealed interface FeedState {
    data object Loading : FeedState
    data object Error : FeedState
    /** [subscribedFeedUrl] is the URL the podcast is already subscribed under, when it's another URL. */
    data class Loaded(val feed: ParsedFeed, val subscribedFeedUrl: String?) : FeedState
}

data class DetailState(val result: SearchResult, val feed: FeedState) {

    /** The result's feed URL, or the one the same podcast is already subscribed under. */
    val feedUrl: String
        get() = (feed as? FeedState.Loaded)?.subscribedFeedUrl ?: result.feedUrl
}

class SearchViewModel(private val repository: PodcastRepository) : ViewModel() {

    private companion object {
        const val STOP_SHARING_DELAY_MS = 5_000L
        const val INCREMENTAL_SEARCH_DELAY_MS = 250L
    }

    var query by mutableStateOf("")
        private set
    var results: ResultsState by mutableStateOf(ResultsState.Idle)
        private set

    /** The podcast open in the detail view, or null when the results list is showing. */
    var detail: DetailState? by mutableStateOf(null)
        private set

    val subscribedFeedUrls: StateFlow<Set<String>> = repository.subscribedFeedUrls
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_SHARING_DELAY_MS), emptySet())

    private var searchJob: Job? = null
    private var feedJob: Job? = null

    /** Searches once the user pauses typing. */
    fun updateQuery(text: String) {
        query = text
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(INCREMENTAL_SEARCH_DELAY_MS)
            runSearch(text.trim())
        }
    }

    /** Searches immediately. An empty query clears the results. */
    fun search() {
        searchJob?.cancel()
        val term = query.trim()
        searchJob = viewModelScope.launch { runSearch(term) }
    }

    private suspend fun runSearch(term: String) {
        if (term.isEmpty()) {
            results = ResultsState.Idle
            return
        }
        results = ResultsState.Loading
        results = try {
            ResultsState.Loaded(repository.search(term))
        } catch (e: IOException) {
            ResultsState.Error
        } catch (e: JSONException) {
            ResultsState.Error
        }
    }

    fun open(result: SearchResult) {
        detail = DetailState(result, FeedState.Loading)
        loadFeed(result)
    }

    fun retryFeed() {
        val current = detail ?: return
        detail = current.copy(feed = FeedState.Loading)
        loadFeed(current.result)
    }

    fun closeDetail() {
        feedJob?.cancel()
        detail = null
    }

    fun subscribe() {
        val current = detail ?: return
        val feed = (current.feed as? FeedState.Loaded)?.feed ?: return
        viewModelScope.launch {
            repository.subscribe(current.feedUrl, feed, current.result.artworkUrl)
        }
    }

    /** The feed's episodes stored on this device, to show which are downloaded or downloading. */
    fun storedEpisodes(feedUrl: String): Flow<List<EpisodeEntity>> = repository.episodesOfFeed(feedUrl)

    /** Downloads one episode of the open podcast without subscribing. */
    fun downloadEpisode(guid: String) {
        val current = detail ?: return
        val feed = (current.feed as? FeedState.Loaded)?.feed ?: return
        viewModelScope.launch {
            repository.requestDownloadWithoutSubscribing(current.feedUrl, feed, current.result.artworkUrl, guid)
        }
    }

    private fun loadFeed(result: SearchResult) {
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            val feed = try {
                val parsed = repository.fetchFeed(result.feedUrl)
                FeedState.Loaded(parsed, repository.subscribedFeedUrlOf(result.feedUrl, parsed))
            } catch (e: IOException) {
                FeedState.Error
            } catch (e: XmlPullParserException) {
                FeedState.Error
            } catch (e: IllegalArgumentException) {
                // OkHttp rejects URLs that aren't http or https.
                FeedState.Error
            }
            if (detail?.result == result) detail = DetailState(result, feed)
        }
    }
}
