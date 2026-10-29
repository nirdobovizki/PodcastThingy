package com.nbdtech.podcastthingy.data.queue

/** What the queue ordering needs to know about a queued episode. */
data class QueueItem(val id: Long, val podcastId: Long, val publishedAt: Long?)

// The queue's order is recalculated from these rules whenever it changes:
// 1. Oldest to newest (episodes without a date last).
// 2. Same-podcast spacing: an episode isn't placed within [spacing] slots of the previous episode of its podcast;
//    the newer episode moves down instead. When no podcast fits (only 1 or 2 podcasts left), the podcast placed
//    longest ago goes next, so 2 podcasts alternate and 1 stays together.
// 3. Skipped episodes are pushed down [pushDown] places, in the order they were skipped, ignoring spacing.
// 4. The current episode is pinned at the top (spacing counts it).
object QueueOrder {

    fun order(
        items: List<QueueItem>,
        spacing: Int,
        currentEpisodeId: Long?,
        skippedEpisodeIds: List<Long>,
        pushDown: Int,
    ): List<Long> {
        val remaining = items
            .sortedWith(compareBy<QueueItem> { it.publishedAt == null }.thenBy { it.publishedAt }.thenBy { it.id })
            .toMutableList()
        val placed = mutableListOf<QueueItem>()
        val current = remaining.firstOrNull { it.id == currentEpisodeId }
        if (current != null) {
            remaining.remove(current)
            placed.add(current)
        }
        while (remaining.isNotEmpty()) {
            val recentPodcasts = placed.takeLast(spacing - 1).map { it.podcastId }.toSet()
            val next = remaining.firstOrNull { it.podcastId !in recentPodcasts } ?: leastRecentPodcast(remaining, placed)
            remaining.remove(next)
            placed.add(next)
        }

        val ids = placed.map { it.id }.toMutableList()
        for (skippedId in skippedEpisodeIds) {
            if (skippedId == current?.id) continue
            val index = ids.indexOf(skippedId)
            if (index < 0) continue
            ids.removeAt(index)
            ids.add(minOf(index + pushDown, ids.size), skippedId)
        }
        return ids
    }

    /** The oldest remaining episode of the podcast whose last placed episode is furthest back. */
    private fun leastRecentPodcast(remaining: List<QueueItem>, placed: List<QueueItem>): QueueItem =
        remaining.minBy { item -> placed.indexOfLast { it.podcastId == item.podcastId } }
}
