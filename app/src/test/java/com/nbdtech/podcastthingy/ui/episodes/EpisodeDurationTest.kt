package com.nbdtech.podcastthingy.ui.episodes

import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeDurationTest {

    @Test
    fun underAnHour() = assertEquals(EpisodeDuration(0, 45), EpisodeDuration.of(45 * 60L))

    @Test
    fun overAnHour() = assertEquals(EpisodeDuration(1, 4), EpisodeDuration.of(64 * 60L))

    @Test
    fun exactHours() = assertEquals(EpisodeDuration(2, 0), EpisodeDuration.of(2 * 3600L))

    @Test
    fun roundsToNearestMinute() {
        assertEquals(EpisodeDuration(0, 45), EpisodeDuration.of(45 * 60L + 29))
        assertEquals(EpisodeDuration(0, 46), EpisodeDuration.of(45 * 60L + 30))
    }

    @Test
    fun roundingUpCanReachTheNextHour() = assertEquals(EpisodeDuration(1, 0), EpisodeDuration.of(59 * 60L + 40))

    @Test
    fun veryShortEpisodesShowOneMinute() = assertEquals(EpisodeDuration(0, 1), EpisodeDuration.of(10))

    @Test
    fun zeroIsZero() = assertEquals(EpisodeDuration(0, 0), EpisodeDuration.of(0))
}
