package com.nbdtech.podcastthingy.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NightlyTest {

    private val keep = 3

    @Test
    fun playedEpisodesBeyondTheKeptOnesAreDeletedOldestPlayedFirst() {
        // Played at 50, 10, 40, 20, 30: the 3 played last (50, 40, 30) stay.
        val played = listOf(
            PlayedEpisode(1, playedAt = 50),
            PlayedEpisode(2, playedAt = 10),
            PlayedEpisode(3, playedAt = 40),
            PlayedEpisode(4, playedAt = 20),
            PlayedEpisode(5, playedAt = 30),
        )
        assertEquals(listOf(2L, 4L), DownloadRules.playedToDelete(played, keep))
    }

    @Test
    fun episodesWithoutAPlayTimeCountAsPlayedFirst() {
        val played = listOf(
            PlayedEpisode(1, playedAt = 50),
            PlayedEpisode(2, playedAt = null),
            PlayedEpisode(3, playedAt = 40),
            PlayedEpisode(4, playedAt = 30),
        )
        assertEquals(listOf(2L), DownloadRules.playedToDelete(played, keep))
    }

    @Test
    fun nothingIsDeletedUpToTheKeptNumber() {
        val played = listOf(PlayedEpisode(1, playedAt = 50), PlayedEpisode(2, playedAt = 10))
        assertEquals(emptyList<Long>(), DownloadRules.playedToDelete(played, keep))
    }

    @Test
    fun nightlyIsSkippedOffWifiWhenWifiIsRequired() {
        assertEquals(NightlyOutcome.SKIPPED, NightlyOutcome.beforeRun(wifiOnly = true, onWifi = false))
    }

    @Test
    fun nightlyRunsOnWifiOrWhenWifiIsNotRequired() {
        assertNull(NightlyOutcome.beforeRun(wifiOnly = true, onWifi = true))
        assertNull(NightlyOutcome.beforeRun(wifiOnly = false, onWifi = false))
    }

    @Test
    fun aNightlyRunStopsWhenWifiIsLostAndWifiIsRequired() {
        assertEquals(NightlyOutcome.WIFI_LOST, NightlyOutcome.duringRun(wifiOnly = true, onWifi = false))
    }

    @Test
    fun aNightlyRunGoesOnWhileOnWifiOrWhenWifiIsNotRequired() {
        assertNull(NightlyOutcome.duringRun(wifiOnly = true, onWifi = true))
        assertNull(NightlyOutcome.duringRun(wifiOnly = false, onWifi = false))
    }

    @Test
    fun runStoppedForStorageIsReportedEvenWithOtherErrors() {
        assertEquals(
            NightlyOutcome.STOPPED,
            NightlyOutcome.afterRun(stoppedForStorage = true, failedEpisodes = 1, feedCount = 3, failedFeeds = 3),
        )
    }

    @Test
    fun anyFailedEpisodeMeansErrors() {
        assertEquals(
            NightlyOutcome.HAD_ERRORS,
            NightlyOutcome.afterRun(stoppedForStorage = false, failedEpisodes = 1, feedCount = 3, failedFeeds = 0),
        )
    }

    @Test
    fun everyFeedFailingMeansErrors() {
        assertEquals(
            NightlyOutcome.HAD_ERRORS,
            NightlyOutcome.afterRun(stoppedForStorage = false, failedEpisodes = 0, feedCount = 3, failedFeeds = 3),
        )
    }

    @Test
    fun someFeedsFailingIsNotAnError() {
        // Shown per podcast on the Podcasts screen instead.
        assertNull(NightlyOutcome.afterRun(stoppedForStorage = false, failedEpisodes = 0, feedCount = 3, failedFeeds = 1))
    }

    @Test
    fun cleanRunHasNoBanner() {
        assertNull(NightlyOutcome.afterRun(stoppedForStorage = false, failedEpisodes = 0, feedCount = 3, failedFeeds = 0))
        assertNull(NightlyOutcome.afterRun(stoppedForStorage = false, failedEpisodes = 0, feedCount = 0, failedFeeds = 0))
    }

    private val zone = ZoneId.of("Asia/Jerusalem")
    private val twoAm = LocalTime.of(2, 0)

    private fun at(hour: Int, minute: Int) = ZonedDateTime.of(2026, 10, 20, hour, minute, 0, 0, zone)

    @Test
    fun nextRunIsLaterTheSameNight() {
        assertEquals(Duration.ofMinutes(90), DownloadRules.delayUntil(twoAm, at(0, 30)))
    }

    @Test
    fun nextRunAfterTheTimeIsTomorrow() {
        assertEquals(Duration.ofHours(21), DownloadRules.delayUntil(twoAm, at(5, 0)))
    }

    @Test
    fun runningExactlyAtTheTimeSchedulesTomorrow() {
        assertEquals(Duration.ofHours(24), DownloadRules.delayUntil(twoAm, at(2, 0)))
    }
}
