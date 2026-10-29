package com.nbdtech.podcastthingy.data.queue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueNavigationTest {

    // Five episodes of different podcasts, oldest first: A=1, B=2, C=3, D=4, E=5.
    private val items = (1L..5L).map { QueueItem(id = it, podcastId = it, publishedAt = it * 1000) }
    private val spacing = 3
    private val pushDown = 3

    private fun order(items: List<QueueItem>, current: Long?, skipped: List<Long>) =
        QueueOrder.order(items, spacing, current, skipped, pushDown)

    @Test
    fun nextPlaysTheFollowingEpisodeAndPushesTheCurrentOneDown() {
        val result = QueueNavigation.next(items, currentEpisodeId = 1, skipped = emptyList(), spacing, pushDown)

        assertEquals(2L, result.nextEpisodeId)
        assertEquals(listOf(1L), result.skipped)
        // The example from the spec discussion: A B C D E, Next on A gives B C D A E.
        assertEquals(listOf(2L, 3L, 4L, 1L, 5L), order(items, result.nextEpisodeId, result.skipped))
    }

    @Test
    fun nextPutsAnEpisodePlayedOutOfOrderThreePlacesBelowTheTop() {
        // C was picked from the Queue, so it played on top although the rules put it third: C A B D E.
        val result = QueueNavigation.next(items, currentEpisodeId = 3, skipped = emptyList(), spacing, pushDown)

        assertEquals(1L, result.nextEpisodeId)
        assertEquals(listOf(1L, 2L, 4L, 3L, 5L), order(items, result.nextEpisodeId, result.skipped))
    }

    @Test
    fun nextWithOnlyOneEpisodeHasNothingToPlay() {
        val one = items.take(1)
        val result = QueueNavigation.next(one, currentEpisodeId = 1, skipped = emptyList(), spacing, pushDown)
        assertNull(result.nextEpisodeId)
    }

    @Test
    fun skippedEpisodeStaysDownAfterTheNextOneFinishes() {
        // Next on A: B plays, the queue is B C D A E. B finishes: C plays and A stays 3 below the top.
        val next = QueueNavigation.afterFinishing(items, finishedEpisodeId = 2, skipped = listOf(1L), spacing, pushDown)
        assertEquals(3L, next)
        val withoutB = items.filter { it.id != 2L }
        assertEquals(listOf(3L, 4L, 5L, 1L), order(withoutB, current = next, skipped = listOf(1L)))
    }

    @Test
    fun afterFinishingTheSecondEpisodeInTheQueuePlays() {
        assertEquals(2L, QueueNavigation.afterFinishing(items, finishedEpisodeId = 1, skipped = emptyList(), spacing, pushDown))
    }

    @Test
    fun afterFinishingSpacingStillCountsTheFinishedEpisode() {
        // A1 is playing and the queue shows A1 B1 A2. When A1 finishes, B1 plays, not A2 right after A1.
        val queue = listOf(
            QueueItem(id = 1, podcastId = 1, publishedAt = 1000),
            QueueItem(id = 2, podcastId = 1, publishedAt = 2000),
            QueueItem(id = 3, podcastId = 2, publishedAt = 3000),
        )
        assertEquals(3L, QueueNavigation.afterFinishing(queue, finishedEpisodeId = 1, skipped = emptyList(), spacing, pushDown))
    }

    @Test
    fun afterFinishingTheLastEpisodeNothingPlays() {
        val one = items.take(1)
        assertNull(QueueNavigation.afterFinishing(one, finishedEpisodeId = 1, skipped = emptyList(), spacing, pushDown))
    }

    @Test
    fun previousGoesToTheMostRecentEpisodeInTheHistory() {
        val result =
            QueueNavigation.previous(history = listOf(3L, 5L), currentEpisodeId = 1, available = setOf(1L, 3L, 5L))
        assertEquals(5L, result.previousEpisodeId)
        assertEquals(listOf(3L), result.history)
    }

    @Test
    fun previousSkipsEpisodesNoLongerOnTheDevice() {
        val result = QueueNavigation.previous(history = listOf(3L, 5L), currentEpisodeId = 1, available = setOf(1L, 3L))
        assertEquals(3L, result.previousEpisodeId)
        assertEquals(emptyList<Long>(), result.history)
    }

    @Test
    fun previousSkipsTheCurrentEpisode() {
        val result = QueueNavigation.previous(history = listOf(3L, 1L), currentEpisodeId = 1, available = setOf(1L, 3L))
        assertEquals(3L, result.previousEpisodeId)
    }

    @Test
    fun previousWithNoHistoryHasNothingToPlay() {
        val result = QueueNavigation.previous(history = emptyList(), currentEpisodeId = 1, available = setOf(1L))
        assertNull(result.previousEpisodeId)
        assertEquals(emptyList<Long>(), result.history)
    }

    @Test
    fun historyRemembersTheEpisodeLeftAndKeepsTheNewestLast() {
        assertEquals(listOf(3L, 5L, 1L), QueueNavigation.addToHistory(listOf(3L, 5L), 1L))
    }

    @Test
    fun historyMovesARepeatedEpisodeToTheEnd() {
        assertEquals(listOf(5L, 3L), QueueNavigation.addToHistory(listOf(3L, 5L), 3L))
    }

    @Test
    fun historyIsLimited() {
        val long = (1L..QueueNavigation.HISTORY_SIZE.toLong()).toList()
        val result = QueueNavigation.addToHistory(long, 999L)
        assertEquals(QueueNavigation.HISTORY_SIZE, result.size)
        assertEquals(999L, result.last())
        assertEquals(2L, result.first())
    }
}
