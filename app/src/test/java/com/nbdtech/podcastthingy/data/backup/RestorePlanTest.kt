package com.nbdtech.podcastthingy.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class RestorePlanTest {

    private val feed = "https://a.example/feed"

    // Published 10, 20, 30, 40: a-1 is the oldest.
    private val stored = listOf(
        StoredEpisode(1, "a-1", 10),
        StoredEpisode(2, "a-2", 20),
        StoredEpisode(3, "a-3", 30),
        StoredEpisode(4, "a-4", 40),
    )

    @Test
    fun episodesThatWereOnTheDeviceDownloadAgainWithTheirState() {
        val onDevice = listOf(
            BackupEpisode(feed, "a-2", played = true, positionMs = 0),
            BackupEpisode(feed, "a-3", played = false, positionMs = 5_000),
        )
        val plan = RestorePlan.create(stored, lastDownloadedGuid = "a-4", onDevice)
        assertEquals(listOf(2L, 3L), plan.download)
        assertEquals(listOf(EpisodeState(2, true, 0), EpisodeState(3, false, 5_000)), plan.states)
    }

    @Test
    fun episodesNewerThanTheLastDownloadedOneDownloadToo() {
        // a-4 came out after the backup; the old phone would have downloaded it next.
        val plan = RestorePlan.create(stored, lastDownloadedGuid = "a-3", emptyList())
        assertEquals(listOf(4L), plan.download)
        assertEquals(emptyList<EpisodeState>(), plan.states)
    }

    @Test
    fun anEpisodeIsDownloadedOnce() {
        val onDevice = listOf(BackupEpisode(feed, "a-4", played = false, positionMs = 0))
        val plan = RestorePlan.create(stored, lastDownloadedGuid = "a-3", onDevice)
        assertEquals(listOf(4L), plan.download)
    }

    @Test
    fun episodesNoLongerInTheFeedAreSkipped() {
        val onDevice = listOf(BackupEpisode(feed, "gone", played = false, positionMs = 0))
        val plan = RestorePlan.create(stored, lastDownloadedGuid = "a-4", onDevice)
        assertEquals(emptyList<Long>(), plan.download)
    }

    @Test
    fun withoutALastDownloadedEpisodeNothingNewerIsDownloaded() {
        assertEquals(emptyList<Long>(), RestorePlan.create(stored, lastDownloadedGuid = null, emptyList()).download)
        assertEquals(emptyList<Long>(), RestorePlan.create(stored, lastDownloadedGuid = "gone", emptyList()).download)
    }

    @Test
    fun episodesWithoutADateAreNotCountedAsNewer() {
        val withUndated = stored + StoredEpisode(5, "a-5", null)
        assertEquals(listOf(4L), RestorePlan.create(withUndated, lastDownloadedGuid = "a-3", emptyList()).download)
    }
}
