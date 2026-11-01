package com.nbdtech.podcastthingy.data.queue

/**
 * The queue as kept across restarts: [queue] in playback order, its first episode the current one, and [played],
 * the last few played episodes Previous goes back through, most recent last.
 */
data class QueueState(val queue: List<Long>, val played: List<Long>)

/**
 * How each action changes the queue (spec: Queue). The queue keeps its order between actions; only new downloads
 * recalculate it from the ordering rules ([QueueOrder]).
 */
object QueueEdits {

    /** How many played episodes Previous can go back through. */
    const val PLAYED_LIST_SIZE = 3

    /** [episodeId] is the episode Previous plays, or null when there's nothing to go back to. */
    data class PreviousResult(val episodeId: Long?, val state: QueueState)

    /**
     * The queued episodes ([items]) in the [stored] order. Episodes not in it yet go last, in the rules' order; an
     * action that adds an episode to the queue stores where it goes, so this only happens until that's stored.
     */
    fun arrange(stored: List<Long>, items: List<QueueItem>, spacing: Int): List<Long> {
        val queued = items.map { it.id }.toSet()
        val known = stored.filter { it in queued }
        val knownSet = known.toSet()
        return known + QueueOrder.order(items.filter { it.id !in knownSet }, spacing, currentEpisodeId = null)
    }

    /** New episodes downloaded: the order is recalculated from the rules, the current episode staying first. */
    fun recalculate(queue: List<Long>, items: List<QueueItem>, spacing: Int): List<Long> =
        QueueOrder.order(items, spacing, currentEpisodeId = queue.firstOrNull())

    /** Played to the end or not interested: the episode leaves the queue and goes into the played list. */
    fun finish(state: QueueState, episodeId: Long): QueueState =
        QueueState(state.queue - episodeId, addToPlayed(state.played, episodeId))

    /**
     * Next: the current episode is pushed down [pushDown] places and goes into the played list. Null, changing
     * nothing, when it's the only episode, or isn't the current one.
     */
    fun next(state: QueueState, currentEpisodeId: Long, pushDown: Int): QueueState? {
        if (state.queue.size < 2 || state.queue.first() != currentEpisodeId) return null
        val rest = state.queue.drop(1)
        return QueueState(insert(rest, currentEpisodeId, pushDown), addToPlayed(state.played, currentEpisodeId))
    }

    /**
     * Previous: the last played episode still on the device ([onDevice]) comes out of the played list and becomes
     * the first in the queue. Episodes no longer on the device, and the current one, are dropped from the list.
     */
    fun previous(state: QueueState, onDevice: Set<Long>): PreviousResult {
        val current = state.queue.firstOrNull()
        val played = state.played.filter { it in onDevice && it != current }
        val episodeId = played.lastOrNull() ?: return PreviousResult(null, state.copy(played = played))
        return PreviousResult(episodeId, QueueState(moveToTop(state.queue, episodeId), played.dropLast(1)))
    }

    /**
     * Playing a chosen episode: it becomes the first in the queue (inserted there if it wasn't queued), and the
     * current episode, now second, goes into the played list.
     */
    fun play(state: QueueState, episodeId: Long): QueueState {
        val current = state.queue.firstOrNull()
        if (current == episodeId) return state
        val played = if (current == null) state.played else addToPlayed(state.played, current)
        return QueueState(moveToTop(state.queue, episodeId), played)
    }

    /** Marked as not played: the episode goes to the end of the queue. */
    fun addToEnd(queue: List<Long>, episodeId: Long): List<Long> = queue - episodeId + episodeId

    /** The episode at [position] (or last, if the queue is shorter), as when undoing its removal. */
    fun insert(queue: List<Long>, episodeId: Long, position: Int): List<Long> {
        val ids = (queue - episodeId).toMutableList()
        ids.add(position.coerceIn(0, ids.size), episodeId)
        return ids
    }

    private fun moveToTop(queue: List<Long>, episodeId: Long): List<Long> = listOf(episodeId) + (queue - episodeId)

    // Each episode once, the newest last, keeping the last [PLAYED_LIST_SIZE].
    private fun addToPlayed(played: List<Long>, episodeId: Long): List<Long> =
        (played - episodeId + episodeId).takeLast(PLAYED_LIST_SIZE)
}
