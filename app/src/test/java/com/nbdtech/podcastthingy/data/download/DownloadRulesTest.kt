package com.nbdtech.podcastthingy.data.download

import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
        assertEquals(listOf(4L, 2L), DownloadRules.newestEpisodeIds(episodes, 2))
    }

    @Test
    fun episodesWithoutDateComeLast() {
        val episodes = listOf(episode(1, null), episode(2, 100), episode(3, 200))
        assertEquals(listOf(3L, 2L, 1L), DownloadRules.newestEpisodeIds(episodes, 5))
    }

    @Test
    fun episodesAlreadyOnTheDeviceCountButAreNotDownloadedAgain() {
        val episodes = listOf(episode(1, 100), episode(2, 200, filePath = "/x.mp3"), episode(3, 300))
        assertEquals(listOf(3L), DownloadRules.newestEpisodeIds(episodes, 2))
    }

    @Test
    fun countOfZeroChoosesNothing() {
        assertEquals(emptyList<Long>(), DownloadRules.newestEpisodeIds(listOf(episode(1, 100)), 0))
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
}
