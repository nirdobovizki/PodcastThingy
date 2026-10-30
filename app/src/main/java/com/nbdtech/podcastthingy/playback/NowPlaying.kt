package com.nbdtech.podcastthingy.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the playback service's player has loaded, and whether it's playing. [episodeId] is null when nothing is. */
data class NowPlayingState(val episodeId: Long?, val isPlaying: Boolean)

// Set by the playback service, for things outside the UI that follow playback (the home screen widget).
class NowPlaying {
    private val mutableState = MutableStateFlow(NowPlayingState(episodeId = null, isPlaying = false))
    val state: StateFlow<NowPlayingState> = mutableState.asStateFlow()

    fun update(state: NowPlayingState) {
        mutableState.value = state
    }
}
