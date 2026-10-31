package com.nbdtech.podcastthingy.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeLoadsTest {

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }

    // A load that never ends fails the test instead of hanging it.
    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(TIMEOUT_MILLIS) { block() } }

    @Test
    fun aLoadRunsAndReturnsItsResult() = test {
        val loads = EpisodeLoads()
        assertEquals("a", loads.run(1) { "a" })
        assertTrue(loads.isLatest(1))
    }

    @Test
    fun aRequestForAnotherEpisodeCancelsTheOneGettingReady() = test {
        val loads = EpisodeLoads()
        var firstCancelled = false
        val first = async {
            loads.run(1) {
                try {
                    awaitCancellation()
                } finally {
                    firstCancelled = true
                }
            }
        }
        yield()
        val second = async { loads.run(2) { "b" } }
        assertNull(first.await())
        assertTrue(firstCancelled)
        assertEquals("b", second.await())
        assertFalse(loads.isLatest(1))
        assertTrue(loads.isLatest(2))
    }

    @Test
    fun aRequestForTheSameEpisodeLetsTheOneGettingReadyFinish() = test {
        val loads = EpisodeLoads()
        val ready = CompletableDeferred<Unit>()
        val first = async { loads.run(1) { ready.await(); "first" } }
        yield()
        val second = async { loads.run(1) { "second" } }
        yield()
        ready.complete(Unit)
        assertEquals("first", first.await())
        assertEquals("second", second.await())
    }

    @Test
    fun aLoadSupersededWhileWaitingDoesNotRun() = test {
        val loads = EpisodeLoads()
        val ready = CompletableDeferred<Unit>()
        // Episode 1 gets ready and is asked for again meanwhile; then episode 3 is asked for.
        val first = async { loads.run(1) { ready.await(); "a" } }
        yield()
        var secondRan = false
        val second = async { loads.run(1) { secondRan = true; "again" } }
        yield()
        loads.request(3)
        val third = async { loads.run(3) { "c" } }
        ready.complete(Unit)
        assertNull(first.await())
        assertNull(second.await())
        assertFalse(secondRan)
        assertEquals("c", third.await())
    }

    @Test
    fun aRequestWithoutALoadStillCancelsTheOneGettingReady() = test {
        val loads = EpisodeLoads()
        val first = async { loads.run(1) { awaitCancellation() } }
        yield()
        // The episode asked for is already in the player.
        loads.request(2)
        assertNull(first.await())
        assertTrue(loads.isLatest(2))
    }
}
