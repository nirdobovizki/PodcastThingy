package com.nbdtech.podcastthingy.data.queue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueEditsTest {

    // Five episodes of different podcasts, oldest first: A=1, B=2, C=3, D=4, E=5.
    private val queue = listOf(1L, 2L, 3L, 4L, 5L)
    private val pushDown = 3

    @Test
    fun finishingRemovesTheEpisodeAndAddsItToThePlayedList() {
        val result = QueueEdits.finish(QueueState(queue, played = listOf(9L)), episodeId = 1)
        assertEquals(QueueState(listOf(2L, 3L, 4L, 5L), listOf(9L, 1L)), result)
    }

    @Test
    fun finishingTheLastEpisodeEmptiesTheQueue() {
        val result = QueueEdits.finish(QueueState(listOf(1L), played = emptyList()), episodeId = 1)
        assertEquals(QueueState(emptyList(), listOf(1L)), result)
    }

    @Test
    fun nextPushesTheCurrentEpisodeDownAndAddsItToThePlayedList() {
        // The example from the spec discussion: A B C D E, Next on A gives B C D A E.
        val result = QueueEdits.next(QueueState(queue, played = emptyList()), currentEpisodeId = 1, pushDown)
        assertEquals(QueueState(listOf(2L, 3L, 4L, 1L, 5L), listOf(1L)), result)
    }

    @Test
    fun nextPushDownIsConfigurable() {
        val result = QueueEdits.next(QueueState(queue, played = emptyList()), currentEpisodeId = 1, pushDown = 1)
        assertEquals(listOf(2L, 1L, 3L, 4L, 5L), result?.queue)
    }

    @Test
    fun nextNearTheEndOfTheQueueGoesLast() {
        val result = QueueEdits.next(QueueState(listOf(1L, 2L), played = emptyList()), currentEpisodeId = 1, pushDown)
        assertEquals(listOf(2L, 1L), result?.queue)
    }

    @Test
    fun nextWithOnlyOneEpisodeDoesNothing() {
        assertNull(QueueEdits.next(QueueState(listOf(1L), played = emptyList()), currentEpisodeId = 1, pushDown))
    }

    @Test
    fun nextForAnEpisodeNotOnTopDoesNothing() {
        assertNull(QueueEdits.next(QueueState(queue, played = emptyList()), currentEpisodeId = 3, pushDown))
    }

    @Test
    fun nextNotInterestedAndFinishingAllPlayTheSecondEpisode() {
        val state = QueueState(listOf(3L, 1L, 4L, 2L), played = emptyList())
        assertEquals(1L, QueueEdits.next(state, currentEpisodeId = 3, pushDown)?.queue?.first())
        assertEquals(1L, QueueEdits.finish(state, episodeId = 3).queue.first())
    }

    @Test
    fun playedListKeepsTheLastThree() {
        val result = QueueEdits.finish(QueueState(queue, played = listOf(7L, 8L, 9L)), episodeId = 1)
        assertEquals(listOf(8L, 9L, 1L), result.played)
    }

    @Test
    fun playedListMovesARepeatedEpisodeToTheEnd() {
        val result = QueueEdits.finish(QueueState(queue, played = listOf(1L, 8L)), episodeId = 1)
        assertEquals(listOf(8L, 1L), result.played)
    }

    @Test
    fun previousMovesTheLastPlayedEpisodeToTheTop() {
        val result = QueueEdits.previous(QueueState(queue, played = listOf(7L, 4L)), onDevice = setOf(4L, 7L))
        assertEquals(4L, result.episodeId)
        assertEquals(QueueState(listOf(4L, 1L, 2L, 3L, 5L), listOf(7L)), result.state)
    }

    @Test
    fun previousInsertsAnEpisodeNoLongerQueuedAtTheTop() {
        val result = QueueEdits.previous(QueueState(queue, played = listOf(9L)), onDevice = setOf(9L))
        assertEquals(9L, result.episodeId)
        assertEquals(QueueState(listOf(9L, 1L, 2L, 3L, 4L, 5L), emptyList()), result.state)
    }

    @Test
    fun previousDropsEpisodesNoLongerOnTheDevice() {
        val result = QueueEdits.previous(QueueState(queue, played = listOf(7L, 8L, 9L)), onDevice = setOf(7L))
        assertEquals(7L, result.episodeId)
        assertEquals(QueueState(listOf(7L, 1L, 2L, 3L, 4L, 5L), emptyList()), result.state)
    }

    @Test
    fun previousWithNothingOnTheDeviceDoesNothing() {
        val result = QueueEdits.previous(QueueState(queue, played = listOf(8L, 9L)), onDevice = emptySet())
        assertNull(result.episodeId)
        assertEquals(QueueState(queue, emptyList()), result.state)
    }

    @Test
    fun previousSkipsTheCurrentEpisode() {
        val result = QueueEdits.previous(QueueState(queue, played = listOf(3L, 1L)), onDevice = setOf(1L, 3L))
        assertEquals(3L, result.episodeId)
        assertEquals(QueueState(listOf(3L, 1L, 2L, 4L, 5L), emptyList()), result.state)
    }

    @Test
    fun playingAQueuedEpisodeMovesItToTheTopAndTheCurrentOneBecomesSecond() {
        val result = QueueEdits.play(QueueState(queue, played = emptyList()), episodeId = 4)
        assertEquals(QueueState(listOf(4L, 1L, 2L, 3L, 5L), listOf(1L)), result)
    }

    @Test
    fun playingAnEpisodeNotQueuedInsertsItAtTheTop() {
        val result = QueueEdits.play(QueueState(queue, played = emptyList()), episodeId = 9)
        assertEquals(QueueState(listOf(9L, 1L, 2L, 3L, 4L, 5L), listOf(1L)), result)
    }

    @Test
    fun playingTheCurrentEpisodeChangesNothing() {
        val state = QueueState(queue, played = listOf(8L))
        assertEquals(state, QueueEdits.play(state, episodeId = 1))
    }

    @Test
    fun playingInAnEmptyQueueAddsNothingToThePlayedList() {
        assertEquals(QueueState(listOf(9L), emptyList()), QueueEdits.play(QueueState(emptyList(), emptyList()), 9))
    }

    @Test
    fun markedNotPlayedGoesToTheEnd() {
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 9L), QueueEdits.addToEnd(queue, episodeId = 9))
    }

    @Test
    fun undoPutsTheEpisodeBackWhereItWas() {
        assertEquals(listOf(1L, 2L, 9L, 3L, 4L, 5L), QueueEdits.insert(queue, episodeId = 9, position = 2))
    }

    @Test
    fun undoPastTheEndGoesLast() {
        assertEquals(listOf(1L, 2L, 9L), QueueEdits.insert(listOf(1L, 2L), episodeId = 9, position = 5))
    }

    @Test
    fun arrangeKeepsTheStoredOrder() {
        val items = queue.map { QueueItem(id = it, podcastId = it, publishedAt = it * 1000) }
        assertEquals(listOf(4L, 2L, 5L, 1L, 3L), QueueEdits.arrange(listOf(4L, 2L, 5L, 1L, 3L), items, spacing = 3))
    }

    @Test
    fun arrangeLeavesOutEpisodesNoLongerQueued() {
        val items = listOf(2L, 4L).map { QueueItem(id = it, podcastId = it, publishedAt = it * 1000) }
        assertEquals(listOf(4L, 2L), QueueEdits.arrange(listOf(4L, 1L, 2L), items, spacing = 3))
    }

    @Test
    fun arrangePutsEpisodesNotInTheStoredOrderLastByTheRules() {
        // A1 B1 are stored; A2 and C1 are new: C1 goes first, A2 keeps oldest first among the new ones.
        val items = listOf(
            QueueItem(id = 1, podcastId = 1, publishedAt = 1000),
            QueueItem(id = 2, podcastId = 2, publishedAt = 2000),
            QueueItem(id = 3, podcastId = 1, publishedAt = 3000),
            QueueItem(id = 4, podcastId = 3, publishedAt = 4000),
        )
        assertEquals(listOf(2L, 1L, 3L, 4L), QueueEdits.arrange(listOf(2L, 1L), items, spacing = 3))
    }

    @Test
    fun recalculatingKeepsTheCurrentEpisodeFirst() {
        // Stored C1 B1 A1; a new A2 downloads: C1 stays first, the rest follow the rules.
        val items = listOf(
            QueueItem(id = 1, podcastId = 1, publishedAt = 1000),
            QueueItem(id = 2, podcastId = 2, publishedAt = 2000),
            QueueItem(id = 3, podcastId = 3, publishedAt = 3000),
            QueueItem(id = 4, podcastId = 1, publishedAt = 4000),
        )
        assertEquals(listOf(3L, 1L, 2L, 4L), QueueEdits.recalculate(listOf(3L, 2L, 1L), items, spacing = 3))
    }

    @Test
    fun recalculatingWithNothingQueuedFollowsTheRules() {
        val items = queue.map { QueueItem(id = it, podcastId = it, publishedAt = it * 1000) }
        assertEquals(queue, QueueEdits.recalculate(emptyList(), items, spacing = 3))
    }
}
