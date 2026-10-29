package com.nbdtech.podcastthingy.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadResultTest {

    private val now = 1_000L

    @Test
    fun episodesToDownloadMeanNoResultBanner() {
        assertNull(DownloadResult.afterFeedUpdate(feedCount = 3, failedFeeds = 0, pendingDownloads = 2, now = now))
    }

    @Test
    fun episodesToDownloadEvenWhenEveryFeedFailed() {
        assertNull(DownloadResult.afterFeedUpdate(feedCount = 3, failedFeeds = 3, pendingDownloads = 1, now = now))
    }

    @Test
    fun nothingToDownloadIsNoNewEpisodes() {
        assertEquals(
            DownloadResult(feedsFailed = false, finishedAt = now),
            DownloadResult.afterFeedUpdate(feedCount = 3, failedFeeds = 0, pendingDownloads = 0, now = now),
        )
    }

    @Test
    fun someFeedsFailingIsStillNoNewEpisodes() {
        assertEquals(
            DownloadResult(feedsFailed = false, finishedAt = now),
            DownloadResult.afterFeedUpdate(feedCount = 3, failedFeeds = 2, pendingDownloads = 0, now = now),
        )
    }

    @Test
    fun everyFeedFailingIsADownloadError() {
        assertEquals(
            DownloadResult(feedsFailed = true, finishedAt = now),
            DownloadResult.afterFeedUpdate(feedCount = 3, failedFeeds = 3, pendingDownloads = 0, now = now),
        )
    }

    @Test
    fun noSubscriptionsIsNoNewEpisodes() {
        assertEquals(
            DownloadResult(feedsFailed = false, finishedAt = now),
            DownloadResult.afterFeedUpdate(feedCount = 0, failedFeeds = 0, pendingDownloads = 0, now = now),
        )
    }
}
