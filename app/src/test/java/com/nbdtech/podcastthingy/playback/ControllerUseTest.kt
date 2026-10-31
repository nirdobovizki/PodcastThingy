package com.nbdtech.podcastthingy.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerUseTest {

    @Test
    fun withNothingRunningTheControllerIsReleasedWhenTheAppStops() {
        val use = ControllerUse()
        assertTrue(use.stop())
    }

    @Test
    fun anOperationStillRunningKeepsTheControllerUntilItEnds() {
        val use = ControllerUse()
        use.begin()
        assertFalse(use.stop())
        assertTrue(use.end())
    }

    @Test
    fun theControllerIsReleasedAfterTheLastOperationEnds() {
        val use = ControllerUse()
        use.begin()
        use.begin()
        assertFalse(use.stop())
        assertFalse(use.end())
        assertTrue(use.end())
    }

    @Test
    fun anOperationEndingWhileTheAppIsVisibleKeepsTheController() {
        val use = ControllerUse()
        use.begin()
        assertFalse(use.end())
    }

    @Test
    fun theAppStartingAgainReusesTheControllerKeptForAnOperation() {
        val use = ControllerUse()
        use.begin()
        use.stop()
        assertTrue(use.start())
        // Visible again: the operation ending doesn't release it.
        assertFalse(use.end())
    }

    @Test
    fun theAppStartingAfterTheControllerWasReleasedConnectsAgain() {
        val use = ControllerUse()
        use.stop()
        assertFalse(use.start())
    }

    @Test
    fun theFirstStartConnects() {
        assertFalse(ControllerUse().start())
    }
}
