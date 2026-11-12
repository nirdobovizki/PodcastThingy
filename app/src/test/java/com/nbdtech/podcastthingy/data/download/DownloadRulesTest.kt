package com.nbdtech.podcastthingy.data.download

import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class DownloadRulesTest {

    private fun episode(id: Long, publishedAt: Long?, filePath: String? = null) = EpisodeEntity(
        id = id,
        podcastId = 1,
        guid = "guid-$id",
        title = "Episode $id",
        publishedAt = publishedAt,
        durationSeconds = null,
        audioUrl = "https://example.com/$id.mp3",
        filePath = filePath,
    )

    @Test
    fun newestEpisodesAreChosen() {
        val episodes = listOf(episode(1, 100), episode(2, 300), episode(3, 200), episode(4, 400))
        assertEquals(listOf(4L, 2L), DownloadRules.newestEpisodeIds(episodes, 2, publishedAfter = null))
    }

    @Test
    fun episodesWithoutDateComeLast() {
        val episodes = listOf(episode(1, null), episode(2, 100), episode(3, 200))
        assertEquals(listOf(3L, 2L, 1L), DownloadRules.newestEpisodeIds(episodes, 5, publishedAfter = null))
    }

    @Test
    fun episodesAlreadyOnTheDeviceCountButAreNotDownloadedAgain() {
        val episodes = listOf(episode(1, 100), episode(2, 200, filePath = "/x.mp3"), episode(3, 300))
        assertEquals(listOf(3L), DownloadRules.newestEpisodeIds(episodes, 2, publishedAfter = null))
    }

    @Test
    fun countOfZeroChoosesNothing() {
        assertEquals(
            emptyList<Long>(),
            DownloadRules.newestEpisodeIds(listOf(episode(1, 100)), 0, publishedAfter = null),
        )
    }

    @Test
    fun episodesPublishedBeforeTheCutoffAreNotChosen() {
        val episodes = listOf(episode(1, 100), episode(2, 200), episode(3, 300))
        assertEquals(listOf(3L, 2L), DownloadRules.newestEpisodeIds(episodes, 5, publishedAfter = 200))
    }

    @Test
    fun episodesWithoutDateAreChosenWhateverTheCutoff() {
        val episodes = listOf(episode(1, null), episode(2, 100), episode(3, 300))
        assertEquals(listOf(3L, 1L), DownloadRules.newestEpisodeIds(episodes, 5, publishedAfter = 200))
    }

    @Test
    fun subscribeCutoffIsTheSameDayMonthsAgo() {
        val now = ZonedDateTime.of(2026, 10, 31, 9, 15, 0, 0, ZoneOffset.UTC)
        val expected = ZonedDateTime.of(2026, 4, 30, 9, 15, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(expected, DownloadRules.subscribeCutoff(now, months = 6))
    }

    @Test
    fun fileExtensionFromUrl() {
        assertEquals(".mp3", DownloadRules.fileExtension("https://cdn.example.com/shows/ep141.mp3"))
        assertEquals(".m4a", DownloadRules.fileExtension("https://cdn.example.com/ep.M4A?token=abc&x=1"))
    }

    @Test
    fun fileExtensionIgnoresDotsOutsideTheFileName() {
        assertEquals(".mp3", DownloadRules.fileExtension("https://cdn.example.com/v1.2/episode"))
    }

    @Test
    fun fileExtensionDefaultsToMp3() {
        assertEquals(".mp3", DownloadRules.fileExtension("https://cdn.example.com/episode"))
        assertEquals(".mp3", DownloadRules.fileExtension("https://cdn.example.com/file.toolongext"))
        assertEquals(".mp3", DownloadRules.fileExtension("https://cdn.example.com/file."))
    }

    @Test
    fun percent() {
        assertEquals(42, DownloadRules.percent(42, 100))
        assertEquals(100, DownloadRules.percent(100, 100))
        assertEquals(0, DownloadRules.percent(0, 100))
    }

    @Test
    fun percentWithUnknownLength() {
        assertNull(DownloadRules.percent(500, -1))
        assertNull(DownloadRules.percent(500, 0))
    }

    private val running = QueuedRun(QueuedRun.Status.RUNNING, refreshFeeds = false)
    private val waiting = QueuedRun(QueuedRun.Status.WAITING, refreshFeeds = false)
    private val waitingFull = QueuedRun(QueuedRun.Status.WAITING, refreshFeeds = true)
    private val finishedFull = QueuedRun(QueuedRun.Status.FINISHED, refreshFeeds = true)

    @Test
    fun requestWhileARunIsGoingIsAppended() {
        assertEquals(QueueRequest(append = true, refreshFeeds = false), DownloadRules.queueRequest(listOf(running, waiting), false))
    }

    @Test
    fun requestWithNothingQueuedStartsANewRun() {
        assertEquals(QueueRequest(append = false, refreshFeeds = true), DownloadRules.queueRequest(emptyList(), true))
    }

    @Test
    fun requestReplacesARunWaitingToRetry() {
        // A run killed with the app waits to retry, longer each time; appending would wait behind it.
        assertEquals(QueueRequest(append = false, refreshFeeds = false), DownloadRules.queueRequest(listOf(waiting), false))
    }

    @Test
    fun replacingAWaitingFullDownloadKeepsUpdatingFeeds() {
        assertEquals(QueueRequest(append = false, refreshFeeds = true), DownloadRules.queueRequest(listOf(waitingFull), false))
    }

    @Test
    fun finishedFullDownloadDoesNotMakeTheNextOneUpdateFeeds() {
        assertEquals(QueueRequest(append = false, refreshFeeds = false), DownloadRules.queueRequest(listOf(finishedFull), false))
    }

    @Test
    fun measuringGoingOnIsKept() {
        assertFalse(DownloadRules.replaceMeasuring(listOf(QueuedRun.Status.RUNNING)))
    }

    @Test
    fun measuringWaitingToRetryIsReplaced() {
        // A measuring run stopped by the app being killed waits longer after each stop; a new request starts now.
        assertTrue(DownloadRules.replaceMeasuring(listOf(QueuedRun.Status.WAITING)))
    }

    @Test
    fun measuringWithNothingQueuedStartsNow() {
        assertTrue(DownloadRules.replaceMeasuring(emptyList()))
        assertTrue(DownloadRules.replaceMeasuring(listOf(QueuedRun.Status.FINISHED)))
    }

    @Test
    fun aRefreshDownloadsOnlyEpisodesNewerThanTheNewestStored() {
        // A feed that changed its GUIDs lists its old episodes as new; only the one published since downloads.
        val added = listOf(AddedEpisode(1, publishedAt = 100), AddedEpisode(2, publishedAt = 300), AddedEpisode(3, 400))
        assertEquals(listOf(3L), DownloadRules.refreshedToDownload(added, newestStoredAt = 300))
    }

    @Test
    fun aRefreshDownloadsNewEpisodesWithoutADate() {
        val added = listOf(AddedEpisode(1, publishedAt = null), AddedEpisode(2, publishedAt = 100))
        assertEquals(listOf(1L), DownloadRules.refreshedToDownload(added, newestStoredAt = 300))
    }

    @Test
    fun aRefreshDownloadsEveryNewEpisodeWhenNoStoredEpisodeHasADate() {
        val added = listOf(AddedEpisode(1, publishedAt = 100), AddedEpisode(2, publishedAt = null))
        assertEquals(listOf(1L, 2L), DownloadRules.refreshedToDownload(added, newestStoredAt = null))
    }

    @Test
    fun aPartlyDownloadedFileGoesOnFromWhereItStopped() {
        assertEquals(Resume(fromByte = 500, validator = "\"abc\""), DownloadRules.resume(500, "\"abc\""))
    }

    @Test
    fun aDownloadStartsOverWithoutAPartOrWithoutAWayToTellTheFileIsTheSame() {
        assertNull(DownloadRules.resume(0, "\"abc\""))
        assertNull(DownloadRules.resume(500, null))
        assertNull(DownloadRules.resume(500, ""))
    }

    @Test
    fun aStrongEtagTellsTheFileIsTheSameElseItsLastChangeDate() {
        assertEquals("\"abc\"", DownloadRules.validator("\"abc\"", "Tue, 20 Oct 2026 02:00:00 GMT"))
        assertEquals("Tue, 20 Oct 2026 02:00:00 GMT", DownloadRules.validator("W/\"abc\"", "Tue, 20 Oct 2026 02:00:00 GMT"))
        assertEquals("Tue, 20 Oct 2026 02:00:00 GMT", DownloadRules.validator(null, "Tue, 20 Oct 2026 02:00:00 GMT"))
        assertNull(DownloadRules.validator("W/\"abc\"", null))
        assertNull(DownloadRules.validator(null, null))
    }

    @Test
    fun theServerSendingTheRestIsAddedToThePart() {
        assertEquals(500L, DownloadRules.startByte(Resume(500, "\"abc\""), responseCode = 206))
    }

    @Test
    fun theServerSendingTheWholeFileStartsOver() {
        assertEquals(0L, DownloadRules.startByte(Resume(500, "\"abc\""), responseCode = 200))
        assertEquals(0L, DownloadRules.startByte(null, responseCode = 200))
    }

    @Test
    fun partFilesOfDownloadsNoLongerWaitingAreStale() {
        val files = listOf("1.mp3", "2.part", "2.resume", "3.part", "3.resume", "x.part")
        assertEquals(listOf("3.part", "3.resume", "x.part"), DownloadRules.stalePartialFiles(files, pendingIds = setOf(2L)))
    }

    @Test
    fun aRunTriedAgainDoesNotUpdateTheFeedsItAlreadyUpdated() {
        assertFalse(DownloadRules.refreshesFeeds(requested = true, runAttemptCount = 1, refreshedByThisRun = true))
    }

    @Test
    fun aRunStoppedWhileUpdatingFeedsUpdatesThemAgain() {
        assertTrue(DownloadRules.refreshesFeeds(requested = true, runAttemptCount = 1, refreshedByThisRun = false))
    }

    @Test
    fun aFirstTryUpdatesFeedsOnlyWhenAsked() {
        assertTrue(DownloadRules.refreshesFeeds(requested = true, runAttemptCount = 0, refreshedByThisRun = false))
        assertFalse(DownloadRules.refreshesFeeds(requested = false, runAttemptCount = 0, refreshedByThisRun = false))
    }
}
