package com.nbdtech.podcastthingy.data.queue

/** What the queue ordering needs to know about a queued episode. */
data class QueueItem(val id: Long, val podcastId: Long, val publishedAt: Long?)

// The queue's order is recalculated from these rules whenever it changes:
// 1. Oldest to newest (episodes without a date last).
// 2. Same-podcast spacing: an episode isn't placed within [spacing] slots of the previous episode of its podcast;
//    the newer episode moves down instead. When no podcast fits (only 1 or 2 podcasts left), the podcast placed
//    longest ago goes next, so 2 podcasts alternate and 1 stays together.
// 3. Skipped episodes are pushed down [pushDown] places below the top (Next only skips the episode on top), in the
//    order they were skipped, ignoring spacing.
// 4. The current episode is pinned at the top (spacing counts it). When the rules already put it on top, pinning
//    changes nothing; this keeps a skipped episode where Next put it once the following episode is playing.
object QueueOrder {

    fun order(
        items: List<QueueItem>,
        spacing: Int,
        currentEpisodeId: Long?,
        skippedEpisodeIds: List<Long>,
        pushDown: Int,
    ): List<Long> {
        val current = items.firstOrNull { it.id == currentEpisodeId }
        val unpinned = applySkips(spacedOrder(items, first = null, spacing), skippedEpisodeIds, current, pushDown)
        if (current == null || unpinned.firstOrNull() == current.id) return unpinned
        return applySkips(spacedOrder(items, first = current, spacing), skippedEpisodeIds, current, pushDown)
    }

    // Rules 1 and 2, with [first] (if any) placed first and counted for spacing.
    private fun spacedOrder(items: List<QueueItem>, first: QueueItem?, spacing: Int): List<Long> {
        val remaining = items
            .sortedWith(compareBy<QueueItem> { it.publishedAt == null }.thenBy { it.publishedAt }.thenBy { it.id })
            .toMutableList()
        val placed = mutableListOf<QueueItem>()
        if (first != null) {
            remaining.remove(first)
            placed.add(first)
        }
        while (remaining.isNotEmpty()) {
            val recentPodcasts = placed.takeLast(spacing - 1).map { it.podcastId }.toSet()
            val next = remaining.firstOrNull { it.podcastId !in recentPodcasts } ?: leastRecentPodcast(remaining, placed)
            remaining.remove(next)
            placed.add(next)
        }
        return placed.map { it.id }
    }

    // Rule 3; the current episode is never pushed down. A skipped episode goes [pushDown] places below the top, where
    // it was when skipped, wherever the plain rules would place it.
    private fun applySkips(
        order: List<Long>,
        skippedEpisodeIds: List<Long>,
        current: QueueItem?,
        pushDown: Int,
    ): List<Long> {
        val ids = order.toMutableList()
        for (skippedId in skippedEpisodeIds) {
            if (skippedId == current?.id) continue
            val index = ids.indexOf(skippedId)
            if (index < 0) continue
            ids.removeAt(index)
            ids.add(minOf(pushDown, ids.size), skippedId)
        }
        return ids
    }

    /** The oldest remaining episode of the podcast whose last placed episode is furthest back. */
    private fun leastRecentPodcast(remaining: List<QueueItem>, placed: List<QueueItem>): QueueItem =
        remaining.minBy { item -> placed.indexOfLast { it.podcastId == item.podcastId } }
}
