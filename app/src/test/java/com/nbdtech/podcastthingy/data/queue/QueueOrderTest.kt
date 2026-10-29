package com.nbdtech.podcastthingy.data.queue

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueOrderTest {

    // Episodes are named "<podcast letter><number>", e.g. "A2" is podcast A's second episode.
    private val names = mutableMapOf<Long, String>()

    /** Queue items for the named episodes, given oldest first. */
    private fun queue(vararg oldestFirst: String): List<QueueItem> =
        oldestFirst.mapIndexed { index, name ->
            val id = index + 1L
            names[id] = name
            QueueItem(id = id, podcastId = name[0].code.toLong(), publishedAt = index * 1000L)
        }

    private fun order(
        items: List<QueueItem>,
        spacing: Int = 3,
        currentEpisode: String? = null,
        skipped: List<String> = emptyList(),
        pushDown: Int = 3,
    ): List<String> {
        val ids = names.entries.associate { (id, name) -> name to id }
        val result = QueueOrder.order(
            items = items,
            spacing = spacing,
            currentEpisodeId = currentEpisode?.let { ids.getValue(it) },
            skippedEpisodeIds = skipped.map { ids.getValue(it) },
            pushDown = pushDown,
        )
        return result.map { names.getValue(it) }
    }

    @Test
    fun differentPodcastsPlayOldestFirst() {
        assertEquals(listOf("A1", "B1", "C1", "D1"), order(queue("A1", "B1", "C1", "D1")))
    }

    @Test
    fun theNewerEpisodeOfAPodcastMovesDownToKeepSpacing() {
        assertEquals(listOf("A1", "B1", "C1", "A2", "A3"), order(queue("A1", "A2", "B1", "C1", "A3")))
    }

    @Test
    fun spacingKeepsLaterEpisodesInDateOrder() {
        assertEquals(listOf("A1", "B1", "C1", "A2", "D1"), order(queue("A1", "A2", "B1", "C1", "D1")))
    }

    @Test
    fun threePodcastsAlternate() {
        assertEquals(
            listOf("A1", "B1", "C1", "A2", "B2", "C2", "A3", "B3", "C3"),
            order(queue("A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3")),
        )
    }

    @Test
    fun twoPodcastsAlternate() {
        assertEquals(listOf("A1", "B1", "A2", "B2", "A3"), order(queue("A1", "A2", "A3", "B1", "B2")))
    }

    @Test
    fun onePodcastStaysTogetherOldestFirst() {
        assertEquals(listOf("A1", "A2", "A3"), order(queue("A1", "A2", "A3")))
    }

    @Test
    fun spacingIsConfigurable() {
        assertEquals(listOf("A1", "B1", "A2", "C1"), order(queue("A1", "A2", "B1", "C1"), spacing = 2))
    }

    @Test
    fun spacingOfOneMeansNoSpacing() {
        assertEquals(listOf("A1", "A2", "B1"), order(queue("A1", "A2", "B1"), spacing = 1))
    }

    @Test
    fun currentEpisodeIsPinnedAtTheTop() {
        assertEquals(listOf("C1", "A1", "B1", "A2"), order(queue("A1", "A2", "B1", "C1"), currentEpisode = "C1"))
    }

    @Test
    fun spacingCountsTheCurrentEpisode() {
        assertEquals(listOf("A2", "B1", "C1", "A1"), order(queue("A1", "A2", "B1", "C1"), currentEpisode = "A2"))
    }

    @Test
    fun skippedEpisodeIsPushedDownThreePlaces() {
        assertEquals(
            listOf("B1", "C1", "D1", "A1", "E1"),
            order(queue("A1", "B1", "C1", "D1", "E1"), skipped = listOf("A1")),
        )
    }

    @Test
    fun skipPushDownIsConfigurable() {
        assertEquals(
            listOf("B1", "A1", "C1", "D1"),
            order(queue("A1", "B1", "C1", "D1"), skipped = listOf("A1"), pushDown = 1),
        )
    }

    @Test
    fun skippedEpisodeNearTheEndGoesLast() {
        assertEquals(listOf("A1", "C1", "B1"), order(queue("A1", "B1", "C1"), skipped = listOf("B1")))
    }

    @Test
    fun skipIgnoresSpacing() {
        assertEquals(
            listOf("B1", "C1", "A2", "A1", "D1"),
            order(queue("A1", "A2", "B1", "C1", "D1"), skipped = listOf("A1")),
        )
    }

    @Test
    fun skipsApplyInTheOrderTheyHappened() {
        // Skipping A1 gives B1 C1 D1 A1 E1; then skipping B1 (now first) gives C1 D1 A1 B1 E1.
        assertEquals(
            listOf("C1", "D1", "A1", "B1", "E1"),
            order(queue("A1", "B1", "C1", "D1", "E1"), skipped = listOf("A1", "B1")),
        )
    }

    @Test
    fun currentEpisodeStaysOnTopEvenIfSkippedEarlier() {
        assertEquals(
            listOf("A1", "B1", "C1", "D1"),
            order(queue("A1", "B1", "C1", "D1"), currentEpisode = "A1", skipped = listOf("A1")),
        )
    }

    @Test
    fun skippedEpisodesNoLongerQueuedAreIgnored() {
        val items = queue("A1", "B1")
        assertEquals(listOf(1L, 2L), QueueOrder.order(items, 3, null, listOf(99L), 3))
    }

    @Test
    fun episodesWithoutDateGoLast() {
        val items = listOf(
            QueueItem(id = 1, podcastId = 1, publishedAt = null),
            QueueItem(id = 2, podcastId = 2, publishedAt = 500),
            QueueItem(id = 3, podcastId = 3, publishedAt = 100),
        )
        assertEquals(listOf(3L, 2L, 1L), QueueOrder.order(items, 3, null, emptyList(), 3))
    }

    @Test
    fun emptyQueue() {
        assertEquals(emptyList<Long>(), QueueOrder.order(emptyList(), 3, null, emptyList(), 3))
    }
}
