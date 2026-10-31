package com.nbdtech.podcastthingy.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadProgressTest {

    @Test
    fun checkingFeedsShowsTheFeedsDone() {
        assertEquals(25, DownloadProgress(true, 2, 4, "Podcast", "", null).shownPercent)
    }

    @Test
    fun downloadingShowsTheEpisodesPercent() {
        assertEquals(40, DownloadProgress(false, 1, 3, "Podcast", "Episode", 40).shownPercent)
    }

    @Test
    fun downloadOfUnknownSizeShowsNoPercent() {
        assertNull(DownloadProgress(false, 1, 3, "Podcast", "Episode", null).shownPercent)
    }

    @Test
    fun measuringShowsNoPercent() {
        assertNull(DownloadProgress(false, 1, 3, "Podcast", "Episode", 100, measuring = true).shownPercent)
    }

    @Test
    fun progressReadsBackTheSame() {
        val progress = DownloadProgress(false, 2, 5, "Podcast", "Episode", null, measuring = true)
        assertEquals(progress, DownloadProgress.fromData(progress.toData()))
    }
}
