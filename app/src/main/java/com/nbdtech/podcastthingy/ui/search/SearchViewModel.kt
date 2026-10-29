package com.nbdtech.podcastthingy.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.feed.ParsedFeed
import com.nbdtech.podcastthingy.data.search.SearchResult
import kotlinx.coroutines.Job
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
    data class Loaded(val feed: ParsedFeed) : FeedState
}

data class DetailState(val result: SearchResult, val feed: FeedState)

class SearchViewModel(private val repository: PodcastRepository) : ViewModel() {

    private companion object {
        const val STOP_SHARING_DELAY_MS = 5_000L
    }

    var query by mutableStateOf("")
    var results: ResultsState by mutableStateOf(ResultsState.Idle)
        private set

    /** The podcast open in the detail view, or null when the results list is showing. */
    var detail: DetailState? by mutableStateOf(null)
        private set

    val subscribedFeedUrls: StateFlow<Set<String>> = repository.subscribedFeedUrls
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_SHARING_DELAY_MS), emptySet())

    private var searchJob: Job? = null
    private var feedJob: Job? = null

    fun search() {
        val term = query.trim()
        if (term.isEmpty()) return
        searchJob?.cancel()
        results = ResultsState.Loading
        searchJob = viewModelScope.launch {
            results = try {
                ResultsState.Loaded(repository.search(term))
            } catch (e: IOException) {
                ResultsState.Error
            } catch (e: JSONException) {
                ResultsState.Error
            }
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
            repository.subscribe(current.result.feedUrl, feed, current.result.artworkUrl)
        }
    }

    private fun loadFeed(result: SearchResult) {
        feedJob?.cancel()
        feedJob = viewModelScope.launch {
            val feed = try {
                FeedState.Loaded(repository.fetchFeed(result.feedUrl))
            } catch (e: IOException) {
                FeedState.Error
            } catch (e: XmlPullParserException) {
                FeedState.Error
            }
            if (detail?.result == result) detail = DetailState(result, feed)
        }
    }
}
