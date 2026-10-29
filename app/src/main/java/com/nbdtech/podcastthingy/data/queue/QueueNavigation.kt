package com.nbdtech.podcastthingy.data.queue

/** What playing next, previous or after an episode leaves the queue, given the queue's ordering rules. */
object QueueNavigation {

    /** How many earlier episodes Previous can go back through. */
    const val HISTORY_SIZE = 50

    /** [nextEpisodeId] is null when nothing else is queued; [skipped] is the new list of skipped episodes. */
    data class NextResult(val nextEpisodeId: Long?, val skipped: List<Long>)

    /** [previousEpisodeId] is null when there's nothing to go back to; [history] is what's left of the history. */
    data class PreviousResult(val previousEpisodeId: Long?, val history: List<Long>)

    /** Next: the current episode stays in the queue, pushed down, and the episode then on top plays. */
    fun next(
        items: List<QueueItem>,
        currentEpisodeId: Long,
        skipped: List<Long>,
        spacing: Int,
        pushDown: Int,
    ): NextResult {
        val newSkipped = skipped.filter { it != currentEpisodeId } + currentEpisodeId
        val order = QueueOrder.order(items, spacing, currentEpisodeId = null, newSkipped, pushDown)
        return NextResult(order.firstOrNull { it != currentEpisodeId }, newSkipped)
    }

    /**
     * After the current episode finishes (or not interested): the episode that plays next, which is the one the
     * queue showed right after it. [items] still includes the finished episode, so spacing counts it.
     */
    fun afterFinishing(
        items: List<QueueItem>,
        finishedEpisodeId: Long,
        skipped: List<Long>,
        spacing: Int,
        pushDown: Int,
    ): Long? {
        val order = QueueOrder.order(items, spacing, finishedEpisodeId, skipped, pushDown)
        return order.firstOrNull { it != finishedEpisodeId }
    }

    /**
     * Previous: the most recently played episode still on the device ([available]), other than the current one.
     * Episodes passed over are dropped from the history.
     */
    fun previous(history: List<Long>, currentEpisodeId: Long?, available: Set<Long>): PreviousResult {
        val remaining = history.toMutableList()
        while (remaining.isNotEmpty()) {
            val episodeId = remaining.removeAt(remaining.lastIndex)
            if (episodeId != currentEpisodeId && episodeId in available) return PreviousResult(episodeId, remaining)
        }
        return PreviousResult(null, emptyList())
    }

    /** Records [episodeId] as the most recently played, keeping each episode once. */
    fun addToHistory(history: List<Long>, episodeId: Long): List<Long> =
        (history.filter { it != episodeId } + episodeId).takeLast(HISTORY_SIZE)
}
