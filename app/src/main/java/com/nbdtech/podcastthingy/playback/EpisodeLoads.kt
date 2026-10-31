package com.nbdtech.podcastthingy.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Puts episodes in the player one at a time, the latest request winning. Getting an episode ready can take seconds
 * (estimating its loudness): a request for another episode meanwhile stops that, and a request that waited behind an
 * earlier one is dropped once yet another episode was asked for. Used on the main thread only.
 */
class EpisodeLoads {

    private class Preparing(val episodeId: Long, val job: Job)

    private val mutex = Mutex()
    private var latestEpisodeId: Long? = null
    private var preparing: Preparing? = null

    /** [episodeId] is the episode asked for now; one getting ready for another episode stops. */
    fun request(episodeId: Long) {
        latestEpisodeId = episodeId
        val current = preparing
        if (current != null && current.episodeId != episodeId) current.job.cancel()
    }

    /** Whether [episodeId] is still the episode asked for last. */
    fun isLatest(episodeId: Long): Boolean = latestEpisodeId == episodeId

    /**
     * Requests [episodeId] and runs [block] for it once earlier loads are done. Returns null, without finishing
     * [block] or without running it, when another episode was asked for meanwhile.
     */
    suspend fun <T> run(episodeId: Long, block: suspend () -> T): T? {
        request(episodeId)
        return mutex.withLock {
            if (!isLatest(episodeId)) return@withLock null
            coroutineScope {
                val job = async { block() }
                preparing = Preparing(episodeId, job)
                try {
                    job.await()
                } catch (e: CancellationException) {
                    // Rethrown when the caller itself was cancelled, not just this load.
                    currentCoroutineContext().ensureActive()
                    null
                } finally {
                    preparing = null
                }
            }
        }
    }
}
