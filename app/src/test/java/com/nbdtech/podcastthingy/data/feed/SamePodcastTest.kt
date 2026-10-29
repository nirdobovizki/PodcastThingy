package com.nbdtech.podcastthingy.data.feed

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SamePodcastTest {

    private fun feed(title: String, vararg guids: String) = ParsedFeed(
        title = title,
        author = "",
        description = "",
        artworkUrl = null,
        episodes = guids.map { ParsedEpisode(it, it, publishedAt = null, durationSeconds = null, "https://a/$it.mp3", null) },
    )

    @Test
    fun sameTitleAndASharedEpisodeIsTheSamePodcast() {
        assertTrue(SamePodcast.matches(feed("99% Invisible", "a", "b"), "99% Invisible", listOf("b", "c")))
    }

    @Test
    fun titleCaseAndSurroundingSpacesDontMatter() {
        assertTrue(SamePodcast.matches(feed(" Risky Business ", "a"), "risky business", listOf("a")))
    }

    @Test
    fun differentTitleIsAnotherPodcastEvenWithASharedEpisode() {
        assertFalse(SamePodcast.matches(feed("Science Vs", "a"), "Reply All", listOf("a")))
    }

    @Test
    fun sameTitleWithoutASharedEpisodeIsAnotherPodcast() {
        assertFalse(SamePodcast.matches(feed("Daily", "a", "b"), "Daily", listOf("c")))
    }

    @Test
    fun feedWithoutEpisodesMatchesNothing() {
        assertFalse(SamePodcast.matches(feed("Daily"), "Daily", listOf("a")))
    }
}
